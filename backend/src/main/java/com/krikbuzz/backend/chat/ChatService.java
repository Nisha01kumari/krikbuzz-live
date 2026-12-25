package com.krikbuzz.backend.chat;

import com.krikbuzz.backend.match.MatchRepository;
import com.krikbuzz.backend.ws.MatchHub;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    static final int MAX_LENGTH = 300;          // the text column is VARCHAR(300)

    private final MatchRepository matches;
    private final ChatRepository chats;
    private final ChatRateLimiter limiter;
    private final ModerationService moderation;
    private final MatchHub hub;

    public ChatService(MatchRepository matches, ChatRepository chats, ChatRateLimiter limiter,
                       ModerationService moderation, MatchHub hub) {
        this.matches = matches;
        this.chats = chats;
        this.limiter = limiter;
        this.moderation = moderation;
        this.hub = hub;
    }

    /** Saves one chat message and pushes it to the live fans, or throws 400, 404, 422 or 429. */
    public ChatMessage send(String matchId, long userId, String rawText) {
        // 1. Cheap checks first. They do not count against the rate limit.
        String text = rawText == null ? "" : rawText.trim();
        if (text.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "empty_message");
        }
        if (text.length() > MAX_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "message_too_long");
        }
        requireMatch(matchId);
        // 2. Rate limit, before moderation, so spam never reaches the (later) AI call.
        long wait = limiter.tryAcquire(userId, System.currentTimeMillis());
        if (wait > 0) {
            throw new RateLimitedException(wait);
        }
        // 3. Moderation.
        moderation.check(text);
        // 4. Save, then push what was really stored.
        ChatMessage saved = chats.insert(matchId, userId, text);
        try {
            hub.broadcastEvent(matchId, "chat", Map.<String, Object>of(
                    "id", saved.id(),
                    "userId", saved.userId(),
                    "name", saved.name(),
                    "text", saved.text(),
                    "ts", saved.ts()));
        } catch (Exception e) {
            log.error("chat broadcast failed (the message is saved)", e);
        }
        return saved;
    }

    /** The latest messages, oldest first. The limit is kept between 1 and 100. */
    public List<ChatMessage> latest(String matchId, int limit) {
        requireMatch(matchId);
        return chats.findLatest(matchId, Math.max(1, Math.min(limit, 100)));
    }

    private void requireMatch(String matchId) {
        if (matches.findById(matchId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "match_not_found");
        }
    }
}