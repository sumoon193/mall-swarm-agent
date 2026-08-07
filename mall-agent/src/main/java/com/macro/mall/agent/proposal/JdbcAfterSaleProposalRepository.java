package com.macro.mall.agent.proposal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

@Repository
public class JdbcAfterSaleProposalRepository implements AfterSaleProposalRepository {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcAfterSaleProposalRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void insert(AfterSaleProposal proposal) {
        jdbcTemplate.update("""
                        INSERT INTO after_sale_proposal (
                            id, order_id, member_id, merchant_order_no, provider,
                            provider_trade_no, refund_amount, reason, policy_id,
                            policy_version, status, version
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                proposal.id(),
                proposal.orderId(),
                proposal.memberId(),
                proposal.merchantOrderNo(),
                proposal.provider(),
                proposal.providerTradeNo(),
                proposal.refundAmount(),
                proposal.reason(),
                proposal.policyId(),
                proposal.policyVersion(),
                proposal.status().name(),
                proposal.version()
        );
    }

    @Override
    public Optional<AfterSaleProposal> findById(String proposalId) {
        return Optional.ofNullable(DataAccessUtils.singleResult(jdbcTemplate.query("""
                        SELECT id, order_id, member_id, merchant_order_no, provider,
                               provider_trade_no, refund_amount, reason, policy_id,
                               policy_version, status, version
                        FROM after_sale_proposal
                        WHERE id = ?
                        """,
                JdbcAfterSaleProposalRepository::mapProposal,
                proposalId
        )));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean confirmAndEnqueue(
            AfterSaleProposal expected,
            AfterSaleProposal confirmed,
            RefundRequestedEvent event
    ) {
        int updated = jdbcTemplate.update("""
                        UPDATE after_sale_proposal
                        SET status = ?, version = ?
                        WHERE id = ? AND status = ? AND version = ? AND member_id = ?
                        """,
                confirmed.status().name(),
                confirmed.version(),
                expected.id(),
                expected.status().name(),
                expected.version(),
                expected.memberId()
        );
        if (updated != 1) {
            return false;
        }

        jdbcTemplate.update("""
                        INSERT INTO outbox_event (
                            id, aggregate_type, aggregate_id, event_type, payload,
                            idempotency_key, status, attempts
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                event.eventId(),
                "AFTER_SALE_PROPOSAL",
                event.proposalId(),
                "REFUND_REQUESTED",
                toJson(event),
                event.idempotencyKey(),
                "PENDING",
                0
        );
        return true;
    }

    private String toJson(RefundRequestedEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("cannot serialize refund event", exception);
        }
    }

    private static AfterSaleProposal mapProposal(ResultSet resultSet, int rowNumber)
            throws SQLException {
        return new AfterSaleProposal(
                resultSet.getString("id"),
                resultSet.getLong("order_id"),
                resultSet.getLong("member_id"),
                resultSet.getString("merchant_order_no"),
                resultSet.getString("provider"),
                resultSet.getString("provider_trade_no"),
                resultSet.getBigDecimal("refund_amount"),
                resultSet.getString("reason"),
                resultSet.getString("policy_id"),
                resultSet.getString("policy_version"),
                ProposalStatus.valueOf(resultSet.getString("status")),
                resultSet.getLong("version")
        );
    }
}
