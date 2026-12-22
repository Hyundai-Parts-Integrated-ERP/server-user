package org.allright.serveruser.user.controller;

import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.global.config.SecurityConfig;
import org.allright.serveruser.user.domain.WorkContext;
import org.allright.serveruser.user.dto.request.ChangePasswordRequest;
import org.allright.serveruser.user.dto.response.LoginHistoryResponse;
import org.allright.serveruser.user.dto.response.MyActivitiesResponse;
import org.allright.serveruser.user.dto.response.MyActivityResponse;
import org.allright.serveruser.user.dto.response.MyInfoResponse;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.UserStatus;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.user.service.MyActivityService;
import org.allright.serveruser.user.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.allright.serveruser.support.GatewayHeaders.branchUser;
import static org.allright.serveruser.support.GatewayHeaders.hqUser;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerTest {

    private static final String ME_URL = "/api/v1/user/users/me";
    private static final String PASSWORD_URL = "/api/v1/user/users/me/password";

    private static final String EMPLOYEE_NUMBER = "HQ001";
    private static final String CURRENT_PASSWORD = "currentPassword1234";
    private static final String NEW_PASSWORD = "newPassword1234";

    private static final OffsetDateTime CREATED_AT = OffsetDateTime
            .of(2026, 1, 1, 9, 30, 15, 0, ZoneOffset.ofHours(9));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private MyActivityService myActivityService;

    private MyInfoResponse createMyInfo() {
        return MyInfoResponse.builder()
                .employeeNumber(EMPLOYEE_NUMBER)
                .name("홍길동")
                .role(Role.HQ_STAFF)
                .tenancyType(TenancyType.HQ)
                .tenancyCode("HQ")
                .tenancyName("본사")
                .position("대리")
                .workContext(WorkContext.DESK)
                .status(UserStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .build()
                ;
    }

    private String passwordBody(String currentPassword, String newPassword) {
        return """
                {"currentPassword": "%s", "newPassword": "%s"}
                """.formatted(currentPassword, newPassword);
    }


    @Nested
    @DisplayName("PATCH /me/password")
    class ChangePassword {

        @Test
        @DisplayName("성공: 204로 응답하고, 헤더의 사번과 요청 본문을 서비스에 넘긴다.")
        void 비밀번호_변경_성공() throws Exception {

            mockMvc.perform(patch(PASSWORD_URL)
                            .with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordBody(CURRENT_PASSWORD, NEW_PASSWORD)))
                    .andExpect(status().isNoContent());

            verify(userService).changePassword(EMPLOYEE_NUMBER,
                    new ChangePasswordRequest(CURRENT_PASSWORD, NEW_PASSWORD));
        }

        @Test
        @DisplayName("실패: 현재 비밀번호가 틀리면 400 - INVALID_CURRNET_PASSWORD")
        void 현재_비밀번호가_틀릴_경우() throws Exception {
            willThrow(new BusinessException(UserErrorCode.
                    INVALID_CURRENT_PASSWORD))
                    .given(userService).changePassword(eq(EMPLOYEE_NUMBER), any());

            mockMvc.perform(patch(PASSWORD_URL)
                            .with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordBody("wrong-password", NEW_PASSWORD)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_CURRENT_PASSWORD"));
        }

        @Test
        @DisplayName("실패: 새 비밀번호가 현재와 같으면 400 - SAME_AS_CURRENT_PASSWORD")
        void 새_비밀번호가_같은_경우() throws Exception {
            willThrow(new BusinessException(UserErrorCode.SAME_AS_CURRENT_PASSWORD))
                    .given(userService).changePassword(eq(EMPLOYEE_NUMBER), any());

            mockMvc.perform(patch(PASSWORD_URL)
                            .with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordBody(CURRENT_PASSWORD, CURRENT_PASSWORD)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("SAME_AS_CURRENT_PASSWORD"));
        }

        @Test
        @DisplayName("실패: 사용자가 없으면 404 - USER_NOT_FOUND")
        void 사용자를_찾을_수_없다() throws Exception {
            willThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND))
                    .given(userService).changePassword(eq(EMPLOYEE_NUMBER), any());

            mockMvc.perform(patch(PASSWORD_URL)
                            .with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordBody(CURRENT_PASSWORD, NEW_PASSWORD)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        }

        @Test
        @DisplayName("실패: 새 비밀번호가 8자 미만이면 400 - VALIDATION_ERROR")
        void 새_비밀번호가_너무_짧은_경우() throws Exception {
            mockMvc.perform(patch(PASSWORD_URL)
                            .with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordBody(CURRENT_PASSWORD, "short")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("newPassword"));

            verifyNoInteractions(userService);
        }

        @Test
        @DisplayName("실패: 현재 비밀번호가 비어 있으면 400 - VALIDATION_ERROR")
        void 현재_비밀번호가_비어있는_경우() throws Exception {
            mockMvc.perform(patch(PASSWORD_URL)
                    .with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(passwordBody("", NEW_PASSWORD)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field")
                            .value("currentPassword"));

            verifyNoInteractions(userService);
        }

        @Test
        @DisplayName("실패: Gateway 인증 헤더가 없으면 401")
        void 헤더가_없는_경우() throws Exception {
            mockMvc.perform(patch(PASSWORD_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordBody(CURRENT_PASSWORD, NEW_PASSWORD)))
                    .andExpect(status().isUnauthorized());

            verifyNoInteractions(userService);
        }
    }



    @Nested
    @DisplayName("GET /me")
    class getMyInfo {

        @Test
        @DisplayName("성공: 헤더의 사번으로 본인 정보를 조회해 200으로 응답")
        void 본인_정보_조회_성공() throws Exception {
            given(userService.getMyInfo(EMPLOYEE_NUMBER))
                    .willReturn(createMyInfo());

            mockMvc.perform(get(ME_URL).with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.employeeNumber").value(EMPLOYEE_NUMBER))
                    .andExpect(jsonPath("$.name").value("홍길동"))
                    .andExpect(jsonPath("$.role").value("HQ_STAFF"))
                    .andExpect(jsonPath("$.tenancyName").value("본사"))
                    .andExpect(jsonPath("$.position").value("대리"))
                    .andExpect(jsonPath("$.workContext").value("DESK"))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.createdAt").value("2026-01-01T09:30:15+09:00"));
        }

        @Test
        @DisplayName("성공: 응답에 비밀번호는 포함되지 않는다")
        void 비밀번호_미포함() throws Exception {
            given(userService.getMyInfo(EMPLOYEE_NUMBER))
                    .willReturn(createMyInfo());

            mockMvc.perform(get(ME_URL).with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.password").doesNotExist());
        }

        @Test
        @DisplayName("실패: 사용자가 없으면 404 - USER_NOT_FOUND")
        void 사용자를_찾을_수_없다() throws Exception {
            given(userService.getMyInfo(EMPLOYEE_NUMBER))
                    .willThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

            mockMvc.perform(get(ME_URL).with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        }

        @Test
        @DisplayName("실패: Gateway 인증 헤더가 없으면 401 - 서비스 미호출")
        void 헤더가_없을_경우() throws Exception {
            mockMvc.perform(get(ME_URL))
                    .andExpect(status().isUnauthorized());

            verifyNoInteractions(userService);
        }

        @Test
        @DisplayName("실패: POST로 요청하면 405 - METHOD_NOT_ALLOWED")
        void 지원하지_않는_메서드() throws Exception {
            mockMvc.perform(post(ME_URL).with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF)))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        }
    }

    @Nested
    @DisplayName("GET /me/login-histories")
    class GetMyLoginHistories {

        private static final String HISTORIES_URL = ME_URL + "/login-histories";

        @Test
        @DisplayName("성공: 인증된 사용자의 사번으로 조회해 이력 배열을 응답한다")
        void 로그인_이력_조회_성공() throws Exception {
            given(userService.getMyLoginHistories(EMPLOYEE_NUMBER)).willReturn(List.of(
                    LoginHistoryResponse.builder()
                            .tenancyCode("HQ").tenancyName("본사")
                            .clientType(ClientType.WEB).device("Chrome / macOS")
                            .loggedInAt(CREATED_AT)
                            .build()));

            mockMvc.perform(get(HISTORIES_URL).with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].tenancyName").value("본사"))
                    .andExpect(jsonPath("$[0].clientType").value("WEB"))
                    .andExpect(jsonPath("$[0].device").value("Chrome / macOS"))
                    .andExpect(jsonPath("$[0].loggedInAt").exists())
                    .andExpect(jsonPath("$[0].userAgent").doesNotExist());   // 원본 UA는 응답하지 않음

            verify(userService).getMyLoginHistories(EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("성공: 이력이 없으면 빈 배열로 응답한다")
        void 이력_없음() throws Exception {
            given(userService.getMyLoginHistories(EMPLOYEE_NUMBER)).willReturn(List.of());

            mockMvc.perform(get(HISTORIES_URL).with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF)))
                    .andExpect(status().isOk())
                    .andExpect(content().json("[]"));
        }

        @Test
        @DisplayName("실패: Gateway 인증 헤더가 없으면 401 - 서비스 미호출")
        void 헤더가_없을_경우() throws Exception {
            mockMvc.perform(get(HISTORIES_URL))
                    .andExpect(status().isUnauthorized());

            verifyNoInteractions(userService);
        }
    }

    @Nested
    @DisplayName("GET /me/activities")
    class GetMyActivities {

        private static final String ACTIVITIES_URL = ME_URL + "/activities";

        @Test
        @DisplayName("성공: 인증된 사용자 정보로 조회해 활동과 조회 실패 서비스를 응답한다")
        void 내_활동_조회_성공() throws Exception {
            given(myActivityService.getMyActivities(any())).willReturn(MyActivitiesResponse.of(
                    List.of(MyActivityResponse.builder()
                            .orderType("PO").orderNumber("PO-2026-0012")
                            .action("CONFIRMED").occurredAt(CREATED_AT)
                            .build()),
                    List.of("sales")));

            mockMvc.perform(get(ACTIVITIES_URL).with(hqUser(EMPLOYEE_NUMBER, Role.HQ_STAFF)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.activities.length()").value(1))
                    .andExpect(jsonPath("$.activities[0].orderType").value("PO"))
                    .andExpect(jsonPath("$.activities[0].orderNumber").value("PO-2026-0012"))
                    .andExpect(jsonPath("$.activities[0].action").value("CONFIRMED"))
                    .andExpect(jsonPath("$.activities[0].occurredAt").exists())
                    .andExpect(jsonPath("$.unavailableServices[0]").value("sales"));

            verify(myActivityService).getMyActivities(argThat(user ->
                    EMPLOYEE_NUMBER.equals(user.employeeNumber()) && user.tenancyType() == TenancyType.HQ));
        }

        @Test
        @DisplayName("성공: 지점 사용자는 지점 소속으로 서비스에 전달한다")
        void 지점_사용자() throws Exception {
            given(myActivityService.getMyActivities(any())).willReturn(MyActivitiesResponse.of(List.of(), List.of()));

            mockMvc.perform(get(ACTIVITIES_URL).with(branchUser("BR001", Role.BRANCH_STAFF)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.activities").isEmpty())
                    .andExpect(jsonPath("$.unavailableServices").isEmpty());

            verify(myActivityService).getMyActivities(argThat(user ->
                    "BR001".equals(user.employeeNumber()) && user.tenancyType() == TenancyType.BRANCH));
        }

        @Test
        @DisplayName("실패: Gateway 인증 헤더가 없으면 401 - 서비스 미호출")
        void 헤더가_없을_경우() throws Exception {
            mockMvc.perform(get(ACTIVITIES_URL))
                    .andExpect(status().isUnauthorized());

            verifyNoInteractions(myActivityService);
        }
    }
}
