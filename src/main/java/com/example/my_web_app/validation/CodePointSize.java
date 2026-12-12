package com.example.my_web_app.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.ElementType.TYPE_USE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Documented
@Constraint(validatedBy = CodePointSizeValidator.class)
@Target({FIELD, PARAMETER, ANNOTATION_TYPE, TYPE_USE})
@Retention(RUNTIME)
public @interface CodePointSize {

	String message() default "文字数は{min}〜{max}文字で入力してください。";

	int min() default 0;

	int max() default Integer.MAX_VALUE;

	boolean strip() default false;

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
