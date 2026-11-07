package com.example.my_web_app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		return http
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers(HttpMethod.GET, "/css/**", "/js/**")
						.permitAll()
						.requestMatchers(HttpMethod.GET, "/", "/trials/newest", "/trials/*/results")
						.permitAll()
						.requestMatchers(HttpMethod.GET, "/trials/new")
						.authenticated()
						.requestMatchers(HttpMethod.GET, "/trials/*")
						.permitAll()
						.anyRequest()
						.authenticated())
				.formLogin(Customizer.withDefaults())
				.httpBasic(Customizer.withDefaults())
				.build();
	}
}
