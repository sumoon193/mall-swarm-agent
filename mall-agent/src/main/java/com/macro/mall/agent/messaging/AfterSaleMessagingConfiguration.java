package com.macro.mall.agent.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class AfterSaleMessagingConfiguration {
    @Bean
    DirectExchange afterSaleExchange(
            @Value("${mall.messaging.exchange:mall.after-sale}") String name) {
        return new DirectExchange(name, true, false);
    }

    @Bean
    DirectExchange afterSaleDeadLetterExchange(
            @Value("${mall.messaging.dead-letter-exchange:mall.after-sale.dlx}") String name) {
        return new DirectExchange(name, true, false);
    }

    @Bean
    Queue refundRequestedQueue(
            @Value("${mall.messaging.refund-queue:mall.refund.requested}") String name,
            @Value("${mall.messaging.dead-letter-exchange:mall.after-sale.dlx}") String deadLetterExchange,
            @Value("${mall.messaging.dead-letter-routing-key:refund.requested.dead}") String deadLetterRoutingKey) {
        return QueueBuilder.durable(name)
                .deadLetterExchange(deadLetterExchange)
                .deadLetterRoutingKey(deadLetterRoutingKey)
                .build();
    }

    @Bean
    Queue refundDeadLetterQueue(
            @Value("${mall.messaging.dead-letter-queue:mall.refund.requested.dlq}") String name) {
        return QueueBuilder.durable(name).build();
    }

    @Bean
    Binding refundRequestedBinding(
            Queue refundRequestedQueue,
            DirectExchange afterSaleExchange,
            @Value("${mall.messaging.refund-routing-key:refund.requested}") String routingKey) {
        return BindingBuilder.bind(refundRequestedQueue).to(afterSaleExchange).with(routingKey);
    }

    @Bean
    Binding refundDeadLetterBinding(
            Queue refundDeadLetterQueue,
            DirectExchange afterSaleDeadLetterExchange,
            @Value("${mall.messaging.dead-letter-routing-key:refund.requested.dead}") String routingKey) {
        return BindingBuilder.bind(refundDeadLetterQueue).to(afterSaleDeadLetterExchange).with(routingKey);
    }
}
