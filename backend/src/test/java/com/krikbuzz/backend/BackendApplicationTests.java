package com.krikbuzz.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Smoke test: the whole application starts. It needs a real MySQL database, so it runs only when
 * DB_URL is set (together with DB_USER and DB_PASS). Without a database it is skipped, not failed.
 */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
@SpringBootTest(properties = "app.jwt.secret=test-secret-that-is-at-least-32-characters-long")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}