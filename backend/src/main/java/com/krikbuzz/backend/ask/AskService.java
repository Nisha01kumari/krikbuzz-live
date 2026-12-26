package com.krikbuzz.backend.ask;

import com.krikbuzz.backend.ai.AiBudget;
import com.krikbuzz.backend.ask.IntentClassifier.Classification;
import com.krikbuzz.backend.chat.RateLimitedException;
import com.krikbuzz.backend.match.Ball;
import com.krikbuzz.backend.match.BallRepository;
import com.krikbuzz.backend.match.MatchRepository;
import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * "Ask the match". Step A (AI picks an intent) -> Step B (our code computes) -> Step C (template sentence).
 * The AI never sees the match data and never writes the answer.
 */
@Service
public class AskService {

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    static final int MAX_QUESTION_LENGTH = 200;
    static final String NOT_UNDERSTOOD = "I could not understand that question right now. "
            + "Try: top scorer, current score, run rate, wickets, sixes, or the last 6 balls.";

    private final MatchRepository matches;
    private final BallRepository balls;
    private final IntentClassifier classifier;
    private final AskRateLimiter limiter;
    private final AiBudget budget;
    private final LongSupplier clock;

    @Autowired
    public AskService(MatchRepository matches, BallRepository balls, IntentClassifier classifier,
                      AskRateLimiter limiter,
                      @Value("${ASK_AI_PER_MIN:3}") int perMinute,
                      @Value("${ASK_AI_PER_DAY:30}") int perDay) {
        this(matches, balls, classifier, limiter, new AiBudget(perMinute, perDay), System::currentTimeMillis);
    }

    /** Tests: own budget and a clock the test controls. */
    AskService(MatchRepository matches, BallRepository balls, IntentClassifier classifier,
               AskRateLimiter limiter, AiBudget budget, LongSupplier clock) {
        this.matches = matches;
        this.balls = balls;
        this.classifier = classifier;
        this.limiter = limiter;
        this.budget = budget;
        this.clock = clock;
    }

    /** Returns the answer text, or throws 400, 404 or 429. */
    public String ask(String matchId, long userId, String rawQuestion) {
        // 1. Cheap checks first.
        String question = rawQuestion == null ? "" : rawQuestion.trim();
        if (question.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "empty_question");
        }
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "question_too_long");
        }
        int cycle = matches.findById(matchId)
                .map(MatchRepository.MatchInfo::currentCycle)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "match_not_found"));
        // 2. Rate limit, before any AI call.
        long now = clock.getAsLong();
        long wait = limiter.tryAcquire(userId, now);
        if (wait > 0) {
            throw new RateLimitedException(wait);
        }
        // 3. Step A. No AI budget left means keywords only, the Groq quota is kept for the other features.
        boolean aiAllowed = budget.tryAcquire(now);
        Optional<Classification> found = aiAllowed
                ? classifier.classify(question)
                : IntentClassifier.keywords(question);
        if (found.isEmpty()) {
            log.info("ask: question not understood (AI {})", aiAllowed ? "gave no answer" : "budget used up");
            return NOT_UNDERSTOOD;
        }
        Classification c = found.get();
        log.info("ask: intent={} n={}", c.intent(), c.n());
        // 4. Steps B and C. The question text is never used past this point.
        List<Ball> recorded = c.intent() == Intent.UNSUPPORTED ? List.of() : balls.findByCycle(matchId, cycle);
        return AnswerWriter.write(c.intent(), c.n(), recorded);
    }
}