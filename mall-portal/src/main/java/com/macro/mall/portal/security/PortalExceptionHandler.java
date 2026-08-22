package com.macro.mall.portal.security;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.portal.payment.OrderAccessDeniedException;
import com.macro.mall.portal.payment.PaymentConflictException;
import com.macro.mall.portal.payment.PaymentValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.macro.mall.portal.controller")
public class PortalExceptionHandler {
    @ExceptionHandler(InternalServiceAuthenticationException.class)
    public ResponseEntity<CommonResult<Object>> handle(InternalServiceAuthenticationException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(CommonResult.unauthorized(null));
    }

    @ExceptionHandler(OrderAccessDeniedException.class)
    public ResponseEntity<CommonResult<Object>> handle(OrderAccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(CommonResult.forbidden(null));
    }

    @ExceptionHandler(PaymentValidationException.class)
    public ResponseEntity<CommonResult<Object>> handle(PaymentValidationException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(CommonResult.validateFailed(exception.getMessage()));
    }

    @ExceptionHandler(PaymentConflictException.class)
    public ResponseEntity<CommonResult<Object>> handle(PaymentConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(CommonResult.failed(exception.getMessage()));
    }
}
