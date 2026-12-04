package com.kyro.auth;

import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON = Set.of("password1234", "password12345", "123456789012", "1234567890123",
            "qwertyuiop12", "qwerty123456", "iloveyou1234", "admin1234567", "welcome12345", "letmein12345");

    /** Returns a user-facing problem description, or null when the password is acceptable. */
    public String problem(String password, String email) {
        if (password == null || password.length() < MIN_LENGTH) return "Password must be at least " + MIN_LENGTH + " characters long.";
        if (password.length() > MAX_LENGTH) return "Password must be at most " + MAX_LENGTH + " characters long.";
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter) return "Password must contain at least one letter.";
        if (!digit) return "Password must contain at least one number.";
        if (COMMON.contains(password.toLowerCase())) return "That password is too common. Please choose another.";
        if (email != null && email.contains("@")) {
            String local = email.trim().toLowerCase().split("@")[0];
            if (local.length() >= 4 && password.toLowerCase().contains(local)) return "Password must not contain your email address.";
        }
        return null;
    }
}
