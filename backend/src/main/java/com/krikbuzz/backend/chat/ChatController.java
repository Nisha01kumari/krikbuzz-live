package com.krikbuzz.backend.chat;

import com.krikbuzz.backend.auth.AuthUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/matches/{matchId}/chat")
public class ChatController {

    public record ChatRequest(String text) {
    }

    private final ChatService service;

    public ChatController(ChatService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ChatMessage> send(
            @PathVariable String matchId,
            @RequestBody ChatRequest body,
            @AuthenticationPrincipal AuthUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "login_required");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(service.send(matchId, user.id(), body.text()));
    }

    @GetMapping
    public List<ChatMessage> latest(@PathVariable String matchId,
                                    @RequestParam(defaultValue = "50") int limit) {
        return service.latest(matchId, limit);
    }
}