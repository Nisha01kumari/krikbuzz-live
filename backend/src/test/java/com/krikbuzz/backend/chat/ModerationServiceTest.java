package com.krikbuzz.backend.chat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.backend.llm.LlmClient;

class ModerationServiceTest {

    private final AtomicInteger aiCalls = new AtomicInteger();

    private ModerationService serviceWithAi(String reply) {
        LlmClient fake = (system, user, json) -> {
            aiCalls.incrementAndGet();
            return Optional.ofNullable(reply);
        };
        return new ModerationService(new LocalModerator(), new AiModerator(fake));
    }

    @Test
    void localBlockStopsEverythingAndTheAiIsNeverCalled() {
        ModerationService service = serviceWithAi("{\"allowed\": true}");
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.check("you fucking idiot"));
        assertEquals(422, e.getStatusCode().value());
        assertEquals(0, aiCalls.get());
    }

    @Test
    void aiCanBlockWhatLocalMissed() {
        ModerationService service = serviceWithAi("{\"allowed\": false}");
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.check("polite looking text"));
        assertEquals(422, e.getStatusCode().value());
        assertEquals(1, aiCalls.get());
    }

    @Test
    void localPassAndAiDownLetsTheMessageThrough() {
        ModerationService service = serviceWithAi(null);
        assertDoesNotThrow(() -> service.check("Great shot!"));
    }

    @Test
    void localPassAndAiAllowsLetsTheMessageThrough() {
        ModerationService service = serviceWithAi("{\"allowed\": true}");
        assertDoesNotThrow(() -> service.check("Great shot!"));
    }
}