package com.macro.mall.agent.proposal;

import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class UuidProposalIdGenerator implements ProposalIdGenerator {
    @Override
    public String nextId() {
        return UUID.randomUUID().toString();
    }
}
