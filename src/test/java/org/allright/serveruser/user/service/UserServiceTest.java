package org.allright.serveruser.user.service;

import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.user.domain.*;
import org.allright.serveruser.user.dto.request.ChangePasswordRequest;
import org.allright.serveruser.user.dto.response.LoginHistoryResponse;
import org.allright.serveruser.user.dto.response.MyInfoResponse;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.auth.repository.RefreshTokenRepository;
import org.allright.serveruser.user.repository.LoginHistoryRepository;
import org.allright.serveruser.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String EMPLOYEE_NUMBER = "HQ001";
    private static final String CURRENT_PASSWORD = "currentPassword1234";
    private static final String NEW_PASSWORD = "newPassword1234";
    private static final OffsetDateTime CREATED_AT = OffsetDateTime
            .of(2026, 1, 1, 9, 0, 0, 0, ZoneOffset.ofHours(9));

    // 테스트 시각 고정: 2026-12-04 18:00 (KST)
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T09:00:00Z"),
            ZoneId.of("Asia/Seoul"));
    private static final OffsetDateTime NOW = OffsetDateTime.now(CLOCK);

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private LoginHistoryRepository loginHistoryRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository, refreshTokenRepository, loginHistoryRepository,
                passwordEncoder, CLOCK);
    }

    private User createUser(UserStatus status) {
        return User.builder()
                .employeeNumber(EMPLOYEE_NUMBER)
                .name("홍길동")
                .encodedPassword(passwordEncoder.encode(CURRENT_PASSWORD))
                .tenancyType(TenancyType.HQ)
                .tenancyCode("HQ")
                .tenancyName("본사")
                .role(Role.HQ_STAFF)
                .position("대리")
                .workContext(WorkContext.DESK)
                .status(status)
                .createdAt(CREATED_AT)
                .build();
    }

    @Nested
    @DisplayName("changePassword")
    class ChangePassword {

        @Test
        @DisplayName("성공: 새 비밀번호로 저장되고, 리프레시 토큰이 폐기된다")
        void 비밀번호_변경_성공() {
            User user = createUser(UserStatus.ACTIVE);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(user));

            userService.changePassword(EMPLOYEE_NUMBER,
                    new ChangePasswordRequest(CURRENT_PASSWORD, NEW_PASSWORD));

            assertThat(passwordEncoder.matches(NEW_PASSWORD, user.getPassword())).isTrue();
            assertThat(user.getPassword()).isNotEqualTo(NEW_PASSWORD);
            assertThat(user.isPasswordChangeRequired()).isFalse();
            assertThat(user.getPasswordChangedAt()).isEqualTo(NOW);
            assertThat(user.getUpdatedAt()).isEqualTo(NOW);
            verify(refreshTokenRepository).deleteAll(EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("성공: PENDING 사용자는 변경 후 ACTIVE가 된다")
        void PEDING_TO_ACTIVE() {
            User user = createUser(UserStatus.PENDING);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(user));

            userService.changePassword(EMPLOYEE_NUMBER,
                    new ChangePasswordRequest(CURRENT_PASSWORD, NEW_PASSWORD));

            assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        }

        @Test
        @DisplayName("실패: 사용자가 없으면 USER_NOT_FOUND")
        void 사용자를_찾을_수_없다() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() -> userService.changePassword(EMPLOYEE_NUMBER,
                    new ChangePasswordRequest(CURRENT_PASSWORD, NEW_PASSWORD)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND);
        }

        @Test
        @DisplayName("실패: 현재 비밀번호가 틀리면 INVALID_CURRENT_PASSWORD, 비밀번호는 그대로")
        void 현재_비밀번호가_틀릴_경우() {
            User user = createUser(UserStatus.ACTIVE);
            String before = user.getPassword();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.changePassword(EMPLOYEE_NUMBER,
                    new ChangePasswordRequest("wrong-password", NEW_PASSWORD)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.INVALID_CURRENT_PASSWORD);

            assertThat(user.getPassword()).isEqualTo(before);
            verify(refreshTokenRepository, never()).deleteAll(anyString());
        }

        @Test
        @DisplayName("실패: 새 비밀번호가 현재와 같으면 SAME_AS_CURRENT_PASSWORD")
        void 새_비밀번호가_같은_경우() {
            User user = createUser(UserStatus.ACTIVE);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.changePassword(EMPLOYEE_NUMBER,
                    new ChangePasswordRequest(CURRENT_PASSWORD, CURRENT_PASSWORD)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.SAME_AS_CURRENT_PASSWORD);

            verify(refreshTokenRepository, never()).deleteAll(anyString());
        }
    }

    @Nested
    @DisplayName("getMyInfo")
    class GetMyInfo {

        @Test
        @DisplayName("성공: 사용자 정보를 MyInfoResponse로 돌려준다.")
        void 본인_정보_조회() {
            User user = createUser(UserStatus.ACTIVE);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(user));

            MyInfoResponse response = userService.getMyInfo(EMPLOYEE_NUMBER);

            assertThat(response.employeeNumber()).isEqualTo(EMPLOYEE_NUMBER);
            assertThat(response.name()).isEqualTo("홍길동");
            assertThat(response.role()).isEqualTo(Role.HQ_STAFF);
            assertThat(response.tenancyType()).isEqualTo(TenancyType.HQ);
            assertThat(response.tenancyCode()).isEqualTo("HQ");
            assertThat(response.tenancyName()).isEqualTo("본사");
            assertThat(response.position()).isEqualTo("대리");
            assertThat(response.workContext()).isEqualTo(WorkContext.DESK);
            assertThat(response.status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        }

        @Test
        @DisplayName("성공: 로그인, 비밀번호 변경 이력이 없으면 해당 시각은 null")
        void 이력_없는_사용자() {
            User user = createUser(UserStatus.PENDING);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(user));

            MyInfoResponse response = userService.getMyInfo(EMPLOYEE_NUMBER);

            assertThat(response.status()).isEqualTo(UserStatus.PENDING);
            assertThat(response.lastLoginAt()).isNull();
            assertThat(response.passwordChangedAt()).isNull();
        }

        @Test
        @DisplayName("성공: 로그인, 비밀번호 변경 이력이 있으면 해당 시각을 반환한다.")
        void 이력_있는_사용자() {
            User user = createUser(UserStatus.ACTIVE);
            user.updateLastLogin(NOW);
            user.changePassword(passwordEncoder.encode(NEW_PASSWORD), NOW);

            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(user));

            MyInfoResponse response = userService.getMyInfo(EMPLOYEE_NUMBER);

            assertThat(response.lastLoginAt()).isEqualTo(NOW);
            assertThat(response.passwordChangedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("실패: 사용자가 없으면 USER_NOT_FOUND")
        void 사용자를_찾을_수_없다() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() -> userService.getMyInfo(EMPLOYEE_NUMBER))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("getMyLoginHistories")
    class GetMyLoginHistories {

        @Test
        @DisplayName("성공: 본인 사번으로 최근 이력을 조회해 화면 표시용 응답으로 바꾼다")
        void 로그인_이력_조회() {
            User user = createUser(UserStatus.ACTIVE);
            String chromeMac = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
            given(loginHistoryRepository.findTop5ByEmployeeNumberOrderByLoggedInAtDesc(EMPLOYEE_NUMBER))
                    .willReturn(List.of(
                            LoginHistory.of(user, ClientType.WEB, chromeMac, NOW),
                            LoginHistory.of(user, ClientType.APP, "Dart/3.5 (dart:io)", NOW.minusDays(1))));

            List<LoginHistoryResponse> result = userService.getMyLoginHistories(EMPLOYEE_NUMBER);

            assertThat(result).hasSize(2);
            assertThat(result.get(0).tenancyName()).isEqualTo("본사");
            assertThat(result.get(0).clientType()).isEqualTo(ClientType.WEB);
            assertThat(result.get(0).device()).isEqualTo("Chrome / macOS");
            assertThat(result.get(0).loggedInAt()).isEqualTo(NOW);
            assertThat(result.get(1).device()).isEqualTo("모바일 앱");
        }

        @Test
        @DisplayName("성공: 이력이 없으면 빈 목록을 응답한다")
        void 이력_없음() {
            given(loginHistoryRepository.findTop5ByEmployeeNumberOrderByLoggedInAtDesc(EMPLOYEE_NUMBER))
                    .willReturn(List.of());

            assertThat(userService.getMyLoginHistories(EMPLOYEE_NUMBER)).isEmpty();
        }
    }
}
