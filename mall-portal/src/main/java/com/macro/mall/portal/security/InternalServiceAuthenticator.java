package com.macro.mall.portal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class InternalServiceAuthenticator {
    private final String expectedToken;

    public InternalServiceAuthenticator(@Value("${mall.internal-service-token:}") String expectedToken) {
        this.expectedToken = expectedToken;
    }

    public void requireValid(String providedToken) {
        if (expectedToken == null || expectedToken.isBlank()
                || providedToken == null || providedToken.isBlank()) {
            throw new InternalServiceAuthenticationException("internal service token is not configured or missing");
        }
        boolean matches = MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            throw new InternalServiceAuthenticationException("internal service token is invalid");
        }
    }
}
