package com.macro.mall.agent.proposal;

import cn.dev33.satoken.context.SaHolder;
import org.springframework.stereotype.Component;

@Component
public class SaTokenMemberIdentityProvider implements MemberIdentityProvider {
    private final MemberJwtVerifier jwtVerifier;

    public SaTokenMemberIdentityProvider(MemberJwtVerifier jwtVerifier) {
        this.jwtVerifier = jwtVerifier;
    }

    @Override
    public Long currentMemberId() {
        return currentMemberId(SaHolder.getRequest().getHeader("Authorization"));
    }

    Long currentMemberId(String authorization) {
        return jwtVerifier.verifyAuthorization(authorization);
    }
}
