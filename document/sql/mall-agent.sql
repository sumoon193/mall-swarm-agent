CREATE TABLE IF NOT EXISTS `oms_order_payment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `merchant_order_no` varchar(64) NOT NULL,
  `provider` varchar(32) NOT NULL,
  `provider_trade_no` varchar(128) NOT NULL,
  `amount` decimal(10, 2) NOT NULL,
  `status` varchar(32) NOT NULL,
  `paid_at` datetime(3) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_provider` (`order_id`, `provider`),
  UNIQUE KEY `uk_provider_trade` (`provider`, `provider_trade_no`),
  UNIQUE KEY `uk_merchant_provider` (`merchant_order_no`, `provider`),
  CONSTRAINT `fk_order_payment_order` FOREIGN KEY (`order_id`) REFERENCES `oms_order` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务端可信订单支付流水';

CREATE TABLE IF NOT EXISTS `oms_refund_ledger` (
  `refund_id` varchar(64) NOT NULL,
  `idempotency_key` varchar(128) NOT NULL,
  `order_id` bigint NOT NULL,
  `member_id` bigint NOT NULL,
  `merchant_order_no` varchar(64) NOT NULL,
  `provider` varchar(32) NOT NULL,
  `provider_trade_no` varchar(128) NOT NULL,
  `amount` decimal(10, 2) NOT NULL,
  `fingerprint` char(64) NOT NULL,
  `status` varchar(32) NOT NULL,
  `provider_refund_no` varchar(128) NULL,
  `last_error` varchar(128) NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`refund_id`),
  UNIQUE KEY `uk_refund_idempotency` (`idempotency_key`),
  KEY `idx_refund_order_status` (`order_id`, `status`),
  CONSTRAINT `fk_refund_order` FOREIGN KEY (`order_id`) REFERENCES `oms_order` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务端可信退款账本';

CREATE TABLE IF NOT EXISTS `after_sale_proposal` (
  `id` varchar(64) NOT NULL,
  `order_id` bigint NOT NULL,
  `member_id` bigint NOT NULL,
  `merchant_order_no` varchar(64) NOT NULL,
  `provider` varchar(32) NOT NULL,
  `provider_trade_no` varchar(128) NOT NULL,
  `refund_amount` decimal(10, 2) NOT NULL,
  `reason` varchar(500) NOT NULL,
  `policy_id` varchar(64) NOT NULL,
  `policy_version` varchar(64) NOT NULL,
  `status` varchar(32) NOT NULL,
  `version` bigint NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `idx_proposal_member_order` (`member_id`, `order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='售后 Agent 提案';

CREATE TABLE IF NOT EXISTS `outbox_event` (
  `id` varchar(128) NOT NULL,
  `aggregate_type` varchar(64) NOT NULL,
  `aggregate_id` varchar(64) NOT NULL,
  `event_type` varchar(64) NOT NULL,
  `payload` json NOT NULL,
  `idempotency_key` varchar(128) NOT NULL,
  `status` varchar(32) NOT NULL,
  `attempts` int NOT NULL DEFAULT 0,
  `last_error` varchar(500) NULL,
  `available_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `published_at` datetime(3) NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_outbox_idempotency` (`idempotency_key`),
  KEY `idx_outbox_publish` (`status`, `available_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='可靠消息 Outbox';

CREATE TABLE IF NOT EXISTS `inbox_message` (
  `event_id` varchar(128) NOT NULL,
  `fingerprint` char(64) NOT NULL,
  `received_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`event_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='消费消息去重 Inbox';

CREATE TABLE IF NOT EXISTS `side_effect_ledger` (
  `event_id` varchar(128) NOT NULL,
  `proposal_id` varchar(64) NOT NULL,
  `order_id` bigint NOT NULL,
  `idempotency_key` varchar(128) NOT NULL,
  `fingerprint` char(64) NOT NULL,
  `status` varchar(32) NOT NULL,
  `refund_id` varchar(128) NULL,
  `provider_refund_no` varchar(128) NULL,
  `last_error` varchar(500) NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`event_id`),
  UNIQUE KEY `uk_side_effect_idempotency` (`idempotency_key`),
  KEY `idx_side_effect_status` (`status`, `updated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='外部退款副作用账本';
