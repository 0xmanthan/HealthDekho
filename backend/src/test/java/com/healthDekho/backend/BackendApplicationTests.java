package com.healthDekho.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles({"dev", "test"})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
