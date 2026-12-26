package com.example.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "jwt.secret=test-only-jwt-secret-key-32-chars-min")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
