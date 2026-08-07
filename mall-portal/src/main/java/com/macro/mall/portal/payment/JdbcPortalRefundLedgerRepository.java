package com.macro.mall.portal.payment;

import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public class JdbcPortalRefundLedgerRepository implements PortalRefundLedgerRepository {
    private final JdbcTemplate jdbcTemplate;

    public JdbcPortalRefundLedgerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public PortalRefundClaim claim(
            String refundId,
            TrustedRefundCommandDto command,
            TrustedPaymentReference paymentReference,
            String fingerprint) {
        ExistingClaim existing = findClaim(command.idempotencyKey());
        if (existing != null) {
            return existing.fingerprint().equals(fingerprint)
                    ? PortalRefundClaim.DUPLICATE
                    : PortalRefundClaim.CONFLICT;
        }
        try {
            jdbcTemplate.update("""
                    INSERT INTO oms_refund_ledger (
                        refund_id, idempotency_key, order_id, member_id,
                        merchant_order_no, provider, provider_trade_no,
                        amount, fingerprint, status
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    refundId,
                    command.idempotencyKey(),
                    command.orderId(),
                    command.memberId(),
                    paymentReference.merchantOrderNo(),
                    paymentReference.provider().name(),
                    paymentReference.providerTradeNo(),
                    command.amount(),
                    fingerprint,
                    PortalRefundStatus.UNKNOWN.name());
            return PortalRefundClaim.NEW;
        } catch (DataIntegrityViolationException exception) {
            ExistingClaim concurrent = findClaim(command.idempotencyKey());
            if (concurrent == null) {
                throw exception;
            }
            return concurrent.fingerprint().equals(fingerprint)
                    ? PortalRefundClaim.DUPLICATE
                    : PortalRefundClaim.CONFLICT;
        }
    }

    @Override
    public RefundExecutionResultDto getResult(String idempotencyKey) {
        List<RefundExecutionResultDto> results = jdbcTemplate.query("""
                        SELECT refund_id, status, provider_refund_no
                        FROM oms_refund_ledger
                        WHERE idempotency_key = ?
                        """,
                (resultSet, rowNumber) -> new RefundExecutionResultDto(
                        resultSet.getString("refund_id"),
                        resultSet.getString("status"),
                        resultSet.getString("provider_refund_no")),
                idempotencyKey);
        if (results.isEmpty()) {
            throw new PaymentValidationException("Refund ledger entry does not exist");
        }
        return results.get(0);
    }

    @Override
    public PortalRefundRecord getRecord(String idempotencyKey) {
        List<PortalRefundRecord> records = jdbcTemplate.query("""
                        SELECT refund_id, idempotency_key, merchant_order_no,
                               provider_trade_no, status
                        FROM oms_refund_ledger
                        WHERE idempotency_key = ?
                        """,
                (resultSet, rowNumber) -> new PortalRefundRecord(
                        resultSet.getString("refund_id"),
                        resultSet.getString("idempotency_key"),
                        resultSet.getString("merchant_order_no"),
                        resultSet.getString("provider_trade_no"),
                        PortalRefundStatus.valueOf(resultSet.getString("status"))),
                idempotencyKey);
        if (records.isEmpty()) {
            throw new PaymentValidationException("Refund ledger entry does not exist");
        }
        return records.get(0);
    }

    @Override
    public void markSucceeded(
            String idempotencyKey,
            String refundId,
            String providerRefundNo) {
        updateStatus(idempotencyKey, refundId, PortalRefundStatus.SUCCEEDED, providerRefundNo, null);
    }

    @Override
    public void markUnknown(String idempotencyKey, String reason) {
        updateStatus(idempotencyKey, null, PortalRefundStatus.UNKNOWN, null, reason);
    }

    @Override
    public void markFailed(String idempotencyKey, String reason) {
        updateStatus(idempotencyKey, null, PortalRefundStatus.FAILED, null, reason);
    }

    private void updateStatus(
            String idempotencyKey,
            String refundId,
            PortalRefundStatus status,
            String providerRefundNo,
            String lastError) {
        int updated = jdbcTemplate.update("""
                        UPDATE oms_refund_ledger
                        SET refund_id = COALESCE(?, refund_id),
                            status = ?,
                            provider_refund_no = COALESCE(?, provider_refund_no),
                            last_error = ?
                        WHERE idempotency_key = ?
                          AND status IN ('EXECUTING', 'UNKNOWN')
                        """,
                refundId, status.name(), providerRefundNo, lastError, idempotencyKey);
        if (updated != 1) {
            throw new PaymentValidationException("Refund ledger entry does not exist");
        }
    }

    private ExistingClaim findClaim(String idempotencyKey) {
        List<ExistingClaim> claims = jdbcTemplate.query("""
                        SELECT fingerprint
                        FROM oms_refund_ledger
                        WHERE idempotency_key = ?
                        """,
                (resultSet, rowNumber) -> new ExistingClaim(
                        resultSet.getString("fingerprint").stripTrailing()),
                idempotencyKey);
        return claims.isEmpty() ? null : claims.get(0);
    }

    private record ExistingClaim(String fingerprint) {
    }
}
