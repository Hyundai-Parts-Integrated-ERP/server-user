package org.allright.serveruser.controller;

import org.allright.serveruser.config.SecurityConfig;
import org.allright.serveruser.dto.LoginResponse;
import org.allright.serveruser.dto.RefreshRequest;
import org.allright.serveruser.dto.TokenResponse;
import org.allright.serveruser.dto.UserResponse;
import org.allright.serveruser.entity.Role;
import org.allright.serveruser.entity.TenancyType;
import org.allright.serveruser.entity.UserStatus;
import org.allright.serveruser.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AuthController 테스트.
 * - @WebMvcTest: 컨트롤러·예외 처리기(GlobalExceptionHandler)만 띄운다. DB·Redis 불필요
 * - AuthService는 가짜(@MockitoBean)로 대체
 * - 확인하는 것: URL, 요청 검증(@Valid), HTTP 상태 코드, 응답 JSON 형식
 */
@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    // 로그인

    @Test
    @DisplayName("POST /login 성공 시 200과 토큰·사용자 정보를 응답한다")
    void 로그인_성공() throws Exception {
        LoginResponse response = LoginResponse.builder()
                .accessToken("access-token")
                .refreshToken("refresh-token")
                .tokenType("Bearer")
                .expiresIn(1800)
                .refreshExpiresIn(604800)
                .passwordChangeRequired(false)
                .user(UserResponse.builder()
                        .employeeNumber("HQ001")
                        .name("김영희")
                        .role(Role.HQ_MANAGER)
                        .tenancyType(TenancyType.HQ)
                        .tenancyCode("HQ")
                        .tenancyName("HQ")
                        .status(UserStatus.ACTIVE)
                        .build())
                .build();
        when(authService.login(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNumber": "HQ001", "password": "pass1234"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.passwordChangeRequired").value(false))
                .andExpect(jsonPath("$.user.employeeNumber").value("HQ001"))
                .andExpect(jsonPath("$.user.role").value("HQ_MANAGER"));
    }

    @Test
    @DisplayName("POST /login 사번이 비어 있으면 400 VALIDATION_ERROR를 응답하고 서비스를 호출하지 않는다")
    void 빈_사번으로_로그인() throws Exception {
        mockMvc.perform(post("/api/v1/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNumber": "", "password": "pass1234"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field")
                        .value("employeeNumber"));

        verifyNoInteractions(authService);
    }

    @Test
    @DisplayName("POST /login 비밀번호가 없으면 400 VALIDATION_ERROR를 응답한다")
    void 비밀번호_없이_로그인() throws Exception {
        mockMvc.perform(post("/api/v1/user/auth/login")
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
    @DisplayName("POST /login JSON 형식이 깨져 있으면 400을 응답한다")
    void 틀린_형식으로_로그인() throws Exception {
        mockMvc.perform(post("/api/v1/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("POST /login 사번·비밀번호가 틀리면 401 INVALID_CREDENTIALS를 응답한다")
    void 틀린_정보로_로그인() throws Exception {
        when(authService.login(any()))
                .thenThrow(new BusinessException(UserErrorCode.INVALID_CREDENTIALS));

        mockMvc.perform(post("/api/v1/user/auth/login")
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
    @DisplayName("POST /login 정지된 계정이면 403 ACCOUNT_SUSPENDED를 응답한다")
    void 정지된_계정으로_로그인() throws Exception {
        when(authService.login(any()))
                .thenThrow(new BusinessException(UserErrorCode.ACCOUNT_SUSPENDED));

        mockMvc.perform(post("/api/v1/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNumber": "HQ001", "password": "pass1234"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
    }

    // 토큰 재발급

    @Test
    @DisplayName("POST /refresh 성공 시 200과 새 토큰을 응답한다")
    void 새_refresh_토큰_반환() throws Exception {
        when(authService.refresh(any()))
                .thenReturn(TokenResponse
                        .of("new-access",
                                "new-refresh",
                                1800,
                                604800
                        )
                );

        mockMvc.perform(post("/api/v1/user/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "old-refresh"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-access"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    @DisplayName("POST /refresh 토큰이 비어 있으면 400 VALIDATION_ERROR를 응답한다")
    void refresh_토큰이_빈_경우() throws Exception {
        mockMvc.perform(post("/api/v1/user/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field")
                        .value("refreshToken"));

        verifyNoInteractions(authService);
    }

    @Test
    @DisplayName("POST /refresh 유효하지 않은 토큰이면 401 REFRESH_TOKEN_INVALID를 응답한다")
    void 유효하지_않은_refresh_토큰() throws Exception {
        when(authService.refresh(any()))
                .thenThrow(new BusinessException(UserErrorCode.REFRESH_TOKEN_INVALID));

        mockMvc.perform(post("/api/v1/user/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "bad-token"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code")
                        .value("REFRESH_TOKEN_INVALID"));
    }

    // 로그아웃

    @Test
    @DisplayName("POST /logout 성공 시 204를 응답하고 서비스에 토큰을 넘긴다")
    void 로그아웃_성공() throws Exception {
        mockMvc.perform(post("/api/v1/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "some-refresh"}
                                """))
                .andExpect(status().isNoContent());

        verify(authService).logout(new RefreshRequest("some-refresh"));
    }

    @Test
    @DisplayName("POST /logout 토큰이 비어 있으면 400 VALIDATION_ERROR를 응답한다")
    void 빈_토큰으로_로그아웃() throws Exception {
        mockMvc.perform(post("/api/v1/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "  "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(authService);
    }
}
