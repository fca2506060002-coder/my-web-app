package com.example.my_web_app.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import com.example.my_web_app.service.AuthorVoteForbiddenException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void inputErrorsReturnGenericBadRequestWithoutRejectedValues() {
        BindException exception = new BindException(new Object(), "form");
        exception.addError(new FieldError(
                "form", "password", "private-password", false, null, null, "invalid password"));

        ModelAndView result = handler.handleInputErrors(exception);

        assertThat(result.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getViewName()).isEqualTo("error");
        assertThat(result.getModel().values())
                .contains("入力内容に誤りがあります。入力項目を確認してください。")
                .doesNotContain("private-password", "invalid password");
    }

    @Test
    void notFoundResponseStatusReturnsSafeNotFoundPage() {
        ModelAndView result = handler.handleResponseStatus(
                new ResponseStatusException(HttpStatus.NOT_FOUND, "internal SQL details"));

        assertThat(result.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(result.getModel().values())
                .contains("お探しの裁判は見つかりませんでした。")
                .doesNotContain("internal SQL details");
    }

    @Test
    void authorVoteDenialReturnsForbiddenPageWithSafeMessage() {
        ModelAndView result = handler.handleAuthorVoteForbidden(new AuthorVoteForbiddenException());

        assertThat(result.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(result.getViewName()).isEqualTo("error");
        assertThat(result.getModel().values()).contains("自分の裁判には投票できません。");
    }

    @Test
    void otherForbiddenOperationsExplainThatTheUserIsNotAuthorized() {
        ModelAndView result = handler.handleResponseStatus(
                new ResponseStatusException(HttpStatus.FORBIDDEN, "internal authorization detail"));

        assertThat(result.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(result.getViewName()).isEqualTo("error");
        assertThat(result.getModel().values())
                .contains("この操作を行う権限がありません。")
                .doesNotContain("internal authorization detail");
    }

    @Test
    void unexpectedErrorsReturnGenericServerErrorWithoutExceptionDetails() {
        ModelAndView result = handler.handleUnexpectedErrors(
                new IllegalStateException("stack trace with password and SQL"));

        assertThat(result.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getViewName()).isEqualTo("error");
        assertThat(result.getModel().values())
                .contains("予期しないエラーが発生しました。時間をおいて再度お試しください。")
                .doesNotContain("stack trace", "password", "SQL");
    }
}
