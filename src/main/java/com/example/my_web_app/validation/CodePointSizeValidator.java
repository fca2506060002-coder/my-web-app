package com.example.my_web_app.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CodePointSizeValidator implements ConstraintValidator<CodePointSize, CharSequence> {

	private int minimum;
	private int maximum;
	private boolean strip;

	@Override
	public void initialize(CodePointSize constraintAnnotation) {
		minimum = constraintAnnotation.min();
		maximum = constraintAnnotation.max();
		strip = constraintAnnotation.strip();
	}

	@Override
	public boolean isValid(CharSequence value, ConstraintValidatorContext context) {
		if (value == null) {
			return true;
		}

		CharSequence measuredValue = strip ? value.toString().strip() : value;
		int codePointCount = Character.codePointCount(measuredValue, 0, measuredValue.length());
		return codePointCount >= minimum && codePointCount <= maximum;
	}
}
