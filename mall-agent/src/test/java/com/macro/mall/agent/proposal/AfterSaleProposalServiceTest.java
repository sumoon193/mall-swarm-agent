package com.macro.mall.agent.proposal;

import com.macro.mall.agent.client.PortalOrderClient;
import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.TrustedPaymentReferenceDto;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import feign.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AfterSaleProposalServiceTest {
    @Mock
    private PortalOrderClient portalOrderClient;
    @Mock
    private MemberIdentityProvider identityProvider;
    @Mock
    private AfterSaleProposalRepository repository;
    @Mock
    private RefundPolicy refundPolicy;
    @Mock
    private ProposalIdGenerator idGenerator;

    private AfterSaleProposalService service;

    @BeforeEach
    void setUp() {
        service = new AfterSaleProposalService(
                portalOrderClient,
                identityProvider,
                repository,
                refundPolicy,
                idGenerator,
                "internal-token"
        );
    }

    @Test
    void createsDraftFromServerIdentityTrustedPaymentAndVersionedPolicy() {
        when(identityProvider.currentMemberId()).thenReturn(7L);
        TrustedPaymentReferenceDto payment = paymentReference(42L, 7L, "10.00");
        when(portalOrderClient.getPaymentReference("internal-token", 42L, 7L))
                .thenReturn(CommonResult.success(payment));
        when(refundPolicy.evaluate(payment, new BigDecimal("6.00"), "商品破损"))
                .thenReturn(new RefundPolicyDecision(true, "after-sale", "2026.08", new BigDecimal("10.00")));
        when(idGenerator.nextId()).thenReturn("proposal-1");

        AfterSaleProposal proposal = service.create(
                new CreateProposalCommand(42L, new BigDecimal("6.00"), "商品破损"));

        assertEquals("proposal-1", proposal.id());
        assertEquals(7L, proposal.memberId());
        assertEquals("ALI-9001", proposal.providerTradeNo());
        assertEquals("2026.08", proposal.policyVersion());
        assertEquals(ProposalStatus.DRAFT, proposal.status());
        assertEquals(1L, proposal.version());
        verify(repository).insert(proposal);
    }

    @Test
    void refusesARefundAboveTheTrustedPaidAmount() {
        when(identityProvider.currentMemberId()).thenReturn(7L);
        when(portalOrderClient.getPaymentReference("internal-token", 42L, 7L))
                .thenReturn(CommonResult.success(paymentReference(42L, 7L, "10.00")));

        assertThrows(ProposalValidationException.class, () -> service.create(
                new CreateProposalCommand(42L, new BigDecimal("10.01"), "商品破损")));
    }

    @Test
    void mapsPortalOrderOwnershipRejectionToAccessDenied() {
        when(identityProvider.currentMemberId()).thenReturn(7L);
        when(portalOrderClient.getPaymentReference("internal-token", 42L, 7L))
                .thenThrow(portalForbidden());

        assertThrows(ProposalAccessDeniedException.class, () -> service.create(
                new CreateProposalCommand(42L, new BigDecimal("1.00"), "not my order")));
    }

    @Test
    void confirmationRequiresTheSameAuthenticatedMember() {
        when(identityProvider.currentMemberId()).thenReturn(8L);
        when(repository.findById("proposal-1")).thenReturn(Optional.of(draftProposal(7L)));

        assertThrows(ProposalAccessDeniedException.class,
                () -> service.confirm("proposal-1", 1L));
    }

    @Test
    void confirmationUsesCompareAndSetVersionTransition() {
        AfterSaleProposal draft = draftProposal(7L);
        when(identityProvider.currentMemberId()).thenReturn(7L);
        when(repository.findById("proposal-1")).thenReturn(Optional.of(draft));
        when(repository.confirmAndEnqueue(any(), any(), any())).thenReturn(true);

        AfterSaleProposal confirmed = service.confirm("proposal-1", 1L);

        assertEquals(ProposalStatus.CONFIRMED, confirmed.status());
        assertEquals(2L, confirmed.version());
        ArgumentCaptor<RefundRequestedEvent> event = ArgumentCaptor.forClass(RefundRequestedEvent.class);
        verify(repository).confirmAndEnqueue(eq(draft), eq(confirmed), event.capture());
        assertEquals("refund:proposal-1:v2", event.getValue().idempotencyKey());
        assertEquals(42L, event.getValue().orderId());
        assertEquals(7L, event.getValue().memberId());
    }

    private static TrustedPaymentReferenceDto paymentReference(
            long orderId, long memberId, String amount) {
        return new TrustedPaymentReferenceDto(
                orderId,
                memberId,
                "MALL-42",
                "ALIPAY",
                "ALI-9001",
                new BigDecimal(amount)
        );
    }

    private static AfterSaleProposal draftProposal(long memberId) {
        return new AfterSaleProposal(
                "proposal-1",
                42L,
                memberId,
                "MALL-42",
                "ALIPAY",
                "ALI-9001",
                new BigDecimal("6.00"),
                "商品破损",
                "after-sale",
                "2026.08",
                ProposalStatus.DRAFT,
                1L
        );
    }

    private static FeignException portalForbidden() {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "/internal/orders/42/payment-reference",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                new RequestTemplate());
        Response response = Response.builder()
                .status(403)
                .reason("Forbidden")
                .request(request)
                .headers(Map.of())
                .build();
        return FeignException.errorStatus(
                "PortalOrderClient#getPaymentReference", response);
    }
}
