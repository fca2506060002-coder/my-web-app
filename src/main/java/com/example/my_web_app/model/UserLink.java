package com.example.my_web_app.model;

/** One row in a following or followers list: enough to show the name and link to the user page. */
public record UserLink(long id, String username) {
}
