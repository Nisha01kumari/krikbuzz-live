package com.krikbuzz.backend.prediction;

import com.krikbuzz.backend.auth.AuthUser;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/matches/{matchId}/predictions")
public class PredictionController {

    /** Integer (not int): a missing field arrives as null instead of silently becoming 0. */
    public record PredictionRequest(Integer innings, Integer over, String bucket) {
    }

    private final PredictionService service;

    public PredictionController(PredictionService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(
            @PathVariable String matchId,
            @RequestBody PredictionRequest body,
            @AuthenticationPrincipal AuthUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "login_required");
        }
        if (body.innings() == null || body.over() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        service.predict(matchId, user.id(), body.innings(), body.over(), body.bucket());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.<String, Object>of(
                "matchId", matchId,
                "innings", body.innings(),
                "over", body.over(),
                "bucket", body.bucket()));
    }
}