package com.example.my_web_app.service;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.example.my_web_app.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DatabaseUserDetailsServiceTest {

	@Mock
	private UserRepository userRepository;

	private DatabaseUserDetailsService userDetailsService;

	@BeforeEach
	void setUp() {
		userDetailsService = new DatabaseUserDetailsService(userRepository);
	}

	@Test
	void loadsUserByCaseAndWhitespaceNormalizedUsername() {
		when(userRepository.findByUsernameNormalized("alice"))
				.thenReturn(Optional.of(new UserRepository.UserRecord(
						23L, "Alice", "alice", "encoded-password")));

		DatabaseUserDetailsService.UserPrincipal principal =
				userDetailsService.loadUserByUsername(" Alice ");

		assertThat(principal.id()).isEqualTo(23L);
		assertThat(principal.displayUsername()).isEqualTo("Alice");
		assertThat(principal.getUsername()).isEqualTo("alice");
		assertThat(principal.getPassword()).isEqualTo("encoded-password");
		assertThat(principal.getAuthorities())
				.extracting("authority")
				.containsExactly("ROLE_USER");
		verify(userRepository).findByUsernameNormalized("alice");
	}

	@Test
	void doesNotDiscloseWhetherAnUnknownUsernameExists() {
		when(userRepository.findByUsernameNormalized("missing")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> userDetailsService.loadUserByUsername("missing"))
				.isInstanceOf(UsernameNotFoundException.class)
				.hasMessage("Invalid username or password.");
	}
}
