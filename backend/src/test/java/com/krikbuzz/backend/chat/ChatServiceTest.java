package com.krikbuzz.backend.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.krikbuzz.backend.match.MatchRepository;
import com.krikbuzz.backend.ws.MatchHub;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class ChatServiceTest {

    private final MatchRepository matches = mock(MatchRepository.class);
    private final ChatRepository chats = mock(ChatRepository.class);
    private final ChatRateLimiter limiter = mock(ChatRateLimiter.class);
    private final ModerationService moderation = mock(ModerationService.class);
    private final MatchHub hub = mock(MatchHub.class);
    private final ChatService service = new ChatService(matches, chats, limiter, moderation, hub);

    private void demoMatchExists() {
        when(matches.findById("demo")).thenReturn(Optional.of(
                new MatchRepository.MatchInfo("demo", "India", "Australia", "live", 1, 20)));
    }

    private ChatMessage saved(String text) {
        return new ChatMessage(1, "demo", 7, "Asha", text, 123L);
    }

    private void assertRejected(int status, String reason, Runnable call) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, call::run);
        assertEquals(status, e.getStatusCode().value());
        assertEquals(reason, e.getReason());
    }

    @Test
    void savesTheMessageAndPushesItToTheFans() {
        demoMatchExists();
        when(limiter.tryAcquire(eq(7L), anyLong())).thenReturn(0L);
        when(chats.insert("demo", 7L, "Great over!")).thenReturn(saved("Great over!"));

        ChatMessage result = service.send("demo", 7L, "Great over!");

        assertEquals("Great over!", result.text());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> sent = ArgumentCaptor.forClass(Map.class);
        verify(hub).broadcastEvent(eq("demo"), eq("chat"), sent.capture());
        assertEquals("Asha", sent.getValue().get("name"));
        assertEquals("Great over!", sent.getValue().get("text"));
    }

    @Test
    void textIsTrimmedBeforeSaving() {
        demoMatchExists();
        when(limiter.tryAcquire(eq(7L), anyLong())).thenReturn(0L);
        when(chats.insert("demo", 7L, "hello")).thenReturn(saved("hello"));

        service.send("demo", 7L, "   hello   ");

        verify(chats).insert("demo", 7L, "hello");
    }

    @Test
    void emptyMessageIsRejectedBeforeAnythingElse() {
        assertRejected(400, "empty_message", () -> service.send("demo", 7L, "   "));
        verifyNoInteractions(chats, limiter, moderation, hub);
    }

    @Test
    void tooLongMessageIsRejected() {
        assertRejected(400, "message_too_long", () -> service.send("demo", 7L, "a".repeat(301)));
        verifyNoInteractions(chats, limiter, moderation, hub);
    }

    @Test
    void unknownMatchIsRejected() {
        when(matches.findById("nope")).thenReturn(Optional.empty());
        assertRejected(404, "match_not_found", () -> service.send("nope", 7L, "hi"));
        verifyNoInteractions(chats, limiter);
    }

    @Test
    void fanOverTheRateLimitGets429WithRetryAfter() {
        demoMatchExists();
        when(limiter.tryAcquire(eq(7L), anyLong())).thenReturn(5L);

        RateLimitedException e = assertThrows(RateLimitedException.class,
                () -> service.send("demo", 7L, "hi"));

        assertEquals(429, e.getStatusCode().value());
        assertEquals(5L, e.retryAfterSeconds());
        verifyNoInteractions(moderation, chats, hub);        // spam never reaches moderation or the DB
    }

    @Test
    void blockedMessageIsNotSavedOrPushed() {
        demoMatchExists();
        when(limiter.tryAcquire(eq(7L), anyLong())).thenReturn(0L);
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY, "message_blocked"))
                .when(moderation).check("bad words");

        assertRejected(422, "message_blocked", () -> service.send("demo", 7L, "bad words"));

        verify(chats, never()).insert(anyString(), anyLong(), anyString());
        verifyNoInteractions(hub);
    }

    @Test
    void aFailedPushDoesNotLoseTheSavedMessage() {
        demoMatchExists();
        when(limiter.tryAcquire(eq(7L), anyLong())).thenReturn(0L);
        when(chats.insert("demo", 7L, "hi")).thenReturn(saved("hi"));
        doThrow(new RuntimeException("boom")).when(hub).broadcastEvent(anyString(), anyString(), anyMap());

        ChatMessage result = service.send("demo", 7L, "hi");

        assertEquals("hi", result.text());
    }

    @Test
    void latestLimitIsKeptBetweenOneAndHundred() {
        demoMatchExists();
        when(chats.findLatest(anyString(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of());

        service.latest("demo", 5000);
        verify(chats).findLatest("demo", 100);
        service.latest("demo", 0);
        verify(chats).findLatest("demo", 1);
    }
}