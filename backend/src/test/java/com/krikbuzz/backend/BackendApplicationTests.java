package com.krikbuzz.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "app.jwt.secret=test-secret-that-is-at-least-32-characters-long")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
