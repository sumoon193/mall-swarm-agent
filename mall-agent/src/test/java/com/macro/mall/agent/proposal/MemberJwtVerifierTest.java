package com.macro.mall.agent.proposal;

import cn.dev33.satoken.jwt.SaJwtUtil;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MemberJwtVerifierTest {
    private static final String SECRET = "member-jwt-test-secret";

    @Test
    void verifiesPortalMemberLoginJwt() {
        String token = SaJwtUtil.createToken("memberLogin", 42L, Map.of(), SECRET);

        assertEquals(42L, Long.parseLong(String.valueOf(
                SaJwtUtil.getPayloadsNotCheck(token, "memberLogin", SECRET)
                        .get(SaJwtUtil.LOGIN_ID))));

        MemberJwtVerifier verifier = new MemberJwtVerifier(SECRET, "Bearer");

        assertEquals(42L, verifier.verifyAuthorization("Bearer " + token));
    }

    @Test
    void rejectsAnotherLoginType() {
        String token = SaJwtUtil.createToken("login", 42L, Map.of(), SECRET);
        MemberJwtVerifier verifier = new MemberJwtVerifier(SECRET, "Bearer");

        assertThrows(ProposalAuthenticationException.class,
                () -> verifier.verifyAuthorization("Bearer " + token));
    }

    @Test
    void rejectsMissingOrWrongCredentials() {
        MemberJwtVerifier verifier = new MemberJwtVerifier(SECRET, "Bearer");
        String token = SaJwtUtil.createToken("memberLogin", 42L, Map.of(), "wrong-secret");

        assertThrows(ProposalAuthenticationException.class,
                () -> verifier.verifyAuthorization(null));
        assertThrows(ProposalAuthenticationException.class,
                () -> verifier.verifyAuthorization("Bearer " + token));
        assertThrows(IllegalStateException.class,
                () -> new MemberJwtVerifier("", "Bearer"));
    }
}
