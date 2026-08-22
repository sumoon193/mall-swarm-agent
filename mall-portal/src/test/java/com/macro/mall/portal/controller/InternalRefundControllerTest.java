package com.macro.mall.portal.controller;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import com.macro.mall.portal.security.InternalServiceAuthenticator;
import com.macro.mall.portal.service.impl.TrustedRefundService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InternalRefundControllerTest {
    @Mock
    private InternalServiceAuthenticator authenticator;
    @Mock
    private TrustedRefundService refundService;

    private InternalRefundController controller;

    @BeforeEach
    void setUp() {
        controller = new InternalRefundController(authenticator, refundService);
    }

    @Test
    void authenticatesCallerAndExecutesTrustedRefundCommand() {
        TrustedRefundCommandDto command = new TrustedRefundCommandDto(
                42L, 7L, new BigDecimal("6.00"), "refund:proposal-1:v2");
        RefundExecutionResultDto expected = new RefundExecutionResultDto(
                "refund-1", "SUCCEEDED", "ALI-R-1");
        when(refundService.execute(command)).thenReturn(expected);

        CommonResult<RefundExecutionResultDto> response =
                controller.refund("service-token", command);

        verify(authenticator).requireValid("service-token");
        verify(refundService).execute(command);
        assertEquals(expected, response.getData());
    }

    @Test
    void authenticatesCallerBeforeReconcilingUnknownRefund() {
        RefundExecutionResultDto expected = new RefundExecutionResultDto(
                "refund-1", "SUCCEEDED", "refund:proposal-1:v2");
        when(refundService.reconcile("refund:proposal-1:v2")).thenReturn(expected);

        CommonResult<RefundExecutionResultDto> response = controller.reconcile(
                "service-token", "refund:proposal-1:v2");

        verify(authenticator).requireValid("service-token");
        verify(refundService).reconcile("refund:proposal-1:v2");
        assertEquals(expected, response.getData());
    }
}
