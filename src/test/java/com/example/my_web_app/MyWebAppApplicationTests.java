package com.example.my_web_app;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class MyWebAppApplicationTests {

	private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
			.withDatabaseName("love_trial_test");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@DynamicPropertySource
	static void registerPostgresProperties(DynamicPropertyRegistry registry) {
		POSTGRES.start();
		registry.add("testcontainers.postgresql.jdbc-url", POSTGRES::getJdbcUrl);
		registry.add("testcontainers.postgresql.username", POSTGRES::getUsername);
		registry.add("testcontainers.postgresql.password", POSTGRES::getPassword);
	}

	@AfterAll
	static void stopPostgres() {
		POSTGRES.stop();
	}

	@Test
	void contextLoads() {
	}

	@Test
	void connectsToPostgreSql17TestContainerInsteadOfDevelopmentDatabase() {
		String databaseName = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
		String serverVersion = jdbcTemplate.queryForObject("SHOW server_version", String.class);

		assertThat(databaseName).isEqualTo("love_trial_test").isNotEqualTo("love_trial");
		assertThat(serverVersion).startsWith("17.");
	}

}
