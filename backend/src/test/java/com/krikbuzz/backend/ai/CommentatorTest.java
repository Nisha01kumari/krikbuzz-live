package com.krikbuzz.backend.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.krikbuzz.backend.llm.LlmClient;
import com.krikbuzz.backend.match.Ball;
import com.krikbuzz.backend.match.BallRepository;
import com.krikbuzz.backend.ws.MatchHub;

class CommentatorTest {

    private final BallRepository repo = mock(BallRepository.class);
    private final MatchHub hub = mock(MatchHub.class);
    private final AtomicInteger llmCalls = new AtomicInteger();
    private final AtomicLong now = new AtomicLong(1_000_000L);
    private final Ball ball = new Ball("demo", 7L, 1, 4, 1, "Kohli", "Starc",
            6, "none", 0, true, false, null, 0L);                 // a six: a key moment
    private final Ball single = new Ball("demo", 8L, 1, 4, 2, "Kohli", "Starc",
            1, "none", 0, true, false, null, 0L);                 // a routine ball

    @BeforeEach
    void theBallExistsInTheDatabase() {
        when(repo.updateCommentary(anyString(), anyLong(), anyString())).thenReturn(true);
    }

    private LlmClient replying(String text) {
        return (system, user, json) -> {
            llmCalls.incrementAndGet();
            return Optional.ofNullable(text);
        };
    }

    /** No limits, AI for every ball, runs inline (no thread). */
    private Commentator with(LlmClient llm, int maxParallel) {
        return new Commentator(llm, repo, hub, Runnable::run, maxParallel);
    }

    /** Own limits and rules, and a clock the test controls. */
    private Commentator full(LlmClient llm, AiBudget budget, boolean keyOnly, boolean onlyWhenWatched) {
        return new Commentator(llm, repo, hub, Runnable::run, 3, budget, keyOnly, onlyWhenWatched, now::get);
    }

    private void verifyPublished(String text) {
        verify(repo).updateCommentary("demo", 7L, text);
        verify(hub).broadcastEvent("demo", "commentary", Map.<String, Object>of("seq", 7L, "text", text));
    }

    @Test
    void aGoodAiLineIsSavedAndBroadcast() {
        with(replying("SIX! Kohli smashes Starc."), 3).submit(ball, 1);
        verifyPublished("SIX! Kohli smashes Starc.");
        assertEquals(1, llmCalls.get());
    }

    @Test
    void quotesAroundTheLineAreRemoved() {
        with(replying("\"What a hit by Kohli!\""), 3).submit(ball, 1);
        verifyPublished("What a hit by Kohli!");
    }

    @Test
    void aLineWithAnInventedNumberIsRetriedOnceThenReplacedByTheTemplate() {
        with(replying("Kohli is now on 52!"), 3).submit(ball, 1);
        verifyPublished(CommentaryText.template(ball));
        assertEquals(2, llmCalls.get());          // the AI answered, so one retry is worth a try
    }

    @Test
    void whenTheAiGivesNoAnswerThereIsNoRetryAndTheTemplateIsUsed() {
        with(replying(null), 3).submit(ball, 1);
        verifyPublished(CommentaryText.template(ball));
        assertEquals(1, llmCalls.get());          // 429 or timeout: an immediate retry would fail too
    }

    @Test
    void afterAFailureTheAiIsPausedAndTriedAgainLater() {
        Commentator commentator = full(replying(null), new AiBudget(100, 1000), false, false);
        commentator.submit(ball, 1);
        assertEquals(1, llmCalls.get());
        commentator.submit(ball, 1);              // still inside the 20 s pause
        assertEquals(1, llmCalls.get());
        now.addAndGet(21_000);
        commentator.submit(ball, 1);              // pause is over
        assertEquals(2, llmCalls.get());
    }

    @Test
    void whenAllAiSlotsAreBusyTheTemplateIsUsedWithoutCallingTheAi() {
        with(replying("never used"), 0).submit(ball, 1);
        verifyPublished(CommentaryText.template(ball));
        assertEquals(0, llmCalls.get());
    }

    @Test
    void routineBallsGetTheTemplateWhenOnlyKeyMomentsUseTheAi() {
        Commentator commentator = full(replying("Nice shot by Kohli."), new AiBudget(100, 1000), true, false);
        commentator.submit(single, 1);
        assertEquals(0, llmCalls.get());
        commentator.submit(ball, 1);              // a six is a key moment
        assertEquals(1, llmCalls.get());
    }

    @Test
    void theAiIsNotUsedWhenNobodyIsWatching() {
        Commentator commentator = full(replying("Nice shot by Kohli."), new AiBudget(100, 1000), false, true);
        when(hub.size("demo")).thenReturn(0);
        commentator.submit(ball, 1);
        assertEquals(0, llmCalls.get());
        when(hub.size("demo")).thenReturn(2);
        commentator.submit(ball, 1);
        assertEquals(1, llmCalls.get());
    }

    @Test
    void theBudgetStopsTheAiAndLaterAllowsItAgain() {
        Commentator commentator = full(replying("Nice shot by Kohli."), new AiBudget(2, 1000), false, false);
        commentator.submit(ball, 1);
        commentator.submit(ball, 1);
        commentator.submit(ball, 1);              // third call in the same minute
        assertEquals(2, llmCalls.get());
        now.addAndGet(61_000);
        commentator.submit(ball, 1);
        assertEquals(3, llmCalls.get());
    }

    @Test
    void aBallThatIsNotInTheDatabaseIsNotBroadcast() {
        when(repo.updateCommentary(anyString(), anyLong(), anyString())).thenReturn(false);
        with(replying("SIX! Kohli smashes Starc."), 3).submit(ball, 1);
        verify(hub, never()).broadcastEvent(anyString(), anyString(), anyMap());
    }

    @Test
    void aFailedSaveStillPushesTheLineToLiveFans() {
        when(repo.updateCommentary(anyString(), anyLong(), anyString())).thenThrow(new RuntimeException("db down"));
        with(replying("SIX! Kohli smashes Starc."), 3).submit(ball, 1);
        verify(hub).broadcastEvent("demo", "commentary",
                Map.<String, Object>of("seq", 7L, "text", "SIX! Kohli smashes Starc."));
    }

    @Test
    void aHangingAiNeverBlocksTheCaller() {
        CountDownLatch release = new CountDownLatch(1);
        LlmClient hanging = (system, user, json) -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return Optional.empty();
        };
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Commentator commentator = new Commentator(hanging, repo, hub, pool, 3);
            assertTimeoutPreemptively(Duration.ofMillis(500), () -> commentator.submit(ball, 1));
            verify(hub, never()).broadcastEvent(anyString(), anyString(), anyMap());   // nothing ready yet
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}