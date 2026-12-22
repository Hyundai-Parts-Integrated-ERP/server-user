package org.allright.serveruser.user.controller;

import org.allright.serveruser.global.config.SecurityConfig;
import org.allright.serveruser.global.dto.PageResponse;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.WorkContext;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.UserStatus;
import org.allright.serveruser.user.dto.request.AdminChangeUserActiveRequest;
import org.allright.serveruser.user.dto.request.AdminUserSearchRequest;
import org.allright.serveruser.user.dto.request.AdminUserUpdateRequest;
import org.allright.serveruser.user.dto.request.CreateUserRequest;
import org.allright.serveruser.user.dto.response.AdminResetUserPasswordResponse;
import org.allright.serveruser.user.dto.response.AdminUserDetailResponse;
import org.allright.serveruser.user.dto.response.AdminUserSummaryResponse;
import org.allright.serveruser.user.dto.response.CreateUserResponse;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.user.service.AdminUserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.allright.serveruser.support.GatewayHeaders.admin;
import static org.allright.serveruser.support.GatewayHeaders.hqUser;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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
                "tenancyName": "서울 강남지점",
                "workContext": "DESK"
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
                            .with(admin())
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
                            .with(hqUser("HQ001", Role.HQ_MANAGER))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: Gateway 인증 헤더가 없으면 401 UNAUTHENTICATED")
        void 인증_헤더가_없는_경우() throws Exception {
            mockMvc.perform(post(URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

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
                    "tenancyName": "서울 강남지점",
                    "workContext": "DESK"
                }
                """;

            mockMvc.perform(post(URL)
                            .with(admin())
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
                    "tenancyName": "서울 강남지점",
                    "workContext": "DESK"
                }
                """;

            mockMvc.perform(post(URL)
                            .with(admin())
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
                    "tenancyName": "서울 강남지점",
                    "workContext": "DESK"
                }
                """;

            mockMvc.perform(post(URL)
                            .with(admin())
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
                            .with(admin())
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
                    "tenancyName": "서울 강남지점",
                    "workContext": "DESK"
                }
                """;

            given(adminUserService.createUser(any(CreateUserRequest.class)))
                    .willThrow(new BusinessException(UserErrorCode.ROLE_TENANCY_MISMATCH));

            mockMvc.perform(post(URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ROLE_TENANCY_MISMATCH"));
        }
    }

    @Nested
    @DisplayName("GET /admin/users")
    class GetUsers {

        private PageResponse<AdminUserSummaryResponse> onePage() {
            AdminUserSummaryResponse user = AdminUserSummaryResponse.builder()
                    .employeeNumber("BR001")
                    .name("김지점")
                    .role(Role.BRANCH_MANAGER)
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-001")
                    .tenancyName("서울 강남지점")
                    .status(UserStatus.ACTIVE)
                    .build();
            return new PageResponse<>(List.of(user), 0, 10, 1, 1);
        }

        @Test
        @DisplayName("성공: 조건 없이 요청하면 기본 페이지(0, 10, 사번 오름차순)로 조회한다")
        void 기본_조회() throws Exception {
            given(adminUserService.getUsers(any(), any())).willReturn(onePage());

            mockMvc.perform(get(URL).with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].employeeNumber").value("BR001"))
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.page").value(0));

            ArgumentCaptor<AdminUserSearchRequest> search = ArgumentCaptor.forClass(AdminUserSearchRequest.class);
            ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
            verify(adminUserService).getUsers(search.capture(), page.capture());

            assertThat(search.getValue().keyword()).isNull();
            assertThat(search.getValue().role()).isNull();
            assertThat(page.getValue().getPageNumber()).isZero();
            assertThat(page.getValue().getPageSize()).isEqualTo(10);
            assertThat(page.getValue().getSort().getOrderFor("employeeNumber").getDirection())
                    .isEqualTo(Sort.Direction.ASC);
        }

        @Test
        @DisplayName("성공: 검색 조건과 페이지 파라미터가 그대로 서비스에 전달된다")
        void 검색_조건_바인딩() throws Exception {
            given(adminUserService.getUsers(any(), any())).willReturn(onePage());

            mockMvc.perform(get(URL).with(admin())
                            .param("keyword", "김")
                            .param("role", "BRANCH_MANAGER")
                            .param("tenancyType", "BRANCH")
                            .param("tenancyCode", "WH-BR-001")
                            .param("status", "ACTIVE")
                            .param("page", "2")
                            .param("size", "20")
                            .param("sort", "createdAt,desc"))
                    .andExpect(status().isOk());

            ArgumentCaptor<AdminUserSearchRequest> search = ArgumentCaptor.forClass(AdminUserSearchRequest.class);
            ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
            verify(adminUserService).getUsers(search.capture(), page.capture());

            assertThat(search.getValue().keyword()).isEqualTo("김");
            assertThat(search.getValue().role()).isEqualTo(Role.BRANCH_MANAGER);
            assertThat(search.getValue().tenancyType()).isEqualTo(TenancyType.BRANCH);
            assertThat(search.getValue().tenancyCode()).isEqualTo("WH-BR-001");
            assertThat(search.getValue().status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(page.getValue().getPageNumber()).isEqualTo(2);
            assertThat(page.getValue().getPageSize()).isEqualTo(20);
            assertThat(page.getValue().getSort().getOrderFor("createdAt").getDirection())
                    .isEqualTo(Sort.Direction.DESC);
        }

        @Test
        @DisplayName("성공: size가 100을 넘으면 100으로 조정된다")
        void 페이지_크기_상한() throws Exception {
            given(adminUserService.getUsers(any(), any())).willReturn(onePage());

            mockMvc.perform(get(URL).with(admin()).param("size", "500"))
                    .andExpect(status().isOk());

            ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
            verify(adminUserService).getUsers(any(), page.capture());
            assertThat(page.getValue().getPageSize()).isEqualTo(100);
        }

        @Test
        @DisplayName("실패: 어드민이 아니면 403 FORBIDDEN")
        void ADMIN이_아닌_경우() throws Exception {
            mockMvc.perform(get(URL).with(hqUser("HQ001", Role.HQ_MANAGER)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 없는 역할 값으로 필터하면 400 VALIDATION_ERROR")
        void 잘못된_enum_값() throws Exception {
            mockMvc.perform(get(URL).with(admin()).param("role", "WRONG"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 검색어가 50자를 넘으면 400 VALIDATION_ERROR")
        void 검색어_길이_초과() throws Exception {
            mockMvc.perform(get(URL).with(admin()).param("keyword", "가".repeat(51)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(adminUserService);
        }
    }

    @Nested
    @DisplayName("GET /admin/users/{employeeNumber}")
    class GetUser {

        private static final String EMPLOYEE_NUMBER = "BR001";
        private static final String DETAIL_URL = URL + "/" + EMPLOYEE_NUMBER;

        private AdminUserDetailResponse detail() {
            return AdminUserDetailResponse.builder()
                    .employeeNumber(EMPLOYEE_NUMBER)
                    .name("김지점")
                    .email("br001@hyundaiparts.com")
                    .role(Role.BRANCH_MANAGER)
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-001")
                    .tenancyName("서울 강남지점")
                    .workContext(WorkContext.DESK)
                    .status(UserStatus.ACTIVE)
                    .createdAt(OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.ofHours(9)))
                    .build();
        }

        @Test
        @DisplayName("성공: 사번으로 조회하면 상세 정보로 200 응답")
        void 상세_조회_성공() throws Exception {
            given(adminUserService.getUser(EMPLOYEE_NUMBER)).willReturn(detail());

            mockMvc.perform(get(DETAIL_URL).with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.employeeNumber").value(EMPLOYEE_NUMBER))
                    .andExpect(jsonPath("$.email").value("br001@hyundaiparts.com"))
                    .andExpect(jsonPath("$.workContext").value("DESK"))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.createdAt").value("2026-01-01T00:00:00+09:00"))
                    .andExpect(jsonPath("$.lastLoginAt").isEmpty());

            verify(adminUserService).getUser(EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("실패: 어드민이 아니면 403 FORBIDDEN")
        void ADMIN이_아닌_경우() throws Exception {
            mockMvc.perform(get(DETAIL_URL).with(hqUser("HQ001", Role.HQ_MANAGER)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 없는 사번이면 404 USER_NOT_FOUND")
        void 사용자가_없는_경우() throws Exception {
            willThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND))
                    .given(adminUserService).getUser(EMPLOYEE_NUMBER);

            mockMvc.perform(get(DETAIL_URL).with(admin()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        }
    }

    @Nested
    @DisplayName("PATCH /admin/users/{employeeNumber}")
    class UpdateUser {

        private static final String EMPLOYEE_NUMBER = "BR001";
        private static final String UPDATE_URL = URL + "/" + EMPLOYEE_NUMBER;

        private static final String UPDATE_BODY = """
            {
                "name": "김지점",
                "email": "br001@hyundaiparts.com",
                "role": "BRANCH_MANAGER",
                "position": "점장",
                "tenancyCode": "WH-BR-002",
                "tenancyName": "서울 서초지점",
                "workContext": "DESK"
            }
            """;

        private AdminUserDetailResponse updated() {
            return AdminUserDetailResponse.builder()
                    .employeeNumber(EMPLOYEE_NUMBER)
                    .name("김지점")
                    .email("br001@hyundaiparts.com")
                    .role(Role.BRANCH_MANAGER)
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-002")
                    .tenancyName("서울 서초지점")
                    .position("점장")
                    .workContext(WorkContext.DESK)
                    .status(UserStatus.ACTIVE)
                    .build();
        }

        @Test
        @DisplayName("성공: 수정된 사용자 상세 정보로 200 응답")
        void 수정_성공() throws Exception {
            given(adminUserService.updateUser(eq(EMPLOYEE_NUMBER), any(AdminUserUpdateRequest.class)))
                    .willReturn(updated());

            mockMvc.perform(patch(UPDATE_URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(UPDATE_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.employeeNumber").value(EMPLOYEE_NUMBER))
                    .andExpect(jsonPath("$.role").value("BRANCH_MANAGER"))
                    .andExpect(jsonPath("$.tenancyCode").value("WH-BR-002"))
                    .andExpect(jsonPath("$.tenancyName").value("서울 서초지점"));

            ArgumentCaptor<AdminUserUpdateRequest> captor =
                    ArgumentCaptor.forClass(AdminUserUpdateRequest.class);
            verify(adminUserService).updateUser(eq(EMPLOYEE_NUMBER), captor.capture());
            assertThat(captor.getValue().role()).isEqualTo(Role.BRANCH_MANAGER);
            assertThat(captor.getValue().tenancyCode()).isEqualTo("WH-BR-002");
            assertThat(captor.getValue().workContext()).isEqualTo(WorkContext.DESK);
        }

        @Test
        @DisplayName("실패: 어드민이 아니면 403 FORBIDDEN")
        void ADMIN이_아닌_경우() throws Exception {
            mockMvc.perform(patch(UPDATE_URL)
                            .with(hqUser("HQ001", Role.HQ_MANAGER))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(UPDATE_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 소속 이름이 없으면 400 VALIDATION_ERROR")
        void 소속_이름_누락() throws Exception {
            String body = """
                {
                    "name": "김지점",
                    "email": "br001@hyundaiparts.com",
                    "role": "BRANCH_MANAGER",
                    "tenancyCode": "WH-BR-002"
                }
                """;

            mockMvc.perform(patch(UPDATE_URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 수정 대상이 ADMIN 계정이면 403 ADMIN_NOT_MODIFIABLE")
        void ADMIN_계정_수정() throws Exception {
            willThrow(new BusinessException(UserErrorCode.ADMIN_NOT_MODIFIABLE))
                    .given(adminUserService).updateUser(eq("ADMIN"), any(AdminUserUpdateRequest.class));

            mockMvc.perform(patch(URL + "/ADMIN")
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(UPDATE_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ADMIN_NOT_MODIFIABLE"));
        }

        @Test
        @DisplayName("실패: 없는 사번이면 404 USER_NOT_FOUND")
        void 사용자가_없는_경우() throws Exception {
            willThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND))
                    .given(adminUserService).updateUser(eq(EMPLOYEE_NUMBER), any(AdminUserUpdateRequest.class));

            mockMvc.perform(patch(UPDATE_URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(UPDATE_BODY))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        }

        @Test
        @DisplayName("실패: 근무 환경이 없으면 400 - VALIDATION_ERROR")
        void 근무환경이_없으면_에러() throws Exception {
            String body = VALID_BODY.replace(",\n    \"workContext\": \"DESK\"", "");

            mockMvc.perform(post(URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("workContext"));

            verifyNoInteractions(adminUserService);
        }
    }

    @Nested
    @DisplayName("PATCH /admin/users/{employeeNumber}/status")
    class ChangeUserActive {

        private static final String EMPLOYEE_NUMBER = "BR001";
        private static final String STATUS_URL = URL + "/" + EMPLOYEE_NUMBER + "/status";

        private String body(String status) {
            return """
                { "status": "%s" }
                """.formatted(status);
        }

        private AdminUserDetailResponse suspended() {
            return AdminUserDetailResponse.builder()
                    .employeeNumber(EMPLOYEE_NUMBER)
                    .role(Role.BRANCH_STAFF)
                    .status(UserStatus.SUSPENDED)
                    .build();
        }

        @Test
        @DisplayName("성공: 정지하면 변경된 상태로 200 응답")
        void 정지_성공() throws Exception {
            given(adminUserService.changeUserActive(eq(EMPLOYEE_NUMBER), any(AdminChangeUserActiveRequest.class)))
                    .willReturn(suspended());

            mockMvc.perform(patch(STATUS_URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("SUSPENDED")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.employeeNumber").value(EMPLOYEE_NUMBER))
                    .andExpect(jsonPath("$.status").value("SUSPENDED"));

            ArgumentCaptor<AdminChangeUserActiveRequest> captor =
                    ArgumentCaptor.forClass(AdminChangeUserActiveRequest.class);
            verify(adminUserService).changeUserActive(eq(EMPLOYEE_NUMBER), captor.capture());
            assertThat(captor.getValue().status()).isEqualTo(UserStatus.SUSPENDED);
        }

        @Test
        @DisplayName("실패: 어드민이 아니면 403 FORBIDDEN")
        void ADMIN이_아닌_경우() throws Exception {
            mockMvc.perform(patch(STATUS_URL)
                            .with(hqUser("HQ001", Role.HQ_MANAGER))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("SUSPENDED")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: status가 없으면 400 VALIDATION_ERROR")
        void status_누락() throws Exception {
            mockMvc.perform(patch(STATUS_URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 없는 status 값이면 400 VALIDATION_ERROR")
        void 잘못된_status() throws Exception {
            mockMvc.perform(patch(STATUS_URL)
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("DELETED")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 대상이 ADMIN 계정이면 403 ADMIN_NOT_MODIFIABLE")
        void ADMIN_계정() throws Exception {
            willThrow(new BusinessException(UserErrorCode.ADMIN_NOT_MODIFIABLE))
                    .given(adminUserService).changeUserActive(eq("ADMIN"), any(AdminChangeUserActiveRequest.class));

            mockMvc.perform(patch(URL + "/ADMIN/status")
                            .with(admin())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("SUSPENDED")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ADMIN_NOT_MODIFIABLE"));
        }
    }

    @Nested
    @DisplayName("POST /admin/users/{employeeNumber}/reset-password")
    class ResetUserPassword {

        private static final String EMPLOYEE_NUMBER = "BR001";
        private static final String RESET_URL = URL + "/" + EMPLOYEE_NUMBER + "/reset-password";

        @Test
        @DisplayName("성공: 재발급하면 임시 비밀번호로 200 응답")
        void 재발급_성공() throws Exception {
            given(adminUserService.resetUserPassword(EMPLOYEE_NUMBER))
                    .willReturn(AdminResetUserPasswordResponse.from("Kp7mXa3Q"));

            mockMvc.perform(post(RESET_URL).with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.temporaryPassword").value("Kp7mXa3Q"));

            verify(adminUserService).resetUserPassword(EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("실패: 어드민이 아니면 403 FORBIDDEN")
        void ADMIN이_아닌_경우() throws Exception {
            mockMvc.perform(post(RESET_URL).with(hqUser("HQ001", Role.HQ_MANAGER)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(adminUserService);
        }

        @Test
        @DisplayName("실패: 대상이 ADMIN 계정이면 403 ADMIN_NOT_MODIFIABLE")
        void ADMIN_계정() throws Exception {
            willThrow(new BusinessException(UserErrorCode.ADMIN_NOT_MODIFIABLE))
                    .given(adminUserService).resetUserPassword("ADMIN");

            mockMvc.perform(post(URL + "/ADMIN/reset-password").with(admin()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ADMIN_NOT_MODIFIABLE"));
        }

        @Test
        @DisplayName("실패: 정지된 사용자면 409 SUSPENDED_USER_PASSWORD_RESET")
        void 정지된_사용자() throws Exception {
            willThrow(new BusinessException(UserErrorCode.SUSPENDED_USER_PASSWORD_RESET))
                    .given(adminUserService).resetUserPassword(EMPLOYEE_NUMBER);

            mockMvc.perform(post(RESET_URL).with(admin()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("SUSPENDED_USER_PASSWORD_RESET"));
        }

        @Test
        @DisplayName("실패: 없는 사번이면 404 USER_NOT_FOUND")
        void 사용자가_없는_경우() throws Exception {
            willThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND))
                    .given(adminUserService).resetUserPassword(EMPLOYEE_NUMBER);

            mockMvc.perform(post(RESET_URL).with(admin()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        }
    }
}