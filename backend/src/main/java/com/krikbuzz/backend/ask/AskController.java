package com.krikbuzz.backend.ask;

import com.krikbuzz.backend.auth.AuthUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/matches/{matchId}/ask")
public class AskController {

    public record AskRequest(String question) {
    }

    public record AskResponse(String answer) {
    }

    private final AskService service;

    public AskController(AskService service) {
        this.service = service;
    }

    @PostMapping
    public AskResponse ask(@PathVariable String matchId,
                           @RequestBody AskRequest body,
                           @AuthenticationPrincipal AuthUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "login_required");
        }
        return new AskResponse(service.ask(matchId, user.id(), body.question()));
    }
}