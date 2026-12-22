package org.allright.serveruser.user.controller;

import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.config.SecurityConfig;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.UserStatus;
import org.allright.serveruser.user.dto.response.InternalUserNameResponse;
import org.allright.serveruser.user.dto.response.InternalUserResponse;
import org.allright.serveruser.user.dto.request.InternalUserSearchRequest;
import org.allright.serveruser.user.service.InternalUserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.stream.IntStream;

import static org.allright.serveruser.support.GatewayHeaders.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InternalUserController.class)
@Import(SecurityConfig.class)
class InternalUserControllerTest {

    private static final String URL = "/internal/users";
    private static final String TOKEN = "test-internal-token";   // src/test/resources/config/application.yaml

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InternalUserService internalUserService;

    // 올바른 내부 토큰이 붙은 요청
    private MockHttpServletRequestBuilder request() {
        return get(URL).header(AuthHeaders.INTERNAL_TOKEN, TOKEN);
    }

    @Nested
    @DisplayName("내부 토큰 검증")
    class InternalToken {

        @Test
        @DisplayName("실패: X-Internal-Token 헤더가 없으면 401 UNAUTHENTICATED")
        void 토큰_누락() throws Exception {
            mockMvc.perform(get(URL).param("role", "HQ_MANAGER"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

            verifyNoInteractions(internalUserService);
        }

        @Test
        @DisplayName("실패: X-Internal-Token 값이 틀리면 401 UNAUTHENTICATED")
        void 토큰_불일치() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.INTERNAL_TOKEN, "wrong-token")
                            .param("role", "HQ_MANAGER"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

            verifyNoInteractions(internalUserService);
        }

        @Test
        @DisplayName("실패: X-Internal-Token 값이 빈 문자열이면 401 UNAUTHENTICATED")
        void 토큰_빈_값() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.INTERNAL_TOKEN, "")
                            .param("role", "HQ_MANAGER"))
                    .andExpect(status().isUnauthorized());

            verifyNoInteractions(internalUserService);
        }

        @Test
        @DisplayName("성공: 내부 경로가 아닌 API에는 내부 토큰을 요구하지 않는다")
        void 내부_경로_외에는_검사하지_않음() throws Exception {
            // 관리자 컨트롤러는 이 테스트에 없어서, 인증·규칙을 통과하면 404가 나온다
            mockMvc.perform(get("/api/v1/user/admin/users").with(admin()))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("GET /internal/users")
    class GetNotificationUsers {

        @Test
        @DisplayName("성공: 조회 결과를 JSON 배열로 응답한다")
        void 조회_성공() throws Exception {
            given(internalUserService.getNotificationUsers(any())).willReturn(List.of(
                    new InternalUserResponse("HQ001", "김영희", Role.HQ_MANAGER, null, UserStatus.ACTIVE)));

            mockMvc.perform(request().param("role", "HQ_MANAGER"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].employeeNumber").value("HQ001"))
                    .andExpect(jsonPath("$[0].role").value("HQ_MANAGER"))
                    .andExpect(jsonPath("$[0].status").value("ACTIVE"));
        }

        @Test
        @DisplayName("성공: Notification이 보내는 파라미터(role, tenancyCode, status)가 그대로 서비스에 전달된다")
        void 파라미터_바인딩() throws Exception {
            given(internalUserService.getNotificationUsers(any())).willReturn(List.of());

            mockMvc.perform(request()
                            .header(AuthHeaders.USER_ID, "BR001")
                            .header(AuthHeaders.TRACE_ID, "trace-123")
                            .param("role", "BRANCH_MANAGER")
                            .param("status", "ACTIVE")
                            .param("tenancyCode", "WH-BR-001"))
                    .andExpect(status().isOk());

            ArgumentCaptor<InternalUserSearchRequest> captor =
                    ArgumentCaptor.forClass(InternalUserSearchRequest.class);
            verify(internalUserService).getNotificationUsers(captor.capture());
            assertThat(captor.getValue().role()).isEqualTo(Role.BRANCH_MANAGER);
            assertThat(captor.getValue().tenancyCode()).isEqualTo("WH-BR-001");
            assertThat(captor.getValue().status()).isEqualTo(UserStatus.ACTIVE);
        }

        @Test
        @DisplayName("성공: 결과가 없으면 빈 배열로 응답한다")
        void 빈_결과() throws Exception {
            given(internalUserService.getNotificationUsers(any())).willReturn(List.of());

            mockMvc.perform(request().param("role", "HQ_MANAGER"))
                    .andExpect(status().isOk())
                    .andExpect(content().json("[]"));
        }

        @Test
        @DisplayName("실패: role이 없으면 400 VALIDATION_ERROR")
        void role_누락() throws Exception {
            mockMvc.perform(request())
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(internalUserService);
        }

        @Test
        @DisplayName("실패: 없는 role 값이면 400 VALIDATION_ERROR")
        void 잘못된_role() throws Exception {
            mockMvc.perform(request().param("role", "HQ_MANGER"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(internalUserService);
        }
    }

    @Nested
    @DisplayName("GET /internal/users/names")
    class GetUserNames {

        private static final String NAMES_URL = URL + "/names";

        @Test
        @DisplayName("성공: 사번과 이름 목록을 JSON 배열로 응답한다")
        void 조회_성공() throws Exception {
            given(internalUserService.getUserNames(any())).willReturn(List.of(
                    new InternalUserNameResponse("HQ001", "김영희"),
                    new InternalUserNameResponse("BR001", "이상철")));

            mockMvc.perform(get(NAMES_URL).header(AuthHeaders.INTERNAL_TOKEN, TOKEN)
                            .param("employeeNumbers", "HQ001,BR001"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].employeeNumber").value("HQ001"))
                    .andExpect(jsonPath("$[0].name").value("김영희"));
        }

        @Test
        @DisplayName("성공: 쉼표로 구분해 보낸 사번이 목록으로 전달된다")
        void 파라미터_바인딩_쉼표() throws Exception {
            given(internalUserService.getUserNames(any())).willReturn(List.of());

            mockMvc.perform(get(NAMES_URL).header(AuthHeaders.INTERNAL_TOKEN, TOKEN)
                            .param("employeeNumbers", "HQ001,BR001"))
                    .andExpect(status().isOk());

            verify(internalUserService).getUserNames(List.of("HQ001", "BR001"));
        }

        @Test
        @DisplayName("성공: 파라미터를 반복해서 보낸 사번이 목록으로 전달된다")
        void 파라미터_바인딩_반복() throws Exception {
            given(internalUserService.getUserNames(any())).willReturn(List.of());

            mockMvc.perform(get(NAMES_URL).header(AuthHeaders.INTERNAL_TOKEN, TOKEN)
                            .param("employeeNumbers", "HQ001")
                            .param("employeeNumbers", "BR001"))
                    .andExpect(status().isOk());

            verify(internalUserService).getUserNames(List.of("HQ001", "BR001"));
        }

        @Test
        @DisplayName("실패: employeeNumbers가 없으면 400 VALIDATION_ERROR")
        void 파라미터_누락() throws Exception {
            mockMvc.perform(get(NAMES_URL).header(AuthHeaders.INTERNAL_TOKEN, TOKEN))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(internalUserService);
        }

        @Test
        @DisplayName("실패: 사번이 100개를 넘으면 400 VALIDATION_ERROR")
        void 사번_개수_초과() throws Exception {
            String[] employeeNumbers = IntStream.rangeClosed(1, 101)
                    .mapToObj(i -> "E%03d".formatted(i))
                    .toArray(String[]::new);

            mockMvc.perform(get(NAMES_URL).header(AuthHeaders.INTERNAL_TOKEN, TOKEN)
                            .param("employeeNumbers", employeeNumbers))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(internalUserService);
        }

        @Test
        @DisplayName("실패: X-Internal-Token 헤더가 없으면 401 UNAUTHENTICATED")
        void 토큰_누락() throws Exception {
            mockMvc.perform(get(NAMES_URL).param("employeeNumbers", "HQ001"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

            verifyNoInteractions(internalUserService);
        }
    }
}