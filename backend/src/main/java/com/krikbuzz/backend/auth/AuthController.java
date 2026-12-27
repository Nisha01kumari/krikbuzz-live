package com.krikbuzz.backend.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** HTTP entry points for signup and login. All the logic lives in AuthService. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimiter rateLimiter;

    public AuthController(AuthService authService, AuthRateLimiter rateLimiter) {
        this.authService = authService;
        this.rateLimiter = rateLimiter;
    }

    // @Valid makes Spring check the rules on SignupRequest; a bad body gets HTTP 400.
    @PostMapping("/signup")
    public AuthResponse signup(@Valid @RequestBody SignupRequest request, HttpServletRequest http) {
        rateLimiter.checkSignup(http.getRemoteAddr());
        return authService.signup(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        rateLimiter.checkLogin(http.getRemoteAddr(), request.email());   // 429 if locked
        try {
            return authService.login(request);
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() == 401) {
                rateLimiter.recordFailedLogin(request.email());          // only wrong passwords count
            }
            throw e;
        }
    }
}