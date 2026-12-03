package org.allright.serveruser.user.controller;

import org.allright.serveruser.global.config.SecurityConfig;
import org.allright.serveruser.user.dto.CreateUserRequest;
import org.allright.serveruser.user.dto.CreateUserResponse;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.UserStatus;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.user.service.AdminUserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminUserController.class)
@Import(SecurityConfig.class)
class AdminUserControllerTest {

    private static final String URL = "/api/v1/user/admin/users";

    // 검증을 모두 통과하는 기본 요청 (비밀번호 AUTO)
    private static final String VALID_BODY = """
            {
                "employeeNumber": "BR010",
                "name": "김지점",
                "email": "br010@hyundaiparts.com",
                "role": "BRANCH_STAFF",
                "tenancyCode": "WH-BR-001",
                "tenancyName": "서울 강남지점"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminUserService adminUserService;

    private CreateUserResponse createResponse(String temporaryPassword) {
        return CreateUserResponse.builder()
                .employeeNumber("BR010")
                .name("김지점")
                .role(Role.BRANCH_STAFF)
                .tenancyCode("WH-BR-001")
                .tenancyName("서울 강남지점")
                .status(UserStatus.PENDING)
                .temporaryPassword(temporaryPassword)
                .build();
    }

    @Nested
    @DisplayName("POST /admin/users")
    class CreateUser {

        @Test
        @DisplayName("성공: 어드민이 등록하면 임시 비밀번호로 응답한다.")
        void 사용자_등록_성공() throws Exception {
            given(adminUserService.createUser(any(CreateUserRequest.class)))
                    .willReturn(createResponse("Kp7mXa3QvR9d"));

            mockMvc.perform(post(URL)
                            .header(AuthHeaders.ROLE, "ADMIN")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.employeeNumber").value("BR010"))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.temporaryPassword").value("Kp7mXa3QvR9d"));

            verify(adminUserService).createUser(any(CreateUserRequest.class));
        }

        @Test
        @DisplayName("실패: 어드민이 아니면 403 FORBIDDEN")
        void ADMIN이_아닌_경우() throws Exception {
            mockMvc.perform(post(URL)
                            .header(AuthHeaders.ROLE, "HQ_MANAGER")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 역할 헤더가 없으면 400")
        void 역할_헤더가_없는_경우() throws Exception {
            mockMvc.perform(post(URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 이름이 비어 있으면 400 - VALIDATION_ERROR")
        void 이름이_없으면_에러() throws Exception {
            String body = """
                {
                    "employeeNumber": "BR010",
                    "name": "",
                    "email": "br010@hyundaiparts.com",
                    "role": "BRANCH_STAFF",
                    "tenancyCode": "WH-BR-001",
                    "tenancyName": "서울 강남지점"
                }
                """;

            mockMvc.perform(post(URL)
                            .header(AuthHeaders.ROLE, "ADMIN")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("name"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 이메일 형식이 틀리면 400")
        void 이메일_형식이_틀리면_에러() throws Exception {
            String body = """
                {
                    "employeeNumber": "BR010",
                    "name": "김지점",
                    "email": "not-email",
                    "role": "BRANCH_STAFF",
                    "tenancyCode": "WH-BR-001",
                    "tenancyName": "서울 강남지점"
                }
                """;

            mockMvc.perform(post(URL)
                            .header(AuthHeaders.ROLE, "ADMIN")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("errors[0].field").value("email"));
        }

        @Test
        @DisplayName("실패: 역할이 없으면 400 에러")
        void 역할이_없으면_에러() throws Exception{
            String body = """
                {
                    "employeeNumber": "BR010",
                    "name": "김지점",
                    "email": "br010@hyundaiparts.com",
                    "tenancyCode": "WH-BR-001",
                    "tenancyName": "서울 강남지점"
                }
                """;

            mockMvc.perform(post(URL)
                            .header(AuthHeaders.ROLE, "ADMIN")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("errors[0].field").value("role"));
        }

        @Test
        @DisplayName("실패: 사번이 중복이면 409 에러")
        void 사번이_중복() throws Exception {
            given(adminUserService.createUser(any(CreateUserRequest.class)))
                    .willThrow(new BusinessException(UserErrorCode.DUPLICATE_EMPLOYEE_NUMBER));

            mockMvc.perform(post(URL)
                            .header(AuthHeaders.ROLE, "ADMIN")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("DUPLICATE_EMPLOYEE_NUMBER"));
        }

        @Test
        @DisplayName("실패: 역할과 소속이 다르면 400 - ROLE_TENANCY_MISMATCH")
        void 역할과_소속이_다른_경우() throws Exception {
            String body = """
                {
                    "employeeNumber": "BR010",
                    "name": "김지점",
                    "email": "br010@hyundaiparts.com",
                    "role": "BRANCH_STAFF",
                    "tenancyCode": "HQ",
                    "tenancyName": "서울 강남지점"
                }
                """;

            given(adminUserService.createUser(any(CreateUserRequest.class)))
                    .willThrow(new BusinessException(UserErrorCode.ROLE_TENANCY_MISMATCH));

            mockMvc.perform(post(URL)
                            .header(AuthHeaders.ROLE, "ADMIN")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ROLE_TENANCY_MISMATCH"));
        }
    }

}