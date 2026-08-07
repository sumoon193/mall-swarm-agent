package com.macro.mall.portal.security;

import com.macro.mall.portal.payment.OrderAccessDeniedException;
import com.macro.mall.portal.payment.PaymentConflictException;
import com.macro.mall.portal.payment.PaymentValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PortalExceptionHandlerTest {
    private final PortalExceptionHandler handler = new PortalExceptionHandler();

    @Test
    void mapsInternalAuthenticationToUnauthorized() {
        ResponseEntity<?> response = handler.handle(new InternalServiceAuthenticationException("bad"));
        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    }

    @Test
    void mapsOrderAccessToForbidden() {
        ResponseEntity<?> response = handler.handle(new OrderAccessDeniedException("no"));
        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void mapsValidationAndConflictToStableClientErrors() {
        assertEquals(HttpStatus.BAD_REQUEST,
                handler.handle(new PaymentValidationException("bad request")).getStatusCode());
        assertEquals(HttpStatus.CONFLICT,
                handler.handle(new PaymentConflictException("conflict")).getStatusCode());
    }
}
