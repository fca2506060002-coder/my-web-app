package com.example.my_web_app.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordConfigurationTest {

	@Test
	void passwordEncoderUsesSaltedOneWayHashes() {
		PasswordEncoder passwordEncoder = new PasswordConfiguration().passwordEncoder();
		String firstHash = passwordEncoder.encode("Passw0rd!");
		String secondHash = passwordEncoder.encode("Passw0rd!");

		assertThat(firstHash).isNotEqualTo(secondHash);
		assertThat(passwordEncoder.matches("Passw0rd!", firstHash)).isTrue();
		assertThat(passwordEncoder.matches("Wrong123!", firstHash)).isFalse();
	}
}
