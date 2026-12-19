package com.example.my_web_app.service;

/** Thrown when a user page or follow request names a user that does not exist (shown as 404). */
public class UserNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public UserNotFoundException() {
		super("User not found.");
	}
}
