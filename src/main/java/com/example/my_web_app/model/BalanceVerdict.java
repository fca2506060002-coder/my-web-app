package com.example.my_web_app.model;

/**
 * The verdict the balance scale shows for a trial, decided from all votes.
 * NONE means nobody has voted yet.
 */
public enum BalanceVerdict {

	A_BAD("Aが悪い"),
	B_BAD("Bが悪い"),
	DRAW("両成敗"),
	NONE("まだ投票がありません");

	private final String label;

	BalanceVerdict(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
