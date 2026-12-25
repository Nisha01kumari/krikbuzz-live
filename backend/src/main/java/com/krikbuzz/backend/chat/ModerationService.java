package com.krikbuzz.backend.chat;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ModerationService {

    private final LocalModerator local;
    private final AiModerator ai;

    public ModerationService(LocalModerator local, AiModerator ai) {
        this.local = local;
        this.ai = ai;
    }

    /** Throws 422 message_blocked if either layer blocks. Local runs first, so the AI is skipped for obvious abuse. */
    public void check(String text) {
        if (local.isBlocked(text) || ai.isBlocked(text)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "message_blocked");
        }
    }
}