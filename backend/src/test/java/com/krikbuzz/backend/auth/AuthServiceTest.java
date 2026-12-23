package com.krikbuzz.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

/** Tests the signup/login logic with a fake database (no MySQL needed). */
class AuthServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final JwtService jwt = new JwtService("unit-test-secret-that-is-long-enough-32", 60);
    private final AuthService service = new AuthService(users, encoder, jwt);

    @Test
    void signupAlwaysCreatesAFanAndStoresOnlyAHash() {
        when(users.insert(anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> new User(1, inv.getArgument(0), inv.getArgument(1),
                        inv.getArgument(3), inv.getArgument(2)));

        AuthResponse response = service.signup(new SignupRequest("Nisha@Mail.com", "password123", "Nisha"));

        ArgumentCaptor<String> storedHash = ArgumentCaptor.forClass(String.class);
        // Email is lower-cased, role is always "fan".
        verify(users).insert(eq("nisha@mail.com"), eq("Nisha"), storedHash.capture(), eq("fan"));
        assertNotEquals("password123", storedHash.getValue());
        assertTrue(encoder.matches("password123", storedHash.getValue()));
        assertEquals("fan", response.user().role());
        assertTrue(jwt.parse(response.token()).isPresent());
    }

    @Test
    void signupWithExistingEmailGives409() {
        when(users.insert(any(), any(), any(), any())).thenThrow(new DuplicateKeyException("duplicate"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.signup(new SignupRequest("a@b.com", "password123", "A")));

        assertEquals(409, error.getStatusCode().value());
    }

    @Test
    void loginWithCorrectPasswordReturnsAToken() {
        User user = new User(5, "a@b.com", "A", "fan", encoder.encode("password123"));
        when(users.findByEmail("a@b.com")).thenReturn(Optional.of(user));

        AuthResponse response = service.login(new LoginRequest("A@B.com", "password123"));

        AuthUser parsed = jwt.parse(response.token()).orElseThrow();
        assertEquals(5, parsed.id());
        assertEquals("fan", parsed.role());
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSame401() {
        User user = new User(5, "a@b.com", "A", "fan", encoder.encode("password123"));
        when(users.findByEmail("a@b.com")).thenReturn(Optional.of(user));
        when(users.findByEmail("nobody@b.com")).thenReturn(Optional.empty());

        ResponseStatusException wrongPassword = assertThrows(ResponseStatusException.class,
                () -> service.login(new LoginRequest("a@b.com", "wrong-password")));
        ResponseStatusException unknownEmail = assertThrows(ResponseStatusException.class,
                () -> service.login(new LoginRequest("nobody@b.com", "password123")));

        assertEquals(401, wrongPassword.getStatusCode().value());
        assertEquals(401, unknownEmail.getStatusCode().value());
        // Same message, so an attacker cannot learn which emails are registered.
        assertEquals(wrongPassword.getReason(), unknownEmail.getReason());
    }
}