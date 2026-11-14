package com.example.my_web_app.service;

public class AuthorVoteForbiddenException extends IllegalArgumentException {

	public AuthorVoteForbiddenException() {
		super("自分の裁判には投票できません。");
	}
}
