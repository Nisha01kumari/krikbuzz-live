package com.krikbuzz.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects API requests with a big body before any code reads it, so nobody can fill the server's
 * memory with a huge JSON. All our real bodies are tiny (chat is at most 300 characters).
 * A request that does not state its size (chunked upload) is refused too: browsers always send a size.
 */
public class BodySizeLimitFilter extends OncePerRequestFilter {

    static final long MAX_BYTES = 16 * 1024;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BYTES) {
            reject(response, 413, "payload_too_large");
            return;
        }
        if (request.getHeader("Transfer-Encoding") != null) {
            reject(response, 411, "length_required");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, int status, String error) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + error + "\"}");
    }
}