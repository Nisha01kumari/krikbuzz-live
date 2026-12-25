package com.krikbuzz.backend.chat;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Decides whether a message may appear in the chat. Today: the local blocklist. The AI check comes here later. */
@Service
public class ModerationService {

    private final LocalModerator local;

    public ModerationService(LocalModerator local) {
        this.local = local;
    }

    /** Throws 422 message_blocked if the text must not appear in the chat. */
    public void check(String text) {
        if (local.isBlocked(text)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "message_blocked");
        }
    }
}
