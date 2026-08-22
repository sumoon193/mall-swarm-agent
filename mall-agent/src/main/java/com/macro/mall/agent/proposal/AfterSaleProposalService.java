package com.macro.mall.agent.proposal;

import com.macro.mall.agent.client.PortalOrderClient;
import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.TrustedPaymentReferenceDto;
import feign.FeignException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class AfterSaleProposalService {
    private final PortalOrderClient portalOrderClient;
    private final MemberIdentityProvider identityProvider;
    private final AfterSaleProposalRepository repository;
    private final RefundPolicy refundPolicy;
    private final ProposalIdGenerator idGenerator;
    private final String internalServiceToken;

    public AfterSaleProposalService(
            PortalOrderClient portalOrderClient,
            MemberIdentityProvider identityProvider,
            AfterSaleProposalRepository repository,
            RefundPolicy refundPolicy,
            ProposalIdGenerator idGenerator,
            @Value("${mall.internal-service-token:}") String internalServiceToken
    ) {
        this.portalOrderClient = portalOrderClient;
        this.identityProvider = identityProvider;
        this.repository = repository;
        this.refundPolicy = refundPolicy;
        this.idGenerator = idGenerator;
        this.internalServiceToken = internalServiceToken;
    }

    @Transactional(rollbackFor = Exception.class)
    public AfterSaleProposal create(CreateProposalCommand command) {
        validateCreateCommand(command);
        Long memberId = identityProvider.currentMemberId();
        CommonResult<TrustedPaymentReferenceDto> response;
        try {
            response = portalOrderClient.getPaymentReference(
                    internalServiceToken, command.orderId(), memberId);
        } catch (FeignException exception) {
            if (exception.status() == 403 || exception.status() == 404) {
                throw new ProposalAccessDeniedException(
                        "order does not belong to the authenticated member");
            }
            throw exception;
        }
        TrustedPaymentReferenceDto payment = response == null ? null : response.getData();
        if (payment == null
                || !Objects.equals(payment.orderId(), command.orderId())
                || !Objects.equals(payment.memberId(), memberId)) {
            throw new ProposalValidationException("trusted order payment reference is unavailable");
        }
        if (command.requestedRefundAmount().compareTo(payment.paidAmount()) > 0) {
            throw new ProposalValidationException("requested refund exceeds the paid amount");
        }

        RefundPolicyDecision decision = refundPolicy.evaluate(
                payment, command.requestedRefundAmount(), command.reason());
        if (!decision.allowed()
                || command.requestedRefundAmount().compareTo(decision.maximumRefundAmount()) > 0) {
            throw new ProposalValidationException("refund policy rejected the proposal");
        }

        AfterSaleProposal proposal = new AfterSaleProposal(
                idGenerator.nextId(),
                payment.orderId(),
                payment.memberId(),
                payment.merchantOrderNo(),
                payment.provider(),
                payment.providerTradeNo(),
                command.requestedRefundAmount(),
                command.reason(),
                decision.policyId(),
                decision.policyVersion(),
                ProposalStatus.DRAFT,
                1L
        );
        repository.insert(proposal);
        return proposal;
    }

    @Transactional(rollbackFor = Exception.class)
    public AfterSaleProposal confirm(String proposalId, long expectedVersion) {
        Long memberId = identityProvider.currentMemberId();
        AfterSaleProposal proposal = repository.findById(proposalId)
                .orElseThrow(() -> new ProposalAccessDeniedException("proposal is unavailable"));
        if (!Objects.equals(proposal.memberId(), memberId)) {
            throw new ProposalAccessDeniedException("proposal does not belong to the authenticated member");
        }
        if (proposal.version() != expectedVersion) {
            throw new ProposalStateException("proposal version changed before confirmation");
        }
        AfterSaleProposal confirmed = proposal.confirmed();
        RefundRequestedEvent event = RefundRequestedEvent.from(confirmed);
        if (!repository.confirmAndEnqueue(proposal, confirmed, event)) {
            throw new ProposalStateException("proposal was modified concurrently");
        }
        return confirmed;
    }

    private static void validateCreateCommand(CreateProposalCommand command) {
        if (command == null || command.orderId() == null || command.orderId() <= 0
                || command.requestedRefundAmount() == null
                || command.requestedRefundAmount().signum() <= 0
                || command.reason() == null || command.reason().isBlank()) {
            throw new ProposalValidationException("proposal command is incomplete");
        }
    }
}
