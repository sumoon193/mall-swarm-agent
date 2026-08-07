package com.macro.mall.agent.proposal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SaTokenMemberIdentityProviderTest {
    @Test
    void readsIdentityFromTheSharedMemberLoginJwt() {
        MemberJwtVerifier verifier = mock(MemberJwtVerifier.class);
        when(verifier.verifyAuthorization("Bearer token")).thenReturn(42L);

        SaTokenMemberIdentityProvider provider =
                new SaTokenMemberIdentityProvider(verifier);

        assertEquals(42L, provider.currentMemberId("Bearer token"));
        verify(verifier).verifyAuthorization("Bearer token");
    }

    @Test
    void memberLoginVerifierUsesTheConfiguredJwtSecret() {
        MemberJwtVerifier verifier = new MemberJwtVerifier("integration-secret", "Bearer");
        String token = cn.dev33.satoken.jwt.SaJwtUtil.createToken(
                "memberLogin", 7L, java.util.Map.of(), "integration-secret");

        assertEquals(7L, verifier.verifyAuthorization("Bearer " + token));
    }

    @Test
    void memberLoginVerifierRejectsMissingJwtSecret() {
        assertThrows(IllegalStateException.class,
                () -> new MemberJwtVerifier("", "Bearer"));
    }
}
