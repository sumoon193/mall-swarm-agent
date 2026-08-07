package com.macro.mall.portal;

import com.mongodb.client.result.DeleteResult;
import com.macro.mall.portal.dao.OrderPaymentRecordDao;
import com.macro.mall.portal.payment.OrderPaymentRecord;
import com.macro.mall.portal.payment.PaymentProvider;
import com.macro.mall.portal.payment.PaymentStatus;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "MALL_LIVE_INTEGRATION", matches = "true")
class PortalRealInfrastructureTest {
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private StringRedisTemplate redisTemplate;
    @Autowired
    private RabbitTemplate rabbitTemplate;
    @Autowired
    private OrderPaymentRecordDao orderPaymentRecordDao;

    @Test
    void readsAndWritesEveryPortalInfrastructureDependency() {
        Integer orderCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM oms_order", Integer.class);
        assertNotNull(orderCount);
        assertTrue(orderCount > 0);

        String smokeId = "smoke-" + UUID.randomUUID();
        mongoTemplate.insert(new Document("_id", smokeId).append("status", "verified"),
                "integration_smoke");
        Document stored = mongoTemplate.findById(smokeId, Document.class, "integration_smoke");
        assertEquals("verified", stored.getString("status"));
        DeleteResult deleted = mongoTemplate.remove(
                new org.springframework.data.mongodb.core.query.Query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is(smokeId)),
                "integration_smoke");
        assertEquals(1L, deleted.getDeletedCount());

        String redisKey = "mall:portal:smoke:" + UUID.randomUUID();
        redisTemplate.opsForValue().set(redisKey, "verified");
        assertEquals("verified", redisTemplate.opsForValue().get(redisKey));
        assertTrue(Boolean.TRUE.equals(redisTemplate.delete(redisKey)));

        assertNotNull(rabbitTemplate.execute(channel -> channel.getConnection()));
    }

    @Test
    @Transactional
    void mapsTrustedPaymentReferenceThroughRealMySql() {
        Long orderId = jdbcTemplate.queryForObject(
                "SELECT o.id FROM oms_order o "
                        + "LEFT JOIN oms_order_payment p ON p.order_id = o.id "
                        + "WHERE p.id IS NULL ORDER BY o.id LIMIT 1",
                Long.class);
        assertNotNull(orderId);

        String providerTradeNo = "live-mapping-" + UUID.randomUUID();
        OrderPaymentRecord expected = new OrderPaymentRecord(
                null,
                orderId,
                "live-mapping-order-" + UUID.randomUUID(),
                PaymentProvider.ALIPAY,
                providerTradeNo,
                new BigDecimal("1.00"),
                PaymentStatus.SUCCEEDED,
                Instant.now());

        assertEquals(1, orderPaymentRecordDao.insert(expected));
        OrderPaymentRecord actual = orderPaymentRecordDao.findByOrderIdAndProvider(
                orderId, PaymentProvider.ALIPAY.name());

        assertNotNull(actual);
        assertEquals(orderId, actual.orderId());
        assertEquals(PaymentProvider.ALIPAY, actual.provider());
        assertEquals(providerTradeNo, actual.providerTradeNo());
        assertEquals(0, expected.amount().compareTo(actual.amount()));
        assertEquals(PaymentStatus.SUCCEEDED, actual.status());
        assertNotNull(actual.paidAt());
    }
}
