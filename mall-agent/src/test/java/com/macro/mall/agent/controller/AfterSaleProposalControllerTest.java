package com.macro.mall.agent.controller;

import com.macro.mall.agent.proposal.AfterSaleProposal;
import com.macro.mall.agent.proposal.AfterSaleProposalService;
import com.macro.mall.agent.proposal.CreateProposalCommand;
import com.macro.mall.agent.proposal.ProposalStatus;
import com.macro.mall.common.api.CommonResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AfterSaleProposalControllerTest {
    @Mock
    private AfterSaleProposalService service;

    private AfterSaleProposalController controller;

    @BeforeEach
    void setUp() {
        controller = new AfterSaleProposalController(service);
    }

    @Test
    void createsProposalWithoutAcceptingOrReturningProviderCredentials() {
        CreateProposalCommand command = new CreateProposalCommand(
                42L, new BigDecimal("6.00"), "商品破损");
        when(service.create(command)).thenReturn(proposal(ProposalStatus.DRAFT, 1L));

        CommonResult<AfterSaleProposalView> response = controller.create(command);

        verify(service).create(command);
        assertEquals("proposal-1", response.getData().proposalId());
        assertEquals("DRAFT", response.getData().status());
        assertFalse(response.getData().toString().contains("ALI-9001"));
    }

    @Test
    void confirmsProposalWithExpectedVersion() {
        when(service.confirm("proposal-1", 1L))
                .thenReturn(proposal(ProposalStatus.CONFIRMED, 2L));

        CommonResult<AfterSaleProposalView> response = controller.confirm(
                "proposal-1", new ConfirmProposalRequest(1L));

        verify(service).confirm("proposal-1", 1L);
        assertEquals("CONFIRMED", response.getData().status());
        assertEquals(2L, response.getData().version());
    }

    private static AfterSaleProposal proposal(ProposalStatus status, long version) {
        return new AfterSaleProposal(
                "proposal-1", 42L, 7L, "MALL-42", "ALIPAY", "ALI-9001",
                new BigDecimal("6.00"), "商品破损", "after-sale", "2026.08",
                status, version);
    }
}
