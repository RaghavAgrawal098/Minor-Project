package com.kyro.service;

import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class PasswordPolicyService {

    public static final int MIN_LENGTH = 12;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password1234",
            "password12345",
            "123456789012",
            "1234567890123",
            "qwertyuiop12",
            "qwerty123456",
            "iloveyou1234",
            "admin1234567",
            "welcome12345",
            "letmein12345"
    );

    public String passwordProblem(String password, String email) {
        if (password == null || password.length() < MIN_LENGTH) {
            return "Password must be at least " + MIN_LENGTH + " characters long.";
        }
        if (password.length() > MAX_LENGTH) {
            return "Password must be at most " + MAX_LENGTH + " characters long.";
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : password.toCharArray()) {
            if (Character.isLetter(c)) hasLetter = true;
            if (Character.isDigit(c)) hasDigit = true;
        }
        if (!hasLetter) {
            return "Password must contain at least one letter.";
        }
        if (!hasDigit) {
            return "Password must contain at least one number.";
        }
        if (COMMON_PASSWORDS.contains(password.toLowerCase())) {
            return "That password is too common. Please choose another.";
        }
        if (email != null && email.contains("@")) {
            String localPart = email.trim().toLowerCase().split("@")[0];
            if (localPart.length() >= 4 && password.toLowerCase().contains(localPart)) {
                return "Password must not contain your email address.";
            }
        }
        return null;
    }

    public String validatePassword(String password, String email) {
        return passwordProblem(password, email);
    }
}
