package com.krikbuzz.backend.auth;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Signup and login logic. Passwords are hashed with BCrypt; roles are never taken from the client. */
@Service
public class AuthService {

    private static final String FAN = "fan";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    // Used when the email is unknown, so "no such user" takes as long as "wrong password".
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public AuthResponse signup(SignupRequest request) {
        String email = request.email().trim().toLowerCase();
        String hash = encoder.encode(request.password());
        try {
            // Always 'fan'. The request has no role field at all.
            User user = users.insert(email, request.name().trim(), hash, FAN);
            return respond(user);
        } catch (DuplicateKeyException e) {
            // The UNIQUE(email) constraint decided, so two simultaneous signups cannot both win.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = users.findByEmail(email).orElse(null);
        String hash = (user == null) ? dummyHash : user.passwordHash();
        boolean passwordOk = encoder.matches(request.password(), hash);
        if (user == null || !passwordOk) {
            // Same message for unknown email and wrong password (no user enumeration).
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        return respond(user);
    }

    private AuthResponse respond(User user) {
        return new AuthResponse(jwt.issue(user.id(), user.role()), AuthResponse.UserView.from(user));
    }
}