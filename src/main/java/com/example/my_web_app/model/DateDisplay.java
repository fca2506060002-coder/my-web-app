package com.example.my_web_app.model;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

final class DateDisplay {

	private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

	private DateDisplay() {
	}

	static String format(OffsetDateTime dateTime) {
		return dateTime.format(FORMATTER);
	}
}
