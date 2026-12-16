package org.allright.serveruser.auth.jwt;

import io.jsonwebtoken.Claims;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.auth.exception.AuthErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JwtProvider 단위 테스트.
 * 스프링을 띄우지 않고 new 로 직접 만들어서 테스트한다.
 */
class JwtProviderTest {

    private static final String SECRET =
            "c2VydmVyLXVzZXItdGVzdC1zZWNyZXQta2V5LW11c3QtYmUtMzItYnl0ZXMtb3ItbW9yZQ==";
    private static final String OTHER_SECRET =
            "YW5vdGhlci1zZWNyZXQta2V5LWZvci1mb3JnZWQtdG9rZW4tdGVzdC0wMTIzNDU2Nzg5";

    private static final long ACCESS_MS = 1_800_000L;    // 30분
    private static final long REFRESH_MS = 604_800_000L; // 7일

    private final JwtProvider jwtProvider = new JwtProvider(SECRET, ACCESS_MS, REFRESH_MS);

    @Test
    @DisplayName("access 토큰에는 사번, type=access, 역할, 소속 정보가 담긴다")
    void access_토큰_생성() {
        String token = jwtProvider
                .createAccessToken(
                        "BR001",
                        "BRANCH_MANAGER",
                        "BRANCH",
                        "WH-BR-001",
                        "MOBILE"
                );

        Claims claims = jwtProvider.parseClaims(token);

        assertThat(claims.getSubject()).isEqualTo("BR001");
        assertThat(claims.get("type", String.class)).isEqualTo("access");
        assertThat(claims.get("role", String.class))
                .isEqualTo("BRANCH_MANAGER");
        assertThat(claims.get("tenancyType", String.class))
                .isEqualTo("BRANCH");
        assertThat(claims.get("tenancyCode", String.class))
                .isEqualTo("WH-BR-001");
        assertThat(claims.get("workContext", String.class))
                .isEqualTo("MOBILE");
        assertThat(jwtProvider.isRefreshToken(claims)).isFalse();
    }

    @Test
    @DisplayName("refresh 토큰에는 사번, type=refresh, id, client, 세션 ID가 담긴다")
    void refresh_토큰_생성() {
        String token = jwtProvider.createRefreshToken("HQ001", ClientType.WEB, "session-1");

        Claims claims = jwtProvider.parseClaims(token);

        assertThat(claims.getSubject()).isEqualTo("HQ001");
        assertThat(claims.getId()).isNotBlank();
        assertThat(jwtProvider.isRefreshToken(claims)).isTrue();
        assertThat(jwtProvider.getClientType(claims)).isEqualTo(ClientType.WEB);
        assertThat(jwtProvider.getSessionId(claims)).isEqualTo("session-1");
    }

    @Test
    @DisplayName("같은 사용자라도 refresh 토큰은 매번 다르게 발급된다")
    void refresh_토큰_재발급() {
        String first = jwtProvider.createRefreshToken("HQ001", ClientType.WEB, "session-1");
        String second = jwtProvider.createRefreshToken("HQ001", ClientType.WEB, "session-1");

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    @DisplayName("만료된 토큰을 파싱하면 TOKEN_EXPIRED 예외가 발생한다")
    void 만료된_토큰() {
        // 유효기간을 음수로 주면 만들자마자 만료된 토큰이 된다.
        JwtProvider expiredProvider = new JwtProvider(
                SECRET,
                -1_000L,
                -1_000L
        );
        String token = expiredProvider
                .createAccessToken(
                        "HQ001",
                        "HQ_MANAGER",
                        "HQ",
                        "HQ",
                        "DESK"
                );

        assertThatThrownBy(() -> jwtProvider.parseClaims(token))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.TOKEN_EXPIRED);
    }

    @Test
    @DisplayName("다른 비밀키로 위조된 토큰은 UNAUTHENTICATED 예외가 발생한다")
    void 다른_비밀키로_위조된_토큰() {
        JwtProvider otherProvider = new JwtProvider(OTHER_SECRET, ACCESS_MS, REFRESH_MS);
        String forged = otherProvider
                .createAccessToken("ADMIN",
                        "ADMIN",
                        "HQ",
                        "HQ",
                        "DESK"
                );

        assertThatThrownBy(() -> jwtProvider.parseClaims(forged))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UNAUTHENTICATED);
    }

    @Test
    @DisplayName("JWT 형식이 아닌 문자열은 UNAUTHENTICATED 예외가 발생한다")
    void 이상한_구조의_토큰() {
        assertThatThrownBy(() -> jwtProvider.parseClaims("not-a-jwt"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UNAUTHENTICATED);
    }

    @Test
    @DisplayName("빈 문자열은 UNAUTHENTICATED 예외가 발생한다")
    void 빈_토큰() {
        assertThatThrownBy(() -> jwtProvider.parseClaims(""))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UNAUTHENTICATED);
    }

    @Test
    @DisplayName("유효기간을 초 단위로 돌려준다")
    void 토큰_유효_시간() {
        assertThat(jwtProvider.getAccessTokenValiditySeconds()).isEqualTo(1_800L);
        assertThat(jwtProvider.getRefreshTokenValiditySeconds()).isEqualTo(604_800L);
    }

    @Test
    @DisplayName("Client claim이 없는 토큰에서 클라이언트를 꺼내면 REFRESH_TOKEN_INVALID")
    void client_claim_없음() {
        String accessToken = jwtProvider.createAccessToken(
                "HQ001", "HQ_MANAGER", "HQ", "HQ", "MOBILE");
        Claims claims = jwtProvider.parseClaims(accessToken);

        assertThatThrownBy(() -> jwtProvider.getClientType(claims))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);
    }
}
