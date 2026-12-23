package com.networthtracker.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// no network calls and no snapshots written from tests
@SpringBootTest(properties = {"moneta.fx.enabled=false", "moneta.snapshots.enabled=false"})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
