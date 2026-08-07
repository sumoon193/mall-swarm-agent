package com.macro.mall.agent.proposal;

import cn.dev33.satoken.jwt.SaJwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class MemberJwtVerifier {
    private static final String LOGIN_TYPE = "memberLogin";

    private final String jwtSecretKey;
    private final String tokenPrefix;

    public MemberJwtVerifier(
            @Value("${MALL_JWT_SECRET:}") String jwtSecretKey,
            @Value("${sa-token.token-prefix:Bearer}") String tokenPrefix
    ) {
        if (!StringUtils.hasText(jwtSecretKey)) {
            throw new IllegalStateException("member login JWT secret is required");
        }
        this.jwtSecretKey = jwtSecretKey;
        this.tokenPrefix = tokenPrefix;
    }

    public Long verifyAuthorization(String authorization) {
        String marker = tokenPrefix + " ";
        if (!StringUtils.hasText(authorization) || !authorization.startsWith(marker)) {
            throw denied();
        }
        String token = authorization.substring(marker.length()).trim();
        if (!StringUtils.hasText(token)) {
            throw denied();
        }
        try {
            Object loginId = SaJwtUtil.getPayloadsNotCheck(
                    token, LOGIN_TYPE, jwtSecretKey).get(SaJwtUtil.LOGIN_ID);
            long memberId = Long.parseLong(String.valueOf(loginId));
            if (memberId <= 0) {
                throw denied();
            }
            return memberId;
        } catch (ProposalAuthenticationException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw denied();
        }
    }

    private static ProposalAuthenticationException denied() {
        return new ProposalAuthenticationException("authenticated member is required");
    }
}
