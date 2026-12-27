package com.krikbuzz.backend.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class BodySizeLimitFilterTest {

    private final BodySizeLimitFilter filter = new BodySizeLimitFilter();

    private MockHttpServletRequest post(String path, int contentLength) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        if (contentLength >= 0) {
            request.setContent(new byte[contentLength]);   // the request now really has this many bytes
        }
        return request;
    }

    @Test
    void aBigApiBodyIsRefusedWith413() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(post("/api/matches/demo/chat", 20_000), response, chain);

        assertEquals(413, response.getStatus());
        assertNull(chain.getRequest(), "the request must not reach the controller");
    }

    @Test
    void aSmallApiBodyPasses() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(post("/api/matches/demo/chat", 200), response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    void aChunkedUploadWithoutASizeIsRefusedWith411() throws Exception {
        MockHttpServletRequest request = post("/api/matches/demo/chat", -1);
        request.addHeader("Transfer-Encoding", "chunked");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(411, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void pathsOutsideTheApiAreNotChecked() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(post("/assets/app.js", 20_000), response, chain);

        assertNotNull(chain.getRequest());
    }
}