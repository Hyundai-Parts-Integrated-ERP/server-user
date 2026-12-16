package org.allright.serveruser.auth.service;

import io.jsonwebtoken.Claims;
import org.allright.serveruser.auth.dto.InitialPasswordRequest;
import org.allright.serveruser.auth.dto.LoginRequest;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.auth.exception.AuthErrorCode;
import org.allright.serveruser.global.exception.ErrorCode;
import org.allright.serveruser.user.domain.*;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.auth.jwt.JwtProvider;
import org.allright.serveruser.auth.repository.RefreshTokenRepository;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.user.repository.LoginHistoryRepository;
import org.allright.serveruser.user.repository.UserRepository;
import org.allright.serveruser.auth.service.dto.IssuedTokens;
import org.allright.serveruser.auth.service.dto.LoginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * AuthService 단위 테스트.
 * - DB(UserRepository), Redis(RefreshTokenRepository)는 Mockito 가짜 객체로 대체
 * - JwtProvider, PasswordEncoder는 진짜 객체를 사용 (실제 토큰·해시로 검증)
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String SECRET =
            "c2VydmVyLXVzZXItdGVzdC1zZWNyZXQta2V5LW11c3QtYmUtMzItYnl0ZXMtb3ItbW9yZQ==";
    private static final String OTHER_SECRET =
            "YW5vdGhlci1zZWNyZXQta2V5LWZvci1mb3JnZWQtdG9rZW4tdGVzdC0wMTIzNDU2Nzg5";
    private static final String RAW_PASSWORD = "pass1234";

    private static final String USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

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

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final JwtProvider jwtProvider = new JwtProvider(
            SECRET, 1_800_000L, 604_800_000L);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository, refreshTokenRepository, loginHistoryRepository,
                passwordEncoder, jwtProvider, CLOCK);
    }

    /** 테스트용 사용자 생성 */
    private User user(String employeeNumber, UserStatus status) {
        return User.builder()
                .employeeNumber(employeeNumber)
                .name("김영희")
                .encodedPassword(passwordEncoder.encode(RAW_PASSWORD))
                .tenancyType(TenancyType.HQ)
                .tenancyCode("HQ")
                .tenancyName("HQ")
                .role(Role.HQ_MANAGER)
                .position("부장")
                .workContext(WorkContext.DESK)
                .status(status)
                .createdAt(NOW)
                .build();
    }

    // 로그인

    @Nested
    @DisplayName("로그인")
    class Login {

        @Test
        @DisplayName("사번과 비밀번호가 맞으면 토큰을 발급하고 refresh 토큰을 WEB 키로 저장한다")
        void 웹_로그인_성공() {
            User user = user("HQ001", UserStatus.ACTIVE);
            when(userRepository.findByEmployeeNumber("HQ001")).thenReturn(Optional.of(user));

            LoginResult result = authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD), ClientType.WEB, USER_AGENT);
            IssuedTokens tokens = result.tokens();

            // 발급 정보
            assertThat(tokens.clientType()).isEqualTo(ClientType.WEB);
            assertThat(tokens.expiresIn()).isEqualTo(1_800L);
            assertThat(tokens.refreshExpiresIn()).isEqualTo(604_800L);
            assertThat(result.user().getEmployeeNumber()).isEqualTo("HQ001");

            // access 토큰 내용
            Claims claims = jwtProvider.parseClaims(tokens.accessToken());
            assertThat(claims.getSubject()).isEqualTo("HQ001");
            assertThat(claims.get("role", String.class)).isEqualTo("HQ_MANAGER");
            assertThat(claims.get("tenancyType", String.class)).isEqualTo("HQ");
            assertThat(claims.get("tenancyCode", String.class)).isEqualTo("HQ");
            assertThat(claims.get("workContext", String.class)).isEqualTo("DESK");

            // refresh 토큰에 클라이언트 구분이 담겼는지
            Claims refreshClaims = jwtProvider.parseClaims(tokens.refreshToken());
            assertThat(jwtProvider.getClientType(refreshClaims)).isEqualTo(ClientType.WEB);

            // refresh 토큰이 WEB 키로 Redis에 저장되었는지
            verify(refreshTokenRepository)
                    .save("HQ001", ClientType.WEB, tokens.refreshToken(), 604_800L);

            // 마지막 로그인 시각 갱신
            assertThat(user.getLastLoginAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("앱으로 로그인하면 refresh 토큰을 MOBILE 키로 저장한다")
        void 앱_로그인_성공() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            IssuedTokens tokens = authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD), ClientType.APP, USER_AGENT)
                    .tokens();

            assertThat(tokens.clientType()).isEqualTo(ClientType.APP);
            verify(refreshTokenRepository)
                    .save("HQ001", ClientType.APP, tokens.refreshToken(), 604_800L);
        }

        @Test
        @DisplayName("ACTIVE 사용자는 비밀번호 변경이 필요하지 않다")
        void ACTIVE_사용자는_비밀번호_변경이_필요하지_않다() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            LoginResult result = authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD), ClientType.WEB, USER_AGENT);

            assertThat(result.user().isPasswordChangeRequired()).isFalse();
        }

        @Test
        @DisplayName("PENDING 사용자는 PASSWORD_CHANGE_REQUIRED 예외가 발생하고 토큰과 로그인 이력을 저장하지 않는다")
        void PENDING_사용자_로그인_거부() {
            User user = user("HQ001", UserStatus.PENDING);
            when(userRepository.findByEmployeeNumber("HQ001")).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD), ClientType.WEB, USER_AGENT))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.PASSWORD_CHANGE_REQUIRED);

            assertThat(user.getLastLoginAt()).isNull();
            verifyNoInteractions(refreshTokenRepository);
            verifyNoInteractions(loginHistoryRepository);
        }

        @Test
        @DisplayName("없는 사번이면 INVALID_CREDENTIALS 예외가 발생하고 토큰을 저장하지 않는다")
        void 알_수_없는_EmployeeNumber() {
            when(userRepository.findByEmployeeNumber("NOBODY"))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("NOBODY", RAW_PASSWORD), ClientType.WEB, USER_AGENT))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

            verifyNoInteractions(refreshTokenRepository);
            verifyNoInteractions(loginHistoryRepository);
        }

        @Test
        @DisplayName("비밀번호가 틀리면 INVALID_CREDENTIALS 예외가 발생하고 토큰을 저장하지 않는다")
        void 틀린_비밀번호() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("HQ001", "wrong-password"), ClientType.WEB, USER_AGENT))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

            verifyNoInteractions(refreshTokenRepository);
            verifyNoInteractions(loginHistoryRepository);
        }

        @Test
        @DisplayName("정지된 계정은 비밀번호가 맞아도 ACCOUNT_SUSPENDED 예외가 발생한다")
        void 정지된_계정() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.SUSPENDED)));

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD), ClientType.WEB, USER_AGENT))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.ACCOUNT_SUSPENDED);

            verifyNoInteractions(refreshTokenRepository);
            verifyNoInteractions(loginHistoryRepository);
        }

        @Test
        @DisplayName("정지된 계정이라도 비밀번호가 틀리면 INVALID_CREDENTIALS가 먼저 나온다 (정지 여부를 노출하지 않음)")
        void 정지된_계정이_비밀번호가_틀릴_경우() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.SUSPENDED)));

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("HQ001", "wrong-password"), ClientType.WEB, USER_AGENT))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

            verifyNoInteractions(loginHistoryRepository);
        }

        @Test
        @DisplayName("로그인에 성공하면 로그인 시점의 소속·클라이언트·User-Agent로 이력을 저장한다")
        void 로그인_성공_시_이력_저장() {
            User user = user("HQ001", UserStatus.ACTIVE);
            when(userRepository.findByEmployeeNumber("HQ001")).thenReturn(Optional.of(user));

            authService.login(new LoginRequest("HQ001", RAW_PASSWORD), ClientType.WEB, USER_AGENT);

            ArgumentCaptor<LoginHistory> captor = ArgumentCaptor.forClass(LoginHistory.class);
            verify(loginHistoryRepository).save(captor.capture());
            LoginHistory history = captor.getValue();

            assertThat(history.getEmployeeNumber()).isEqualTo("HQ001");
            assertThat(history.getTenancyCode()).isEqualTo("HQ");
            assertThat(history.getTenancyName()).isEqualTo("HQ");
            assertThat(history.getClientType()).isEqualTo(ClientType.WEB);
            assertThat(history.getUserAgent()).isEqualTo(USER_AGENT);
            assertThat(history.getLoggedInAt()).isEqualTo(NOW);
            assertThat(user.getLastLoginAt()).isEqualTo(NOW);   // 이력과 마지막 로그인 시각이 같다
        }

        @Test
        @DisplayName("앱 로그인은 클라이언트 종류를 APP으로 저장한다")
        void 앱_로그인_이력_저장() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            authService.login(new LoginRequest("HQ001", RAW_PASSWORD), ClientType.APP, "Dart/3.5 (dart:io)");

            ArgumentCaptor<LoginHistory> captor = ArgumentCaptor.forClass(LoginHistory.class);
            verify(loginHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getClientType()).isEqualTo(ClientType.APP);
        }
    }

    // 토큰 재발급

    @Nested
    @DisplayName("토큰 재발급")
    class Refresh {

        @Test
        @DisplayName("저장된 refresh 토큰과 같으면 새 토큰을 발급하고 같은 기기 키로 교체한다")
        void 토큰_발급_성공() {
            String oldRefreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);
            when(refreshTokenRepository.find("HQ001", ClientType.WEB))
                    .thenReturn(Optional.of(oldRefreshToken));
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            IssuedTokens tokens = authService.refresh(oldRefreshToken, ClientType.WEB);

            assertThat(tokens.accessToken()).isNotBlank();
            assertThat(tokens.refreshToken()).isNotEqualTo(oldRefreshToken);
            assertThat(tokens.clientType()).isEqualTo(ClientType.WEB);

            // 새 refresh 토큰으로 같은 기기 키를 덮어썼는지
            verify(refreshTokenRepository)
                    .save("HQ001", ClientType.WEB, tokens.refreshToken(), 604_800L);
        }

        @Test
        @DisplayName("토큰의 클라이언트와 호출 엔드포인트가 다르면 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 클라이언트_불일치() {
            // 웹에서 발급된 토큰을 앱 API로 재발급 요청
            String webRefreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);

            assertThatThrownBy(() -> authService.refresh(webRefreshToken, ClientType.APP))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("Redis에 저장된 토큰이 없으면(로그아웃·만료) REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 저장되지_않은_토큰() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);
            when(refreshTokenRepository.find("HQ001", ClientType.WEB))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.refresh(refreshToken, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);

            verify(refreshTokenRepository, never()).save(anyString(), any(), anyString(), anyLong());
        }

        @Test
        @DisplayName("이미 교체된 옛 토큰이 다시 오면 탈취로 보고 모든 기기의 토큰을 삭제한다")
        void 오래된_토큰() {
            String oldRefreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);
            String currentRefreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);
            when(refreshTokenRepository.find("HQ001", ClientType.WEB))
                    .thenReturn(Optional.of(currentRefreshToken));

            assertThatThrownBy(() -> authService.refresh(oldRefreshToken, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);

            verify(refreshTokenRepository).deleteAll("HQ001");
            verify(refreshTokenRepository, never()).save(anyString(), any(), anyString(), anyLong());
        }

        @Test
        @DisplayName("access 토큰으로 재발급을 요청하면 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void access_토큰으로_재발급_요청() {
            String accessToken = jwtProvider.createAccessToken("HQ001", "HQ_MANAGER", "HQ", "HQ", "DESK");

            assertThatThrownBy(() -> authService.refresh(accessToken, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("만료된 refresh 토큰은 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 만료된_refresh_토큰() {
            JwtProvider expiredProvider = new JwtProvider(SECRET, -1_000L, -1_000L);
            String expired = expiredProvider.createRefreshToken("HQ001", ClientType.WEB);

            assertThatThrownBy(() -> authService.refresh(expired, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("위조된 refresh 토큰은 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 위조된_refresh_토큰() {
            JwtProvider otherProvider = new JwtProvider(OTHER_SECRET, 1_800_000L, 604_800_000L);
            String forged = otherProvider.createRefreshToken("HQ001", ClientType.WEB);

            assertThatThrownBy(() -> authService.refresh(forged, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("JWT 형식이 아닌 문자열은 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 잘못된_refresh_토큰() {
            assertThatThrownBy(() -> authService.refresh("not-a-jwt", ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        @Test
        @DisplayName("토큰은 유효하지만 사용자가 없으면 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 사용자를_찾을_수_없다() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);
            when(refreshTokenRepository.find("HQ001", ClientType.WEB))
                    .thenReturn(Optional.of(refreshToken));
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.refresh(refreshToken, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        @Test
        @DisplayName("정지된 계정은 ACCOUNT_SUSPENDED 예외가 발생하고 모든 기기의 토큰을 삭제한다")
        void 정지된_유저() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);
            when(refreshTokenRepository.find("HQ001", ClientType.WEB))
                    .thenReturn(Optional.of(refreshToken));
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.SUSPENDED)));

            assertThatThrownBy(() -> authService.refresh(refreshToken, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.ACCOUNT_SUSPENDED);

            verify(refreshTokenRepository).deleteAll("HQ001");
            verify(refreshTokenRepository, never()).save(anyString(), any(), anyString(), anyLong());
        }

        @Test
        @DisplayName("PENDING 사용자는 PASSWORD_CHANGE_REQUIRED 예외가 발생하고 모든 기기의 토큰을 삭제한다")
        void PENDING_사용자_재발급_거부() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);
            when(refreshTokenRepository.find("HQ001", ClientType.WEB))
                    .thenReturn(Optional.of(refreshToken));
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.PENDING)));

            assertThatThrownBy(() -> authService.refresh(refreshToken, ClientType.WEB))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.PASSWORD_CHANGE_REQUIRED);

            verify(refreshTokenRepository).deleteAll("HQ001");
            verify(refreshTokenRepository, never()).save(anyString(), any(), anyString(), anyLong());
        }
    }

    // 로그아웃

    @Nested
    @DisplayName("로그아웃")
    class Logout {

        @Test
        @DisplayName("유효한 refresh 토큰이면 해당 기기의 토큰만 삭제한다")
        void 로그아웃_성공() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001", ClientType.WEB);

            authService.logout(refreshToken, ClientType.WEB);

            verify(refreshTokenRepository).delete("HQ001", ClientType.WEB);
            verify(refreshTokenRepository, never()).deleteAll(anyString());
        }

        @Test
        @DisplayName("유효하지 않은 토큰이어도 예외 없이 끝나고, 아무것도 삭제하지 않는다")
        void 유효하지_않은_토큰() {
            assertThatCode(() -> authService.logout("not-a-jwt", ClientType.WEB))
                    .doesNotThrowAnyException();

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("access 토큰으로 로그아웃하면 예외 없이 끝나고, 아무것도 삭제하지 않는다")
        void access_token_으로_로그아웃() {
            String accessToken = jwtProvider.createAccessToken("HQ001", "HQ_MANAGER", "HQ", "HQ", "DESK");

            assertThatCode(() -> authService.logout(accessToken, ClientType.WEB))
                    .doesNotThrowAnyException();

            verifyNoInteractions(refreshTokenRepository);
        }
    }

    @Nested
    @DisplayName("초기 비밀번호 변경")
    class ChangeInitialPassword {

        private static final String NEW_PASSWORD = "newPass5678";

        @Test
        @DisplayName("성공: 새 비밀번호를 암호화해 저장하고 ACTIVE로 바꾸며, refresh 토큰을 모두 폐기한다")
        void 변경_성공() {
            User user = user("BR001", UserStatus.PENDING);
            when(userRepository.findByEmployeeNumber("BR001")).thenReturn(Optional.of(user));

            authService.changeInitialPassword(
                    new InitialPasswordRequest("BR001", RAW_PASSWORD, NEW_PASSWORD));

            // 평문이 아니라 해시로 저장되었는지
            assertThat(user.getPassword()).isNotEqualTo(NEW_PASSWORD);
            assertThat(passwordEncoder.matches(NEW_PASSWORD, user.getPassword())).isTrue();

            assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(user.getPasswordChangedAt()).isEqualTo(NOW);

            // 기존 토큰만 폐기하고 새 토큰은 발급하지 않는다
            verify(refreshTokenRepository).deleteAll("BR001");
            verifyNoMoreInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("실패: 없는 사번이면 INVALID_CREDENTIALS 예외가 발생한다 (계정 존재 여부를 노출하지 않음)")
        void 없는_사번() {
            when(userRepository.findByEmployeeNumber("NOBODY")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.changeInitialPassword(
                    new InitialPasswordRequest("NOBODY", RAW_PASSWORD, NEW_PASSWORD)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("실패: 임시 비밀번호가 틀리면 INVALID_CREDENTIALS 예외가 발생한다")
        void 틀린_임시_비밀번호() {
            assertRejected(UserStatus.PENDING, "wrong-password", NEW_PASSWORD,
                    AuthErrorCode.INVALID_CREDENTIALS);
        }

        @Test
        @DisplayName("실패: 정지된 계정은 ACCOUNT_SUSPENDED 예외가 발생한다")
        void 정지된_계정() {
            assertRejected(UserStatus.SUSPENDED, RAW_PASSWORD, NEW_PASSWORD,
                    AuthErrorCode.ACCOUNT_SUSPENDED);
        }

        @Test
        @DisplayName("실패: 정지된 계정이라도 비밀번호가 틀리면 INVALID_CREDENTIALS가 먼저 나온다 (정지 여부를 노출하지 않음)")
        void 정지된_계정이_비밀번호가_틀릴_경우() {
            assertRejected(UserStatus.SUSPENDED, "wrong-password", NEW_PASSWORD,
                    AuthErrorCode.INVALID_CREDENTIALS);
        }

        @Test
        @DisplayName("실패: 이미 ACTIVE인 계정은 PASSWORD_CHANGE_NOT_REQUIRED 예외가 발생한다")
        void ACTIVE_계정() {
            assertRejected(UserStatus.ACTIVE, RAW_PASSWORD, NEW_PASSWORD,
                    AuthErrorCode.PASSWORD_CHANGE_NOT_REQUIRED);
        }

        @Test
        @DisplayName("실패: 새 비밀번호가 임시 비밀번호와 같으면 SAME_AS_CURRENT_PASSWORD 예외가 발생한다")
        void 같은_비밀번호() {
            assertRejected(UserStatus.PENDING, RAW_PASSWORD, RAW_PASSWORD,
                    UserErrorCode.SAME_AS_CURRENT_PASSWORD);
        }

        /** 요청이 거부되고 비밀번호·상태·토큰이 그대로인지 확인 */
        private void assertRejected(UserStatus status, String currentPassword, String newPassword,
                                    ErrorCode expected) {
            User user = user("BR001", status);
            String originalPassword = user.getPassword();
            when(userRepository.findByEmployeeNumber("BR001")).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> authService.changeInitialPassword(
                    new InitialPasswordRequest("BR001", currentPassword, newPassword)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(expected);

            assertThat(user.getPassword()).isEqualTo(originalPassword);
            assertThat(user.getStatus()).isEqualTo(status);
            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("성공: 로그인이 거부된 PENDING 사용자가 비밀번호를 바꾸면 새 비밀번호로 로그인할 수 있다")
        void 변경_후_로그인() {
            when(userRepository.findByEmployeeNumber("BR001"))
                    .thenReturn(Optional.of(user("BR001", UserStatus.PENDING)));

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("BR001", RAW_PASSWORD), ClientType.WEB, USER_AGENT))
                    .extracting("errorCode")
                    .isEqualTo(AuthErrorCode.PASSWORD_CHANGE_REQUIRED);

            authService.changeInitialPassword(
                    new InitialPasswordRequest("BR001", RAW_PASSWORD, NEW_PASSWORD));

            LoginResult result = authService
                    .login(new LoginRequest("BR001", NEW_PASSWORD), ClientType.WEB, USER_AGENT);
            assertThat(result.tokens().accessToken()).isNotBlank();
        }
    }
}