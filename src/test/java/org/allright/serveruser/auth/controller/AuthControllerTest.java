package org.allright.serveruser.auth.controller;

import jakarta.servlet.http.Cookie;
import org.allright.serveruser.auth.dto.request.InitialPasswordRequest;
import org.allright.serveruser.auth.exception.AuthErrorCode;
import org.allright.serveruser.global.config.SecurityConfig;
import org.allright.serveruser.auth.dto.request.LoginRequest;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.user.domain.*;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.allright.serveruser.auth.jwt.RefreshTokenCookie;
import org.allright.serveruser.auth.service.AuthService;
import org.allright.serveruser.auth.service.dto.IssuedTokens;
import org.allright.serveruser.auth.service.dto.LoginResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * AuthController 테스트.
 * - @WebMvcTest: 컨트롤러·예외 처리기(GlobalExceptionHandler)만 띄운다. DB·Redis 불필요
 * - AuthService는 가짜(@MockitoBean)로 대체
 * - RefreshTokenCookie는 일반 @Component라 @WebMvcTest가 자동으로 올리지 않으므로 @Import 한다
 * - 확인하는 것: URL, 요청 검증(@Valid), HTTP 상태 코드, 응답 JSON 형식, Set-Cookie 헤더
 */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, RefreshTokenCookie.class})
class AuthControllerTest {

    private static final String WEB = "/api/v1/user/auth/web";
    private static final String APP = "/api/v1/user/auth/app";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    private static IssuedTokens tokens(ClientType clientType) {
        return new IssuedTokens("access-token", "refresh-token", clientType, 1800, 604800);
    }

    private static User user() {
        return User.builder()
                .employeeNumber("HQ001")
                .name("김영희")
                .encodedPassword("encoded-password")
                .tenancyType(TenancyType.HQ)
                .tenancyCode("HQ")
                .tenancyName("HQ")
                .role(Role.HQ_MANAGER)
                .position("부장")
                .workContext(WorkContext.DESK)
                .status(UserStatus.ACTIVE)
                .build();
    }

    private static User pendingUser() {
        return User.builder()
                .employeeNumber("BR001")
                .name("한미영")
                .encodedPassword("encoded-password")
                .tenancyType(TenancyType.BRANCH)
                .tenancyCode("WH-BR-001")
                .tenancyName("서울 강남지점")
                .role(Role.BRANCH_STAFF)
                .workContext(WorkContext.DESK)
                .status(UserStatus.PENDING)
                .build();
    }

    // ───────── Web ─────────

    @Nested
    @DisplayName("웹 인증")
    class Web {

        @Test
        @DisplayName("POST /web/login 성공 시 200, refresh 토큰은 HttpOnly 쿠키로만 응답한다")
        void 로그인_성공() throws Exception {
            when(authService.login(any(LoginRequest.class), eq(ClientType.WEB), any()))
                    .thenReturn(new LoginResult(tokens(ClientType.WEB), user()));

            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "HQ001", "password": "pass1234"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                            containsString("refreshToken=refresh-token"),
                            containsString("HttpOnly"),
                            containsString("Path=/api/v1/user/auth/web"),
                            containsString("Max-Age=604800"))))
                    .andExpect(jsonPath("$.accessToken").value("access-token"))
                    .andExpect(jsonPath("$.refreshToken").doesNotExist())
                    .andExpect(jsonPath("$.tokenType").value("Bearer"))
                    .andExpect(jsonPath("$.passwordChangeRequired").value(false))
                    .andExpect(jsonPath("$.user.employeeNumber").value("HQ001"))
                    .andExpect(jsonPath("$.user.role").value("HQ_MANAGER"));
        }

        @Test
        @DisplayName("POST /web/login PENDING 사용자는 200이지만 토큰이 없고, 남아 있던 쿠키를 지운다")
        void PENDING_로그인() throws Exception {
            when(authService.login(any(LoginRequest.class), eq(ClientType.WEB), any()))
                    .thenReturn(new LoginResult(null, pendingUser()));

            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "BR001", "password": "temp1234"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                            containsString("refreshToken=;"),
                            containsString("Max-Age=0"))))
                    .andExpect(jsonPath("$.accessToken").isEmpty())
                    .andExpect(jsonPath("$.passwordChangeRequired").value(true));
        }

        @Test
        @DisplayName("POST /web/login 사번이 비어 있으면 400 VALIDATION_ERROR를 응답하고 서비스를 호출하지 않는다")
        void 빈_사번으로_로그인() throws Exception {
            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "", "password": "pass1234"}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("employeeNumber"));

            verifyNoInteractions(authService);
        }

        @Test
        @DisplayName("POST /web/login 비밀번호가 없으면 400 VALIDATION_ERROR를 응답한다")
        void 비밀번호_없이_로그인() throws Exception {
            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "HQ001"}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("password"));

            verifyNoInteractions(authService);
        }

        @Test
        @DisplayName("POST /web/login JSON 형식이 깨져 있으면 400을 응답한다")
        void 틀린_형식으로_로그인() throws Exception {
            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{ this is not json"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }

        @Test
        @DisplayName("POST /web/login 사번·비밀번호가 틀리면 401 INVALID_CREDENTIALS를 응답한다")
        void 틀린_정보로_로그인() throws Exception {
            when(authService.login(any(), any(), any()))
                    .thenThrow(new BusinessException(AuthErrorCode.INVALID_CREDENTIALS));

            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "HQ001", "password": "wrong"}
                                    """))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                    .andExpect(jsonPath("$.message").value("사번 또는 비밀번호가 올바르지 않습니다."))
                    .andExpect(jsonPath("$.traceId").isNotEmpty());
        }

        @Test
        @DisplayName("POST /web/login 정지된 계정이면 403 ACCOUNT_SUSPENDED를 응답한다")
        void 정지된_계정으로_로그인() throws Exception {
            when(authService.login(any(), any(), any()))
                    .thenThrow(new BusinessException(AuthErrorCode.ACCOUNT_SUSPENDED));

            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "HQ001", "password": "pass1234"}
                                    """))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
        }

        @Test
        @DisplayName("POST /web/refresh 쿠키의 토큰으로 재발급하고, 새 refresh 토큰을 쿠키로 응답한다")
        void 재발급_성공() throws Exception {
            when(authService.refresh("old-refresh", ClientType.WEB))
                    .thenReturn(tokens(ClientType.WEB));

            mockMvc.perform(post(WEB + "/refresh")
                            .cookie(new Cookie(RefreshTokenCookie.NAME, "old-refresh")))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE,
                            containsString("refreshToken=refresh-token")))
                    .andExpect(jsonPath("$.accessToken").value("access-token"))
                    .andExpect(jsonPath("$.refreshToken").doesNotExist())
                    .andExpect(jsonPath("$.tokenType").value("Bearer"));

            verify(authService).refresh("old-refresh", ClientType.WEB);
        }

        @Test
        @DisplayName("POST /web/refresh 쿠키가 없으면 401 REFRESH_TOKEN_INVALID를 응답하고 서비스를 호출하지 않는다")
        void 쿠키_없이_재발급() throws Exception {
            mockMvc.perform(post(WEB + "/refresh"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));

            verifyNoInteractions(authService);
        }

        @Test
        @DisplayName("POST /web/refresh 같은 토큰의 동시 요청이면 409 CONCURRENT_MODIFICATION을 응답하고 쿠키를 건드리지 않는다")
        void 동시_재발급() throws Exception {
            when(authService.refresh("some-refresh", ClientType.WEB))
                    .thenThrow(new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

            mockMvc.perform(post(WEB + "/refresh")
                            .cookie(new Cookie(RefreshTokenCookie.NAME, "some-refresh")))
                    .andExpect(status().isConflict())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                    .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        }

        @Test
        @DisplayName("POST /web/refresh 유효하지 않은 토큰이면 401 REFRESH_TOKEN_INVALID를 응답한다")
        void 유효하지_않은_refresh_토큰() throws Exception {
            when(authService.refresh(any(), any()))
                    .thenThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID));

            mockMvc.perform(post(WEB + "/refresh")
                            .cookie(new Cookie(RefreshTokenCookie.NAME, "bad-token")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));
        }

        @Test
        @DisplayName("POST /web/logout 성공 시 204를 응답하고 쿠키를 만료시킨다")
        void 로그아웃_성공() throws Exception {
            mockMvc.perform(post(WEB + "/logout")
                            .cookie(new Cookie(RefreshTokenCookie.NAME, "some-refresh")))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                            containsString("refreshToken="),
                            containsString("Max-Age=0"),
                            containsString("Path=/api/v1/user/auth/web"))));

            verify(authService).logout("some-refresh", ClientType.WEB);
        }

        @Test
        @DisplayName("POST /web/logout 쿠키가 없어도 204를 응답하고 쿠키 만료 헤더를 보낸다")
        void 쿠키_없이_로그아웃() throws Exception {
            mockMvc.perform(post(WEB + "/logout"))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

            verifyNoInteractions(authService);
        }

        @Test
        @DisplayName("POST /web/login 요청의 User-Agent 헤더를 서비스로 전달한다")
        void 로그인_UA_전달() throws Exception {
            String userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/131.0.0.0 Safari/537.36";
            when(authService.login(any(), any(), any()))
                    .thenReturn(new LoginResult(tokens(ClientType.WEB), user()));

            mockMvc.perform(post(WEB + "/login")
                            .header(HttpHeaders.USER_AGENT, userAgent)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                            {"employeeNumber": "HQ001", "password": "pass1234"}
                            """))
                    .andExpect(status().isOk());

            verify(authService).login(any(LoginRequest.class), eq(ClientType.WEB), eq(userAgent));
        }

        @Test
        @DisplayName("POST /web/login User-Agent 헤더가 없어도 로그인할 수 있다")
        void 로그인_UA_없음() throws Exception {
            when(authService.login(any(), any(), any()))
                    .thenReturn(new LoginResult(tokens(ClientType.WEB), user()));

            mockMvc.perform(post(WEB + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                            {"employeeNumber": "HQ001", "password": "pass1234"}
                            """))
                    .andExpect(status().isOk());

            verify(authService).login(any(LoginRequest.class), eq(ClientType.WEB), isNull());
        }
    }

    // ───────── App ─────────

    @Nested
    @DisplayName("앱 인증")
    class App {

        @Test
        @DisplayName("POST /app/login 성공 시 200, refresh 토큰을 본문으로 응답하고 쿠키는 내리지 않는다")
        void 로그인_성공() throws Exception {
            when(authService.login(any(LoginRequest.class), eq(ClientType.APP), any()))
                    .thenReturn(new LoginResult(tokens(ClientType.APP), user()));

            mockMvc.perform(post(APP + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "HQ001", "password": "pass1234"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                    .andExpect(jsonPath("$.accessToken").value("access-token"))
                    .andExpect(jsonPath("$.refreshToken").value("refresh-token"))
                    .andExpect(jsonPath("$.refreshExpiresIn").value(604800))
                    .andExpect(jsonPath("$.tokenType").value("Bearer"))
                    .andExpect(jsonPath("$.user.employeeNumber").value("HQ001"));
        }

        @Test
        @DisplayName("POST /app/login PENDING 사용자는 200이지만 access·refresh 토큰이 없다")
        void PENDING_로그인() throws Exception {
            when(authService.login(any(LoginRequest.class), eq(ClientType.APP), any()))
                    .thenReturn(new LoginResult(null, pendingUser()));

            mockMvc.perform(post(APP + "/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "BR001", "password": "temp1234"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accessToken").isEmpty())
                    .andExpect(jsonPath("$.refreshToken").isEmpty())
                    .andExpect(jsonPath("$.passwordChangeRequired").value(true));
        }

        @Test
        @DisplayName("POST /app/refresh 성공 시 200과 새 토큰을 본문으로 응답한다")
        void 재발급_성공() throws Exception {
            when(authService.refresh("old-refresh", ClientType.APP))
                    .thenReturn(tokens(ClientType.APP));

            mockMvc.perform(post(APP + "/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"refreshToken": "old-refresh"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                    .andExpect(jsonPath("$.accessToken").value("access-token"))
                    .andExpect(jsonPath("$.refreshToken").value("refresh-token"))
                    .andExpect(jsonPath("$.tokenType").value("Bearer"));

            verify(authService).refresh("old-refresh", ClientType.APP);
        }

        @Test
        @DisplayName("POST /app/refresh 토큰이 비어 있으면 400 VALIDATION_ERROR를 응답한다")
        void refresh_토큰이_빈_경우() throws Exception {
            mockMvc.perform(post(APP + "/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"refreshToken": ""}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("refreshToken"));

            verifyNoInteractions(authService);
        }

        @Test
        @DisplayName("POST /app/refresh 유효하지 않은 토큰이면 401 REFRESH_TOKEN_INVALID를 응답한다")
        void 유효하지_않은_refresh_토큰() throws Exception {
            when(authService.refresh(any(), any()))
                    .thenThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID));

            mockMvc.perform(post(APP + "/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"refreshToken": "bad-token"}
                                    """))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));
        }

        @Test
        @DisplayName("POST /app/logout 성공 시 204를 응답하고 서비스에 토큰을 넘긴다")
        void 로그아웃_성공() throws Exception {
            mockMvc.perform(post(APP + "/logout")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"refreshToken": "some-refresh"}
                                    """))
                    .andExpect(status().isNoContent());

            verify(authService).logout("some-refresh", ClientType.APP);
        }

        @Test
        @DisplayName("POST /app/logout 토큰이 비어 있으면 400 VALIDATION_ERROR를 응답한다")
        void 빈_토큰으로_로그아웃() throws Exception {
            mockMvc.perform(post(APP + "/logout")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"refreshToken": "  "}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(authService);
        }
    }

    @Nested
    @DisplayName("초기 비밀번호 변경")
    class ChangeInitialPassword {

        private static final String URL = "/api/v1/user/auth/initial-password";

        @Test
        @DisplayName("POST /initial-password 인증 헤더 없이 호출할 수 있고, 성공 시 본문과 쿠키 없이 204를 응답한다")
        void 변경_성공() throws Exception {
            mockMvc.perform(post(URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "BR001", "currentPassword": "temp1234", "newPassword": "newPass5678"}
                                    """))
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""))
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

            verify(authService).changeInitialPassword(
                    new InitialPasswordRequest("BR001", "temp1234", "newPass5678"));
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({
                "employeeNumber,  '',    temp1234, newPass5678",
                "currentPassword, BR001, '',       newPass5678",
                "newPassword,     BR001, temp1234, short"
        })
        @DisplayName("POST /initial-password 입력값이 잘못되면 400 VALIDATION_ERROR를 응답하고 서비스를 호출하지 않는다")
        void 잘못된_입력값(String field, String employeeNumber, String currentPassword, String newPassword)
                throws Exception {
            mockMvc.perform(post(URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "%s", "currentPassword": "%s", "newPassword": "%s"}
                                    """.formatted(employeeNumber, currentPassword, newPassword)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value(field));

            verifyNoInteractions(authService);
        }

        @Test
        @DisplayName("POST /initial-password PENDING이 아닌 계정이면 409 PASSWORD_CHANGE_NOT_REQUIRED를 응답한다")
        void PENDING이_아닌_계정() throws Exception {
            doThrow(new BusinessException(AuthErrorCode.PASSWORD_CHANGE_NOT_REQUIRED))
                    .when(authService).changeInitialPassword(any());

            mockMvc.perform(post(URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"employeeNumber": "BR001", "currentPassword": "temp1234", "newPassword": "newPass5678"}
                                    """))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_NOT_REQUIRED"));
        }
    }
}