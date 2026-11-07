package com.example.my_web_app.service;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.example.my_web_app.repository.UserRepository;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {

	private final UserRepository userRepository;

	public DatabaseUserDetailsService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public UserPrincipal loadUserByUsername(String username) throws UsernameNotFoundException {
		String normalizedUsername = username.strip().toLowerCase(Locale.ROOT);
		UserRepository.UserRecord user = userRepository.findByUsernameNormalized(normalizedUsername)
				.orElseThrow(() -> new UsernameNotFoundException("Invalid username or password."));
		return new UserPrincipal(
				user.id(),
				user.username(),
				user.normalizedUsername(),
				user.passwordHash());
	}

	public record UserPrincipal(
			long id,
			String displayUsername,
			String normalizedUsername,
			String passwordHash) implements UserDetails {

		@Override
		public Collection<? extends GrantedAuthority> getAuthorities() {
			return List.of(new SimpleGrantedAuthority("ROLE_USER"));
		}

		@Override
		public String getPassword() {
			return passwordHash;
		}

		@Override
		public String getUsername() {
			return normalizedUsername;
		}

		@Override
		public boolean isAccountNonExpired() {
			return true;
		}

		@Override
		public boolean isAccountNonLocked() {
			return true;
		}

		@Override
		public boolean isCredentialsNonExpired() {
			return true;
		}

		@Override
		public boolean isEnabled() {
			return true;
		}
	}
}
