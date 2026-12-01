package org.allright.serveruser.service;

import io.jsonwebtoken.Claims;
import org.allright.serveruser.dto.LoginRequest;
import org.allright.serveruser.dto.LoginResponse;
import org.allright.serveruser.dto.RefreshRequest;
import org.allright.serveruser.dto.TokenResponse;
import org.allright.serveruser.entity.Role;
import org.allright.serveruser.entity.TenancyType;
import org.allright.serveruser.entity.User;
import org.allright.serveruser.entity.UserStatus;
import org.allright.serveruser.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.jwt.JwtProvider;
import org.allright.serveruser.repository.RefreshTokenRepository;
import org.allright.serveruser.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final JwtProvider jwtProvider = new JwtProvider(
            SECRET, 1_800_000L, 604_800_000L);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository, refreshTokenRepository, passwordEncoder, jwtProvider);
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
                .status(status)
                .build();
    }

    // 로그인

    @Nested
    @DisplayName("로그인")
    class Login {

        @Test
        @DisplayName("사번과 비밀번호가 맞으면 토큰을 발급하고 refresh 토큰을 저장한다")
        void 로그인_성공() {
            User user = user("HQ001", UserStatus.ACTIVE);
            when(userRepository.findByEmployeeNumber("HQ001")).thenReturn(Optional.of(user));

            LoginResponse response = authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD));

            // 응답 값
            assertThat(response.tokenType()).isEqualTo("Bearer");
            assertThat(response.expiresIn()).isEqualTo(1_800L);
            assertThat(response.refreshExpiresIn()).isEqualTo(604_800L);
            assertThat(response.user().employeeNumber()).isEqualTo("HQ001");
            assertThat(response.user().role()).isEqualTo(Role.HQ_MANAGER);

            // access 토큰 내용
            Claims claims = jwtProvider.parseClaims(response.accessToken());
            assertThat(claims.getSubject()).isEqualTo("HQ001");
            assertThat(claims.get("role", String.class))
                    .isEqualTo("HQ_MANAGER");
            assertThat(claims.get("tenancyType", String.class))
                    .isEqualTo("HQ");
            assertThat(claims.get("tenancyCode", String.class))
                    .isEqualTo("HQ");

            // refresh 토큰이 Redis에 저장되었는지
            verify(refreshTokenRepository)
                    .save("HQ001", response.refreshToken(), 604_800L);

            // 마지막 로그인 시각 갱신
            assertThat(user.getLastLoginAt()).isNotNull();
        }

        @Test
        @DisplayName("ACTIVE 사용자는 비밀번호 변경이 필요하지 않다")
        void ACTIVE_사용자는_비밀번호_변경이_필요하지_않다() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            LoginResponse response = authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD));

            assertThat(response.passwordChangeRequired()).isFalse();
        }

        @Test
        @DisplayName("PENDING 사용자도 로그인할 수 있고, 비밀번호 변경이 필요하다고 응답한다")
        void PENDING_사용자는_로그인_할_수_있고_비밀번호_변경이_필요하다() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.PENDING)));

            LoginResponse response = authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD));

            assertThat(response.accessToken()).isNotBlank();
            assertThat(response.passwordChangeRequired()).isTrue();
            assertThat(response.user().status()).isEqualTo(UserStatus.PENDING);
        }

        @Test
        @DisplayName("없는 사번이면 INVALID_CREDENTIALS 예외가 발생하고 토큰을 저장하지 않는다")
        void 알_수_없는_EmployeeNumber() {
            when(userRepository.findByEmployeeNumber("NOBODY"))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("NOBODY", RAW_PASSWORD)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.INVALID_CREDENTIALS);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("비밀번호가 틀리면 INVALID_CREDENTIALS 예외가 발생하고 토큰을 저장하지 않는다")
        void 틀린_비밀번호() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("HQ001", "wrong-password")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.INVALID_CREDENTIALS);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("정지된 계정은 비밀번호가 맞아도 ACCOUNT_SUSPENDED 예외가 발생한다")
        void 정지된_계정() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.SUSPENDED)));

            assertThatThrownBy(() -> authService
                    .login(new LoginRequest("HQ001", RAW_PASSWORD)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ACCOUNT_SUSPENDED);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("정지된 계정이라도 비밀번호가 틀리면 INVALID_CREDENTIALS가 먼저 나온다 (정지 여부를 노출하지 않음)")
        void 정지된_계정이_비밀번호가_틀릴_경우() {
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.SUSPENDED)));

            assertThatThrownBy(() -> authService.login(
                    new LoginRequest("HQ001", "wrong-password")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.INVALID_CREDENTIALS);
        }
    }

    // 토큰 재발급

    @Nested
    @DisplayName("토큰 재발급")
    class Refresh {

        @Test
        @DisplayName("저장된 refresh 토큰과 같으면 새 토큰을 발급하고 새 refresh 토큰으로 교체한다")
        void 토큰_발급_성공() {
            String oldRefreshToken = jwtProvider.createRefreshToken("HQ001");
            when(refreshTokenRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(oldRefreshToken));
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.ACTIVE)));

            TokenResponse response = authService.refresh(new RefreshRequest(oldRefreshToken));

            assertThat(response.tokenType()).isEqualTo("Bearer");
            assertThat(response.accessToken()).isNotBlank();
            assertThat(response.refreshToken()).isNotEqualTo(oldRefreshToken);

            // 새 refresh 토큰으로 덮어썼는지
            verify(refreshTokenRepository)
                    .save("HQ001", response.refreshToken(), 604_800L);
        }

        @Test
        @DisplayName("Redis에 저장된 토큰이 없으면(로그아웃·만료) REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 저장되지_않은_토큰() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001");
            when(refreshTokenRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService
                    .refresh(new RefreshRequest(refreshToken)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.REFRESH_TOKEN_INVALID);

            verify(refreshTokenRepository, never()).save(anyString(), anyString(), anyLong());
        }

        @Test
        @DisplayName("이미 교체된 옛 토큰이 다시 오면 탈취로 보고 저장된 토큰을 삭제한다")
        void 오래된_토큰() {
            String oldRefreshToken = jwtProvider.createRefreshToken("HQ001");
            String currentRefreshToken = jwtProvider.createRefreshToken("HQ001");
            when(refreshTokenRepository
                    .findByEmployeeNumber("HQ001")).thenReturn(Optional.of(currentRefreshToken));

            assertThatThrownBy(() -> authService.refresh(new RefreshRequest(oldRefreshToken)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.REFRESH_TOKEN_INVALID);

            verify(refreshTokenRepository).deleteByEmployeeNumber("HQ001");
            verify(refreshTokenRepository, never()).save(anyString(), anyString(), anyLong());
        }

        @Test
        @DisplayName("access 토큰으로 재발급을 요청하면 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void access_토큰으로_재발급_요청() {
            String accessToken = jwtProvider
                    .createAccessToken(
                            "HQ001",
                            "HQ_MANAGER",
                            "HQ",
                            "HQ"
                    );

            assertThatThrownBy(() -> authService.refresh(new RefreshRequest(accessToken)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.REFRESH_TOKEN_INVALID);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("만료된 refresh 토큰은 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 만료된_refresh_토큰() {
            JwtProvider expiredProvider = new JwtProvider(
                    SECRET,
                    -1_000L,
                    -1_000L
            );
            String expired = expiredProvider.createRefreshToken("HQ001");

            assertThatThrownBy(() -> authService.refresh(new RefreshRequest(expired)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.REFRESH_TOKEN_INVALID);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("위조된 refresh 토큰은 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 위조된_refresh_토큰() {
            JwtProvider otherProvider = new JwtProvider(
                    OTHER_SECRET,
                    1_800_000L,
                    604_800_000L
            );
            String forged = otherProvider.createRefreshToken("HQ001");

            assertThatThrownBy(() -> authService.refresh(new RefreshRequest(forged)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.REFRESH_TOKEN_INVALID);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        @DisplayName("JWT 형식이 아닌 문자열은 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 잘못된_refresh_토큰() {
            assertThatThrownBy(() -> authService
                    .refresh(new RefreshRequest("not-a-jwt")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.REFRESH_TOKEN_INVALID);
        }

        @Test
        @DisplayName("토큰은 유효하지만 사용자가 없으면 REFRESH_TOKEN_INVALID 예외가 발생한다")
        void 사용자를_찾을_수_없다() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001");
            when(refreshTokenRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(refreshToken));
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.refresh(new RefreshRequest(refreshToken)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.REFRESH_TOKEN_INVALID);
        }

        @Test
        @DisplayName("정지된 계정은 ACCOUNT_SUSPENDED 예외가 발생하고 저장된 토큰을 삭제한다")
        void 정지된_유저() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001");
            when(refreshTokenRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(refreshToken));
            when(userRepository.findByEmployeeNumber("HQ001"))
                    .thenReturn(Optional.of(user("HQ001", UserStatus.SUSPENDED)));

            assertThatThrownBy(() -> authService.refresh(new RefreshRequest(refreshToken)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ACCOUNT_SUSPENDED);

            verify(refreshTokenRepository).deleteByEmployeeNumber("HQ001");
            verify(refreshTokenRepository, never()).save(anyString(), anyString(), anyLong());
        }
    }

    // 로그아웃

    @Nested
    @DisplayName("로그아웃")
    class Logout {

        @Test
        @DisplayName("유효한 refresh 토큰이면 저장된 토큰을 삭제한다")
        void 로그아웃_성공() {
            String refreshToken = jwtProvider.createRefreshToken("HQ001");

            authService.logout(new RefreshRequest(refreshToken));

            verify(refreshTokenRepository).deleteByEmployeeNumber("HQ001");
        }

        @Test
        @DisplayName("유효하지 않은 토큰이어도 예외 없이 끝나고, 아무것도 삭제하지 않는다")
        void 유효하지_않은_토큰() {
            assertThatCode(() -> authService.logout(new RefreshRequest("not-a-jwt")))
                    .doesNotThrowAnyException();

            verify(refreshTokenRepository, never()).deleteByEmployeeNumber(any());
        }

        @Test
        @DisplayName("access 토큰으로 로그아웃하면 예외 없이 끝나고, 아무것도 삭제하지 않는다")
        void access_token_으로_로그아웃() {
            String accessToken = jwtProvider
                    .createAccessToken(
                            "HQ001",
                            "HQ_MANAGER",
                            "HQ",
                            "HQ"
                    );

            assertThatCode(() -> authService.logout(new RefreshRequest(accessToken)))
                    .doesNotThrowAnyException();

            verify(refreshTokenRepository, never()).deleteByEmployeeNumber(any());
        }
    }
}
