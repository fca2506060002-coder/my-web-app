package com.example.my_web_app.controller;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.ui.ModelMap;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import com.example.my_web_app.service.AuthorVoteForbiddenException;
import com.example.my_web_app.service.UserNotFoundException;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler({
            BindException.class,
            MethodArgumentNotValidException.class,
            ConstraintViolationException.class,
            HandlerMethodValidationException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class
    })
    public ModelAndView handleInputErrors(Exception ignored) {
        return createErrorPage(
                HttpStatus.BAD_REQUEST,
                "入力内容を確認してください",
                "入力内容に誤りがあります。入力項目を確認してください。");
    }

    @ExceptionHandler({
            NoHandlerFoundException.class,
            NoResourceFoundException.class
    })
    public ModelAndView handleNotFound() {
        return createErrorPage(
                HttpStatus.NOT_FOUND,
                "ページが見つかりません",
                "お探しのページは見つかりませんでした。");
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ModelAndView handleUserNotFound(UserNotFoundException ignored) {
        return createErrorPage(
                HttpStatus.NOT_FOUND,
                "ユーザーが見つかりません",
                "お探しのユーザーは見つかりませんでした。");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ModelAndView handleResponseStatus(ResponseStatusException exception) {
        HttpStatusCode status = exception.getStatusCode();
        if (status.value() == HttpStatus.NOT_FOUND.value()) {
            return createErrorPage(
                    HttpStatus.NOT_FOUND,
                    "裁判が見つかりません",
                    "お探しの裁判は見つかりませんでした。");
        }
        if (status.value() == HttpStatus.FORBIDDEN.value()) {
            return createErrorPage(
                    HttpStatus.FORBIDDEN,
                    "操作できません",
                    "この操作を行う権限がありません。");
        }
        if (status.is4xxClientError()) {
            return createErrorPage(
                    status,
                    "要求を処理できません",
                    "要求を処理できませんでした。入力内容を確認してください。");
        }
        return createUnexpectedErrorPage();
    }

    @ExceptionHandler(AuthorVoteForbiddenException.class)
    public ModelAndView handleAuthorVoteForbidden(AuthorVoteForbiddenException ignored) {
        return createErrorPage(
                HttpStatus.FORBIDDEN,
                "投票できません",
                "自分の裁判には投票できません。");
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleUnexpectedErrors(Exception ignored) {
        return createUnexpectedErrorPage();
    }

    private ModelAndView createUnexpectedErrorPage() {
        LOGGER.warn("Unexpected request failure; rendering a generic error page.");
        return createErrorPage(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "エラーが発生しました",
                "予期しないエラーが発生しました。時間をおいて再度お試しください。");
    }

    private ModelAndView createErrorPage(HttpStatusCode status, String title, String message) {
        ModelMap model = new ModelMap();
        model.addAttribute("pageTitle", title);
        model.addAttribute("heading", title);
        model.addAttribute("message", message);
        model.addAttribute("isAuthenticated", isAuthenticated());

        ModelAndView modelAndView = new ModelAndView("error", model);
        modelAndView.setStatus(status);
        return modelAndView;
    }

    private boolean isAuthenticated() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
