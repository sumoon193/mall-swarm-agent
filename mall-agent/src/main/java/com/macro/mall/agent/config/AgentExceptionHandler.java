package com.macro.mall.agent.config;

import com.macro.mall.agent.proposal.ProposalAccessDeniedException;
import com.macro.mall.agent.proposal.ProposalAuthenticationException;
import com.macro.mall.agent.proposal.ProposalStateException;
import com.macro.mall.agent.proposal.ProposalValidationException;
import com.macro.mall.agent.refund.RefundConflictException;
import com.macro.mall.common.api.CommonResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.macro.mall.agent.controller")
public class AgentExceptionHandler {
    @ExceptionHandler(ProposalAuthenticationException.class)
    public ResponseEntity<CommonResult<Object>> handle(ProposalAuthenticationException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(CommonResult.unauthorized(null));
    }

    @ExceptionHandler(ProposalAccessDeniedException.class)
    public ResponseEntity<CommonResult<Object>> handle(ProposalAccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(CommonResult.forbidden(null));
    }

    @ExceptionHandler(ProposalValidationException.class)
    public ResponseEntity<CommonResult<Object>> handle(ProposalValidationException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(CommonResult.validateFailed(exception.getMessage()));
    }

    @ExceptionHandler(ProposalStateException.class)
    public ResponseEntity<CommonResult<Object>> handle(ProposalStateException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(CommonResult.failed(exception.getMessage()));
    }

    @ExceptionHandler(RefundConflictException.class)
    public ResponseEntity<CommonResult<Object>> handle(RefundConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(CommonResult.failed(exception.getMessage()));
    }
}
