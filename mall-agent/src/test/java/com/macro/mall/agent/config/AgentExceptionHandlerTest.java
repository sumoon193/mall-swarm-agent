package com.macro.mall.agent.config;

import com.macro.mall.agent.proposal.ProposalAccessDeniedException;
import com.macro.mall.agent.proposal.ProposalAuthenticationException;
import com.macro.mall.agent.proposal.ProposalStateException;
import com.macro.mall.agent.proposal.ProposalValidationException;
import com.macro.mall.agent.refund.RefundConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgentExceptionHandlerTest {
    private final AgentExceptionHandler handler = new AgentExceptionHandler();

    @Test
    void mapsAccessValidationAndStateErrors() {
        assertEquals(HttpStatus.UNAUTHORIZED,
                handler.handle(new ProposalAuthenticationException("login required")).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN,
                handler.handle(new ProposalAccessDeniedException("no")).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                handler.handle(new ProposalValidationException("bad")).getStatusCode());
        assertEquals(HttpStatus.CONFLICT,
                handler.handle(new ProposalStateException("changed")).getStatusCode());
        assertEquals(HttpStatus.CONFLICT,
                handler.handle(new RefundConflictException("reused")).getStatusCode());
    }
}
