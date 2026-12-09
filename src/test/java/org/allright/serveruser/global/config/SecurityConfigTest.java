package org.allright.serveruser.global.config;

import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.auth.AuthenticatedUser;
import org.allright.serveruser.user.domain.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.allright.serveruser.support.GatewayHeaders.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = SecurityConfigTest.PingController.class)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    private static final String INTERNAL_TOKEN = "test-internal-token";   // src/test/resources/config/application.yaml

    @Autowired
    private MockMvc mockMvc;

    // 규칙이 걸린 경로마다 하나씩 두는 테스트 전용 엔드포인트
    @RestController
    static class PingController {

        @GetMapping("/api/v1/user/auth/ping")
        String auth() { return "ok"; }

        @GetMapping("/api/v1/user/admin/ping")
        String admin() { return "ok"; }

        @GetMapping("/api/v1/user/users/ping")
        String users(@AuthenticationPrincipal AuthenticatedUser user) {
            return user.employeeNumber();   // 헤더가 인증 정보로 바뀌었는지 확인용
        }

        @GetMapping("/internal/ping")
        String internal() { return "ok"; }

        @GetMapping("/v3/api-docs/ping")
        String docs() { return "ok"; }

        @GetMapping("/api/v1/user/unknown/ping")
        String unknown() { return "ok"; }
    }

    @Nested
    @DisplayName("공개 경로")
    class PublicPaths {

        @Test
        @DisplayName("인증 API(/auth/**)는 헤더 없이 호출할 수 있다")
        void 인증_API_공개() throws Exception {
            mockMvc.perform(get("/api/v1/user/auth/ping"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Swagger 문서는 헤더 없이 호출할 수 있다")
        void 문서_공개() throws Exception {
            mockMvc.perform(get("/v3/api-docs/ping"))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("관리자 경로 /api/v1/user/admin/**")
    class AdminPaths {

        @Test
        @DisplayName("ADMIN이면 통과한다")
        void ADMIN_통과() throws Exception {
            mockMvc.perform(get("/api/v1/user/admin/ping").with(admin()))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("ADMIN이 아니면 403 FORBIDDEN")
        void ADMIN_아님() throws Exception {
            mockMvc.perform(get("/api/v1/user/admin/ping").with(hqUser("HQ001", Role.HQ_MANAGER)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                    .andExpect(jsonPath("$.message").exists())
                    .andExpect(jsonPath("$.traceId").exists());
        }

        @Test
        @DisplayName("인증 헤더가 없으면 401 UNAUTHENTICATED")
        void 헤더_없음() throws Exception {
            mockMvc.perform(get("/api/v1/user/admin/ping"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                    .andExpect(jsonPath("$.message").exists())
                    .andExpect(jsonPath("$.traceId").exists());
        }
    }

    @Nested
    @DisplayName("사용자 경로 /api/v1/user/users/**")
    class UserPaths {

        @Test
        @DisplayName("인증된 사용자면 역할과 상관없이 통과하고, 헤더의 사번이 인증 정보로 전달된다")
        void 인증_사용자_통과() throws Exception {
            mockMvc.perform(get("/api/v1/user/users/ping").with(branchUser("BR001", Role.BRANCH_STAFF)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("BR001"));
        }

        @Test
        @DisplayName("인증 헤더가 없으면 401")
        void 헤더_없음() throws Exception {
            mockMvc.perform(get("/api/v1/user/users/ping"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("사번 없이 역할만 있으면 인증되지 않아 401")
        void 사번_누락() throws Exception {
            mockMvc.perform(get("/api/v1/user/users/ping")
                            .header(AuthHeaders.ROLE, "HQ_STAFF"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("알 수 없는 역할 값이면 인증되지 않아 401")
        void 알_수_없는_역할() throws Exception {
            mockMvc.perform(get("/api/v1/user/users/ping")
                            .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                            .header(AuthHeaders.ROLE, "HACKER"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("알 수 없는 소속 유형 값이면 인증되지 않아 401")
        void 알_수_없는_소속_유형() throws Exception {
            mockMvc.perform(get("/api/v1/user/users/ping")
                            .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                            .header(AuthHeaders.ROLE, "HQ_STAFF")
                            .header(AuthHeaders.TENANCY_TYPE, "WRONG"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("내부 경로 /internal/**")
    class InternalPaths {

        @Test
        @DisplayName("올바른 내부 토큰이면 통과한다")
        void 내부_토큰_통과() throws Exception {
            mockMvc.perform(get("/internal/ping").header(AuthHeaders.INTERNAL_TOKEN, INTERNAL_TOKEN))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("내부 토큰이 없으면 401")
        void 내부_토큰_없음() throws Exception {
            mockMvc.perform(get("/internal/ping"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }

        @Test
        @DisplayName("내부 토큰이 틀리면 401")
        void 내부_토큰_불일치() throws Exception {
            mockMvc.perform(get("/internal/ping").header(AuthHeaders.INTERNAL_TOKEN, "wrong-token"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("ADMIN 사용자 헤더로는 내부 API를 호출할 수 없다 (403)")
        void 사용자_헤더로_내부_호출() throws Exception {
            mockMvc.perform(get("/internal/ping").with(admin()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("내부 토큰으로는 관리자 API를 호출할 수 없다 (401)")
        void 내부_토큰으로_관리자_호출() throws Exception {
            mockMvc.perform(get("/api/v1/user/admin/ping").header(AuthHeaders.INTERNAL_TOKEN, INTERNAL_TOKEN))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("규칙에 없는 경로")
    class UnknownPaths {

        @Test
        @DisplayName("인증 없이 호출하면 401")
        void 인증_없음() throws Exception {
            mockMvc.perform(get("/api/v1/user/unknown/ping"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("ADMIN이어도 규칙에 없는 경로는 403으로 막힌다")
        void ADMIN도_거부() throws Exception {
            mockMvc.perform(get("/api/v1/user/unknown/ping").with(admin()))
                    .andExpect(status().isForbidden());
        }
    }
}