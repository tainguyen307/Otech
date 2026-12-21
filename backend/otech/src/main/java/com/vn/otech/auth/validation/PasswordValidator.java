package com.vn.otech.auth.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public class PasswordValidator implements ConstraintValidator<ValidPassword, String> {
    private static final int MIN_CODE_POINTS = 8;
    private static final int MAX_UTF8_BYTES = 72;
    private static final Pattern PASSWORD_POLICY = Pattern.compile(
            "^(?=.*\\p{Ll})(?=.*\\p{Lu})(?=.*\\p{Nd})(?=.*[^\\p{L}\\p{N}\\s]).+$");

    @Override
    public boolean isValid(String password, ConstraintValidatorContext context) {
        if (password == null) {
            return true;
        }
        int codePointCount = password.codePointCount(0, password.length());
        return codePointCount >= MIN_CODE_POINTS
                && password.getBytes(StandardCharsets.UTF_8).length <= MAX_UTF8_BYTES
                && PASSWORD_POLICY.matcher(password).matches();
    }
}
