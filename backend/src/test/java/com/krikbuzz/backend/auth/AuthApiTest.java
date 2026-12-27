package com.krikbuzz.backend.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.krikbuzz.backend.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Tests the HTTP side: status codes, validation and role rules. */
@WebMvcTest(value = AuthController.class,
        properties = "app.jwt.secret=test-secret-that-is-at-least-32-characters-long")
@Import({SecurityConfig.class, JwtService.class, AuthRateLimiter.class, AuthApiTest.Probe.class})
class AuthApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JwtService jwt;

    @MockitoBean
    AuthService authService;

    /** Two tiny routes that exist only for these tests: one admin-only, one for any logged-in user. */
    @RestController
    static class Probe {
        @GetMapping("/api/admin/ping")
        String admin() {
            return "admin-ok";
        }

        @GetMapping("/api/ping")
        String anyUser() {
            return "ok";
        }
    }

    private static final String VALID_SIGNUP = """
            {"email":"a@b.com","password":"password123","name":"Nisha"}""";

    private String bearer(long id, String role) {
        return "Bearer " + jwt.issue(id, role);
    }

    @Test
    void signupReturnsTokenAndUserWithoutPasswordHash() throws Exception {
        when(authService.signup(any())).thenReturn(
                new AuthResponse("tok", new AuthResponse.UserView(1, "a@b.com", "Nisha", "fan")));

        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(VALID_SIGNUP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("tok"))
                .andExpect(jsonPath("$.user.role").value("fan"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void signupIgnoresARoleSentByTheClient() throws Exception {
        when(authService.signup(any())).thenReturn(
                new AuthResponse("tok", new AuthResponse.UserView(1, "a@b.com", "Nisha", "fan")));

        // SignupRequest has no role field, so "admin" has nowhere to go.
        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@b.com","password":"password123","name":"Nisha","role":"admin"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("fan"));
    }

    @Test
    void badSignupInputGives400() throws Exception {
        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":"password123","name":"Nisha"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.email").exists());
        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@b.com","password":"short","name":"Nisha"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.password").exists());
        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@b.com","password":"password123","name":"  "}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.name").exists());
                
    }

    @Test
    void duplicateEmailGives409() throws Exception {
        when(authService.signup(any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered"));

        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(VALID_SIGNUP))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Email already registered"));
    }

    @Test
    void wrongLoginGives401() throws Exception {
        when(authService.login(any()))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@b.com","password":"wrong-password"}"""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedRouteWithoutTokenGives401() throws Exception {
        mockMvc.perform(get("/api/ping")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedRouteWithGarbageTokenGives401() throws Exception {
        mockMvc.perform(get("/api/ping").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fanCanUseNormalRoutes() throws Exception {
        mockMvc.perform(get("/api/ping").header("Authorization", bearer(5, "fan")))
                .andExpect(status().isOk());
    }

    @Test
    void fanOnAdminRouteGives403() throws Exception {
        mockMvc.perform(get("/api/admin/ping").header("Authorization", bearer(5, "fan")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminOnAdminRouteGives200() throws Exception {
        mockMvc.perform(get("/api/admin/ping").header("Authorization", bearer(1, "admin")))
                .andExpect(status().isOk());
    }

    @Test
    void adminRouteWithoutTokenGives401() throws Exception {
        mockMvc.perform(get("/api/admin/ping")).andExpect(status().isUnauthorized());
    }
}