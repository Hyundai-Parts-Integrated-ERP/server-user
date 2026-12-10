package org.allright.serveruser.user.domain;

import org.allright.serveruser.auth.domain.ClientType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

class LoginHistoryTest {

    private static final OffsetDateTime NOW = OffsetDateTime.of(
            2026, 12, 4, 18, 0, 0, 0,
            ZoneOffset.ofHours(9));

    private static User branchUser() {
        return User.builder()
                .employeeNumber("BR001")
                .name("이상철")
                .encodedPassword("encoded")
                .tenancyType(TenancyType.BRANCH)
                .tenancyCode("WH-BR-001")
                .tenancyName("서울 강남지점")
                .role(Role.BRANCH_MANAGER)
                .workContext(WorkContext.DESK)
                .status(UserStatus.ACTIVE)
                .build();
    }

    @Test
    @DisplayName("사용자의 사번과 로그인 시점 소속을 복사해서 이력을 만든다")
    void 사용자_정보_복사() {
        LoginHistory history = LoginHistory.of(branchUser(), ClientType.WEB, "Mozilla/5.0", NOW);

        assertThat(history.getEmployeeNumber()).isEqualTo("BR001");
        assertThat(history.getTenancyCode()).isEqualTo("WH-BR-001");
        assertThat(history.getTenancyName()).isEqualTo("서울 강남지점");
        assertThat(history.getClientType()).isEqualTo(ClientType.WEB);
        assertThat(history.getUserAgent()).isEqualTo("Mozilla/5.0");
        assertThat(history.getLoggedInAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("User-Agent가 없거나 공백이면 null로 저장한다")
    void UA_없음(String userAgent) {
        LoginHistory history = LoginHistory.of(branchUser(), ClientType.WEB, userAgent, NOW);

        assertThat(history.getUserAgent()).isNull();
    }

    @Test
    @DisplayName("User-Agent가 500자를 넘으면 500자까지만 저장한다")
    void UA_길이_초과() {
        String longUserAgent = "a".repeat(501);

        LoginHistory history = LoginHistory.of(branchUser(), ClientType.WEB, longUserAgent, NOW);

        assertThat(history.getUserAgent()).hasSize(500);
    }

    @Test
    @DisplayName("User-Agent가 정확히 500자면 그대로 저장한다")
    void UA_길이_경계() {
        String userAgent = "a".repeat(500);

        LoginHistory history = LoginHistory.of(branchUser(), ClientType.WEB, userAgent, NOW);

        assertThat(history.getUserAgent()).isEqualTo(userAgent);
    }
}