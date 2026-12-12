package com.example.my_web_app.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import com.example.my_web_app.validation.CodePointSize;

public class RegistrationForm {

	@NotBlank
	@CodePointSize(min = 1, max = 30, strip = true)
	private String username;

	@NotNull
	@CodePointSize(min = 8, max = 128)
	private String password;

	public String getUsername() {
		return username;
	}

	public void setUsername(String username) {
		this.username = username;
	}

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}
}
