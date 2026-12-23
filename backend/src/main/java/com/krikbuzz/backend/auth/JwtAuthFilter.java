package com.krikbuzz.backend.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Runs once per request. If the request has a valid "Authorization: Bearer <token>",
 * it marks the request as logged in. If not, it does nothing and the request stays anonymous;
 * the rules in SecurityConfig then decide (401 for anonymous, 403 for the wrong role).
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            jwtService.parse(header.substring(7)).ifPresent(user -> {
                if (user.role() != null) {
                    // Spring stores roles as ROLE_ADMIN / ROLE_FAN; hasRole("ADMIN") adds ROLE_ itself.
                    var authority = new SimpleGrantedAuthority("ROLE_" + user.role().toUpperCase());
                    var authentication = new UsernamePasswordAuthenticationToken(user, null, List.of(authority));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            });
        }
        chain.doFilter(request, response);
    }
}