package com.krikbuzz.backend.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/auth/signup. Note: there is NO role field here on purpose. */
public record SignupRequest(
        @NotBlank @Email String email,
        // BCrypt only uses the first 72 bytes, so we cap the length.
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 100) String name) {
}