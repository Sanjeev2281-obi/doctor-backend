package com.example.backend.security;

public final class PasswordUtils {

    private PasswordUtils() {}

    public static boolean isBcryptHash(String password) {
        return password != null && (
                password.startsWith("$2a$")
                        || password.startsWith("$2b$")
                        || password.startsWith("$2y$"));
    }
}
