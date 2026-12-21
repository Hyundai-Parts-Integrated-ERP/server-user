package org.allright.serveruser.user.service;

import org.allright.serveruser.auth.repository.RefreshTokenRepository;
import org.allright.serveruser.global.dto.PageResponse;
import org.allright.serveruser.user.client.WarehouseClient;
import org.allright.serveruser.user.client.WarehouseInfo;
import org.allright.serveruser.user.domain.*;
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
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.allright.serveruser.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    // 테스트 시각 고정: 2026-12-04 18:00 (KST)
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T09:00:00Z"),
            ZoneId.of("Asia/Seoul"));
    private static final OffsetDateTime NOW = OffsetDateTime.now(CLOCK);

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private WarehouseClient warehouseClient;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AdminUserService adminUserService;

    @BeforeEach
    void setUp() {
        adminUserService = new AdminUserService(userRepository, refreshTokenRepository, passwordEncoder, CLOCK,
                warehouseClient);
    }

    // 정상 케이스
    private CreateUserRequest branchStaffRequest() {
        return new CreateUserRequest(
                "BR010", "김지점", "br010@hyundaiparts.com",
                Role.BRANCH_STAFF, "WH-BR-001", "서울 강남지점",
                "주임", null
        );
    }

    // 실패 케이스
    private CreateUserRequest request(Role role, String tenancyCode, String tenancyName) {
        return new CreateUserRequest(
                "BR010", "김지점", "br010@hyundaiparts.com",
                role, tenancyCode, tenancyName, null, null
        );
    }

    private void givenBranch(String code, String name) {
        given(warehouseClient.find(code)).willReturn(Optional.of(
                new WarehouseInfo(code, name, "BRANCH", true)));
    }


    @Nested
    @DisplayName("createUser")
    class CreateUser {

        @Test
        @DisplayName("성공: PENDING 상태로 저장되고 암호화된 임시 비밀번호를 반환한다.")
        void 사용자_등록_성공() {
            givenBranch("WH-BR-001", "서울 강남지점");
            CreateUserResponse response = adminUserService.createUser(branchStaffRequest());

            // ArgumentCaptor: 객체를 만들어 repo.saveAndFlush()에 넘기기만 한다.
            //      repo가 가짜라서 저장된 걸 다시 꺼내볼 수가 없었는데, save에 넘어간 객체를 꺼낼 수 있다.
            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).saveAndFlush(captor.capture());
            User saved = captor.getValue();

            assertThat(saved.getEmployeeNumber()).isEqualTo("BR010");
            assertThat(saved.getTenancyType()).isEqualTo(TenancyType.BRANCH);
            assertThat(saved.getTenancyName()).isEqualTo("서울 강남지점");
            assertThat(saved.getStatus()).isEqualTo(UserStatus.PENDING);
            assertThat(saved.getCreatedAt()).isEqualTo(NOW);
            assertThat(saved.getUpdatedAt()).isEqualTo(NOW);
            assertThat(response.temporaryPassword()).hasSize(8);
            assertThat(saved.getPassword()).isNotEqualTo(response.temporaryPassword());
            assertThat(passwordEncoder.matches(response.temporaryPassword(), saved.getPassword()))
                    .isTrue();
        }

        @Test
        @DisplayName("실패: ADMIN 역할은 등록할 수 없다 - FORBIDDEN")
        void ADMIN_역할_등록_불가() {
            CreateUserRequest req = request(Role.ADMIN, "HQ", "본사");

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(CommonErrorCode.FORBIDDEN);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("실패: 본사 역할인데 소속 코드가 HQ가 아닐 경우 - ROLE_TENANCY_MISMATCH")
        void 본사_역할인데_소속코드가_NOT_HQ() {
            CreateUserRequest req = request(Role.HQ_STAFF, "WH-BR-001", null);

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ROLE_TENANCY_MISMATCH);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("실패: 지점 역할인데 소속 코드가 HQ일 경우 - ROLE_TENANCY_MISMATCH")
        void 지점_역할인데_소속코드가_HQ() {
            CreateUserRequest req = request(Role.BRANCH_STAFF, "HQ", "서울 강남지점");

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ROLE_TENANCY_MISMATCH);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("실패: 지점 역할인데 지점 이름이 없는 경우 - VALIDATION_ERROR")
        void 지점_역할인데_지점_이름이_없는_경우() {
            CreateUserRequest req = request(Role.BRANCH_MANAGER, "WH-BR-001", null);

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(CommonErrorCode.VALIDATION_ERROR);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("실패: 사번이 중복일 경우 - DUPLICATE_EMPLOYEE_NUMBER")
        void 사번이_중복() {
            given(userRepository.existsByEmployeeNumber("BR010")).willReturn(true);

            CreateUserRequest req = request(Role.HQ_STAFF, "HQ", "본사");

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.DUPLICATE_EMPLOYEE_NUMBER);

            verify(userRepository, never()).existsByEmail(any());
            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("실패: 이메일이 중복일 경우 - DUPLICATE_EMAIL")
        void 이메일이_중복() {
            given(userRepository.existsByEmail("br010@hyundaiparts.com")).willReturn(true);

            CreateUserRequest req = request(Role.HQ_STAFF, "HQ", "본사");

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.DUPLICATE_EMAIL);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("성공: 본사 사용자는 소속 이름이 HQ로 저장된다.")
        void 본사_사용자는_소속이_HQ() {
            CreateUserRequest req = request(Role.HQ_STAFF, "HQ", "본사");

            adminUserService.createUser(req);

            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).saveAndFlush(captor.capture());
            User saved = captor.getValue();

            assertThat(saved.getRole()).isEqualTo(Role.HQ_STAFF);
            assertThat(saved.getTenancyCode()).isEqualTo("HQ");
            assertThat(saved.getTenancyName()).isEqualTo("HQ");
        }

        @Test
        @DisplayName("성공: 사번에 공백이 있다면 제거하고, 이메일에 대문자가 있어도 소문자로 저장된다.")
        void 사번_공백_제거와_이메일은_소문자_저장() {
            givenBranch("WH-BR-001", "서울 강남지점");
            CreateUserRequest req = new CreateUserRequest(
                    " BR010 ", "김지점", "BR010@HyundaiParts.COM",
                    Role.BRANCH_STAFF, "WH-BR-001", "서울 강남지점", "주임",
                    WorkContext.DESK
            );

            adminUserService.createUser(req);

            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).saveAndFlush(captor.capture());
            User saved = captor.getValue();

            assertThat(saved.getEmployeeNumber()).isEqualTo("BR010");
            assertThat(saved.getEmail()).isEqualTo("br010@hyundaiparts.com");

            verify(userRepository).existsByEmployeeNumber("BR010");
            verify(userRepository).existsByEmail("br010@hyundaiparts.com");
        }

        @Test
        @DisplayName("성공: 임시 비밀번호는 매번 다르게 발급된다.")
        void 임시_비밀번호는_매번_다르다() {
            givenBranch("WH-BR-001", "서울 강남지점");
            CreateUserResponse req1 = adminUserService.createUser(branchStaffRequest());
            CreateUserResponse req2 = adminUserService.createUser(branchStaffRequest());

            assertThat(req1.temporaryPassword()).isNotEqualTo(req2.temporaryPassword());
        }

        @Test
        @DisplayName("실패: 동시 등록으로 사번 unique 제약에 걸리면 DUPLICATE_EMPLOYEE_NUMBER 예외로 변환한다")
        void 동시_등록_사번_제약_위반() {
            givenBranch("WH-BR-001", "서울 강남지점");
            given(userRepository.saveAndFlush(any(User.class))).willThrow(new DataIntegrityViolationException(
                    "unique violation",
                    new RuntimeException("duplicate key value violates unique constraint \"uk_users_employee_number\"")));

            assertThatThrownBy(() -> adminUserService.createUser(branchStaffRequest()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.DUPLICATE_EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("실패: 동시 등록으로 이메일 unique 제약에 걸리면 DUPLICATE_EMAIL 예외로 변환한다")
        void 동시_등록_이메일_제약_위반() {
            givenBranch("WH-BR-001", "서울 강남지점");
            given(userRepository.saveAndFlush(any(User.class))).willThrow(new DataIntegrityViolationException(
                    "unique violation",
                    new RuntimeException("duplicate key value violates unique constraint \"uk_users_email\"")));

            assertThatThrownBy(() -> adminUserService.createUser(branchStaffRequest()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.DUPLICATE_EMAIL);
        }

        @Test
        @DisplayName("실패: 없는 지점 코드면 BRANCH_NOT_FOUND")
        void 없는_지점_코드() {
            given(warehouseClient.find("WH-BR-001")).willReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.createUser(branchStaffRequest()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.BRANCH_NOT_FOUND);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("실패: 지점이 아닌 본사 창고 코드면 NOT_BRANCH")
        void 본사_창고_코드() {
            given(warehouseClient.find("WH-HQ-001")).willReturn(Optional.of(
                    new WarehouseInfo("WH-HQ-001", "서울 창고", "HQ", true)));

            assertThatThrownBy(() -> adminUserService.createUser(
                    request(Role.BRANCH_STAFF, "WH-HQ-001", "서울 창고")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.NOT_BRANCH);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("실패: 폐점한 지점이면 INACTIVE_BRANCH")
        void 폐점한_지점() {
            given(warehouseClient.find("WH-BR-001")).willReturn(Optional.of(
                    new WarehouseInfo("WH-BR-001", "서울 강남지점", "BRANCH", false)));

            assertThatThrownBy(() -> adminUserService.createUser(branchStaffRequest()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.INACTIVE_BRANCH);

            verify(userRepository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("getUsers")
    class GetUsers {

        private final AdminUserSearchRequest noCondition =
                new AdminUserSearchRequest(null, null, null, null, null);

        private User savedUser(String employeeNumber) {
            return User.builder()
                    .employeeNumber(employeeNumber)
                    .name("김지점")
                    .email(employeeNumber.toLowerCase() + "@hyundaiparts.com")
                    .encodedPassword("encoded")
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-001")
                    .tenancyName("서울 강남지점")
                    .role(Role.BRANCH_STAFF)
                    .status(UserStatus.ACTIVE)
                    .createdAt(NOW)
                    .build();
        }

        @Test
        @DisplayName("성공: 조회 결과를 목록 응답으로 바꾸고 페이지 정보를 함께 반환한다")
        void 목록_조회_성공() {
            Pageable pageable = PageRequest.of(0, 2, Sort.by("employeeNumber"));
            given(userRepository.findAll(any(Specification.class), eq(pageable)))
                    .willReturn(new PageImpl<>(
                            List.of(savedUser("BR001"), savedUser("BR002")), pageable, 5));

            PageResponse<AdminUserSummaryResponse> result =
                    adminUserService.getUsers(noCondition, pageable);

            assertThat(result.content()).extracting(AdminUserSummaryResponse::employeeNumber)
                    .containsExactly("BR001", "BR002");
            assertThat(result.content().get(0).createdAt()).isEqualTo(NOW);
            assertThat(result.page()).isZero();
            assertThat(result.size()).isEqualTo(2);
            assertThat(result.totalElements()).isEqualTo(5);
            assertThat(result.totalPages()).isEqualTo(3);
        }

        @Test
        @DisplayName("성공: 결과가 없으면 빈 목록을 반환한다")
        void 빈_결과() {
            Pageable pageable = PageRequest.of(0, 10);
            Pageable expected = PageRequest.of(0, 10, Sort.by("employeeNumber"));
            given(userRepository.findAll(any(Specification.class), eq(expected)))
                    .willReturn(Page.empty(expected));

            PageResponse<AdminUserSummaryResponse> result =
                    adminUserService.getUsers(noCondition, pageable);

            assertThat(result.content()).isEmpty();
            assertThat(result.totalElements()).isZero();
        }

        @Test
        @DisplayName("실패: 허용하지 않은 항목으로 정렬하면 VALIDATION_ERROR, 조회하지 않는다")
        void 허용되지_않은_정렬() {
            Pageable pageable = PageRequest.of(0, 10, Sort.by("password"));

            assertThatThrownBy(() -> adminUserService.getUsers(noCondition, pageable))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(CommonErrorCode.VALIDATION_ERROR);

            verify(userRepository, never()).findAll(any(Specification.class), any(Pageable.class));
        }
    }

    @Nested
    @DisplayName("getUser")
    class GetUser {

        private static final String EMPLOYEE_NUMBER = "BR001";

        private User savedUser() {
            return User.builder()
                    .employeeNumber(EMPLOYEE_NUMBER)
                    .name("김지점")
                    .email("br001@hyundaiparts.com")
                    .encodedPassword("encoded")
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-001")
                    .tenancyName("서울 강남지점")
                    .role(Role.BRANCH_MANAGER)
                    .position("지점장")
                    .workContext(WorkContext.DESK)
                    .status(UserStatus.ACTIVE)
                    .createdAt(NOW)
                    .build();
        }

        @Test
        @DisplayName("성공: 사번으로 사용자를 찾아 상세 응답으로 변환한다")
        void 상세_조회_성공() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.of(savedUser()));

            AdminUserDetailResponse response = adminUserService.getUser(EMPLOYEE_NUMBER);

            assertThat(response.employeeNumber()).isEqualTo(EMPLOYEE_NUMBER);
            assertThat(response.email()).isEqualTo("br001@hyundaiparts.com");
            assertThat(response.role()).isEqualTo(Role.BRANCH_MANAGER);
            assertThat(response.tenancyType()).isEqualTo(TenancyType.BRANCH);
            assertThat(response.tenancyCode()).isEqualTo("WH-BR-001");
            assertThat(response.workContext()).isEqualTo(WorkContext.DESK);
            assertThat(response.status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(response.createdAt()).isEqualTo(NOW);
            assertThat(response.updatedAt()).isEqualTo(NOW);
            assertThat(response.lastLoginAt()).isNull();
            assertThat(response.passwordChangedAt()).isNull();
        }

        @Test
        @DisplayName("실패: 사번에 해당하는 사용자가 없으면 USER_NOT_FOUND")
        void 사용자가_없는_경우() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.getUser(EMPLOYEE_NUMBER))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("updateUser")
    class UpdateUser {

        private static final String EMPLOYEE_NUMBER = "BR001";
        private static final OffsetDateTime CREATED_AT = NOW.minusMonths(3);

        // 수정 전 사용자: 서울 강남지점 직원
        private User branchStaff() {
            return User.builder()
                    .employeeNumber(EMPLOYEE_NUMBER)
                    .name("김지점")
                    .email("br001@hyundaiparts.com")
                    .encodedPassword("encoded")
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-001")
                    .tenancyName("서울 강남지점")
                    .role(Role.BRANCH_STAFF)
                    .position("주임")
                    .workContext(WorkContext.DESK)
                    .status(UserStatus.ACTIVE)
                    .createdAt(CREATED_AT)
                    .build();
        }

        private AdminUserUpdateRequest request(String email, Role role, String tenancyCode, String tenancyName) {
            return new AdminUserUpdateRequest(
                    "김지점", email, role, "점장", tenancyCode, tenancyName, WorkContext.MOBILE);
        }

        @Test
        @DisplayName("성공: 다른 지점의 점장으로 바꾸면 역할·소속·근무 환경·수정 시각이 바뀐다")
        void 지점_이동_성공() {
            givenBranch("WH-BR-002", "서울 서초지점");
            User user = branchStaff();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));
            given(userRepository.existsByEmail("new@hyundaiparts.com")).willReturn(false);

            AdminUserDetailResponse response = adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("NEW@HyundaiParts.com", Role.BRANCH_MANAGER, "WH-BR-002", "잘못된 이름"));

            assertThat(user.getEmail()).isEqualTo("new@hyundaiparts.com");          // 소문자
            assertThat(user.getRole()).isEqualTo(Role.BRANCH_MANAGER);
            assertThat(user.getTenancyType()).isEqualTo(TenancyType.BRANCH);
            assertThat(user.getTenancyCode()).isEqualTo("WH-BR-002");
            assertThat(user.getTenancyName()).isEqualTo("서울 서초지점");            // Inventory 이름
            assertThat(user.getPosition()).isEqualTo("점장");
            assertThat(user.getWorkContext()).isEqualTo(WorkContext.MOBILE);
            assertThat(user.getCreatedAt()).isEqualTo(CREATED_AT);                  // 생성 시각은 그대로
            assertThat(user.getUpdatedAt()).isEqualTo(NOW);
            assertThat(response.tenancyCode()).isEqualTo("WH-BR-002");
        }

        @Test
        @DisplayName("성공: 본사 역할로 바꾸면 tenancyType은 HQ, tenancyName은 보낸 값과 상관없이 HQ로 저장된다")
        void 본사_이동_성공() {
            User user = branchStaff();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("br001@hyundaiparts.com", Role.HQ_STAFF, "HQ", "본사"));

            assertThat(user.getRole()).isEqualTo(Role.HQ_STAFF);
            assertThat(user.getTenancyType()).isEqualTo(TenancyType.HQ);
            assertThat(user.getTenancyCode()).isEqualTo("HQ");
            assertThat(user.getTenancyName()).isEqualTo("HQ");
        }

        @Test
        @DisplayName("성공: 이메일을 그대로 보내면(대소문자만 달라도) 중복 검사를 하지 않는다")
        void 이메일_유지() {
            User user = branchStaff();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("BR001@HyundaiParts.com", Role.BRANCH_STAFF, "WH-BR-001", "서울 강남지점"));

            verify(userRepository, never()).existsByEmail(any());
            assertThat(user.getEmail()).isEqualTo("br001@hyundaiparts.com");
        }

        @Test
        @DisplayName("실패: 다른 사용자가 쓰는 이메일이면 DUPLICATE_EMAIL, 정보는 바뀌지 않는다")
        void 이메일_중복() {
            User user = branchStaff();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));
            given(userRepository.existsByEmail("hq001@hyundaiparts.com")).willReturn(true);

            assertThatThrownBy(() -> adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("hq001@hyundaiparts.com", Role.BRANCH_STAFF, "WH-BR-001", "서울 강남지점")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.DUPLICATE_EMAIL);

            assertThat(user.getEmail()).isEqualTo("br001@hyundaiparts.com");
            assertThat(user.getUpdatedAt()).isEqualTo(CREATED_AT);
        }

        @Test
        @DisplayName("실패: ADMIN 역할로 바꾸려 하면 FORBIDDEN, 사용자를 조회하지 않는다")
        void ADMIN_역할로_변경() {
            assertThatThrownBy(() -> adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("br001@hyundaiparts.com", Role.ADMIN, "HQ", "HQ")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(CommonErrorCode.FORBIDDEN);

            verify(userRepository, never()).findByEmployeeNumber(any());
        }

        @Test
        @DisplayName("실패: 수정 대상이 ADMIN 계정이면 ADMIN_NOT_MODIFIABLE")
        void ADMIN_계정_수정() {
            User admin = User.builder()
                    .employeeNumber("ADMIN")
                    .name("관리자")
                    .encodedPassword("encoded")
                    .tenancyType(TenancyType.HQ)
                    .tenancyCode("HQ")
                    .tenancyName("HQ")
                    .role(Role.ADMIN)
                    .status(UserStatus.ACTIVE)
                    .createdAt(CREATED_AT)
                    .build();
            given(userRepository.findByEmployeeNumber("ADMIN")).willReturn(Optional.of(admin));

            assertThatThrownBy(() -> adminUserService.updateUser("ADMIN",
                    request("admin@hyundaiparts.com", Role.HQ_STAFF, "HQ", "HQ")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ADMIN_NOT_MODIFIABLE);

            assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        }

        @Test
        @DisplayName("실패: 지점 역할에 HQ 코드를 주면 ROLE_TENANCY_MISMATCH")
        void 지점_역할에_HQ_코드() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(branchStaff()));

            assertThatThrownBy(() -> adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("br001@hyundaiparts.com", Role.BRANCH_STAFF, "HQ", "HQ")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ROLE_TENANCY_MISMATCH);
        }

        @Test
        @DisplayName("실패: 본사 역할에 창고 코드(WH-HQ-001)를 주면 ROLE_TENANCY_MISMATCH")
        void 본사_역할에_창고_코드() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(branchStaff()));

            assertThatThrownBy(() -> adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("br001@hyundaiparts.com", Role.HQ_STAFF, "WH-HQ-001", "서울 창고")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ROLE_TENANCY_MISMATCH);
        }

        @Test
        @DisplayName("실패: 없는 사번이면 USER_NOT_FOUND")
        void 사용자가_없는_경우() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("br001@hyundaiparts.com", Role.BRANCH_STAFF, "WH-BR-001", "서울 강남지점")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND);
        }

        @Test
        @DisplayName("성공: 역할·소속이 바뀌면 refresh 토큰을 모두 폐기한다")
        void 권한_변경시_토큰_폐기() {
            givenBranch("WH-BR-002", "서울 서초지점");
            User user = branchStaff();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("br001@hyundaiparts.com", Role.BRANCH_MANAGER, "WH-BR-002", "서울 서초지점"));

            verify(refreshTokenRepository).deleteAll(EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("성공: 역할·소속·근무 환경이 그대로면 refresh 토큰을 유지한다")
        void 권한_유지시_토큰_유지() {
            User user = branchStaff();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.updateUser(EMPLOYEE_NUMBER, new AdminUserUpdateRequest(
                    "새이름", user.getEmail(), user.getRole(), "점장",
                    user.getTenancyCode(), user.getTenancyName(), user.getWorkContext()));

            verify(refreshTokenRepository, never()).deleteAll(any());
            verifyNoInteractions(warehouseClient);
        }

        @Test
        @DisplayName("실패: 폐점한 지점으로 옮기면 INACTIVE_BRANCH, 소속은 바뀌지 않는다")
        void 폐점한_지점으로_이동() {
            User user = branchStaff();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));
            given(warehouseClient.find("WH-BR-002")).willReturn(Optional.of(
                    new WarehouseInfo("WH-BR-002", "서울 서초지점", "BRANCH", false)));

            assertThatThrownBy(() -> adminUserService.updateUser(EMPLOYEE_NUMBER,
                    request("br001@hyundaiparts.com", Role.BRANCH_STAFF, "WH-BR-002", "서울 서초지점")))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.INACTIVE_BRANCH);

            assertThat(user.getTenancyCode()).isEqualTo("WH-BR-001");
        }
    }

    @Nested
    @DisplayName("changeUserActive")
    class ChangeUserActive {

        private static final String EMPLOYEE_NUMBER = "BR001";
        private static final OffsetDateTime CREATED_AT = NOW.minusMonths(3);

        private User user(UserStatus status) {
            return User.builder()
                    .employeeNumber(EMPLOYEE_NUMBER)
                    .name("김지점")
                    .email("br001@hyundaiparts.com")
                    .encodedPassword("encoded")
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-001")
                    .tenancyName("서울 강남지점")
                    .role(Role.BRANCH_STAFF)
                    .workContext(WorkContext.DESK)
                    .status(status)
                    .createdAt(CREATED_AT)
                    .build();
        }

        // 비밀번호를 바꾼 적이 있는 사용자
        private User userWithPasswordChanged(UserStatus status) {
            User user = user(UserStatus.PENDING);
            user.changePassword("newEncoded", CREATED_AT.plusDays(1));   // passwordChangedAt 설정, ACTIVE로 전환
            if (status == UserStatus.SUSPENDED) {
                user.suspend(CREATED_AT.plusDays(2));
            }
            return user;
        }

        private AdminChangeUserActiveRequest request(UserStatus status) {
            return new AdminChangeUserActiveRequest(status);
        }

        @Test
        @DisplayName("성공: 정지하면 SUSPENDED가 되고, 수정 시각이 바뀌고, refresh 토큰을 모두 폐기한다")
        void 정지_성공() {
            User user = userWithPasswordChanged(UserStatus.ACTIVE);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            AdminUserDetailResponse response =
                    adminUserService.changeUserActive(EMPLOYEE_NUMBER, request(UserStatus.SUSPENDED));

            assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
            assertThat(user.getUpdatedAt()).isEqualTo(NOW);
            assertThat(response.status()).isEqualTo(UserStatus.SUSPENDED);
            verify(refreshTokenRepository).deleteAll(EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("성공: 비밀번호를 바꾼 적이 있는 사용자의 정지를 풀면 ACTIVE가 된다")
        void 정지_해제_ACTIVE() {
            User user = userWithPasswordChanged(UserStatus.SUSPENDED);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.changeUserActive(EMPLOYEE_NUMBER, request(UserStatus.ACTIVE));

            assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(user.getUpdatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("성공: 임시 비밀번호를 바꾸지 않은 사용자의 정지를 풀면 PENDING으로 돌아간다")
        void 정지_해제_PENDING() {
            User user = user(UserStatus.SUSPENDED);   // passwordChangedAt 없음
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.changeUserActive(EMPLOYEE_NUMBER, request(UserStatus.ACTIVE));

            assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING);
            assertThat(user.isPasswordChangeRequired()).isTrue();
        }

        @Test
        @DisplayName("성공: PENDING 사용자에게 ACTIVE를 보내도 비밀번호 변경 없이 ACTIVE가 되지 않는다")
        void PENDING_사용자_우회_방지() {
            User user = user(UserStatus.PENDING);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.changeUserActive(EMPLOYEE_NUMBER, request(UserStatus.ACTIVE));

            assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING);
        }

        @Test
        @DisplayName("성공: 이미 정지된 사용자를 다시 정지해도 에러 없이 SUSPENDED로 유지된다")
        void 정지_멱등() {
            User user = user(UserStatus.SUSPENDED);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.changeUserActive(EMPLOYEE_NUMBER, request(UserStatus.SUSPENDED));

            assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        }

        @Test
        @DisplayName("실패: PENDING을 요청하면 VALIDATION_ERROR, 사용자를 조회하지 않는다")
        void PENDING_요청() {
            assertThatThrownBy(() -> adminUserService.changeUserActive(EMPLOYEE_NUMBER, request(UserStatus.PENDING)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(CommonErrorCode.VALIDATION_ERROR);

            verify(userRepository, never()).findByEmployeeNumber(any());
            verify(refreshTokenRepository, never()).deleteAll(any());
        }

        @Test
        @DisplayName("실패: 대상이 ADMIN 계정이면 ADMIN_NOT_MODIFIABLE, 토큰을 폐기하지 않는다")
        void ADMIN_계정() {
            User admin = User.builder()
                    .employeeNumber("ADMIN")
                    .name("관리자")
                    .encodedPassword("encoded")
                    .tenancyType(TenancyType.HQ)
                    .tenancyCode("HQ")
                    .tenancyName("HQ")
                    .role(Role.ADMIN)
                    .status(UserStatus.ACTIVE)
                    .createdAt(CREATED_AT)
                    .build();
            given(userRepository.findByEmployeeNumber("ADMIN")).willReturn(Optional.of(admin));

            assertThatThrownBy(() -> adminUserService.changeUserActive("ADMIN", request(UserStatus.SUSPENDED)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ADMIN_NOT_MODIFIABLE);

            assertThat(admin.getStatus()).isEqualTo(UserStatus.ACTIVE);
            verify(refreshTokenRepository, never()).deleteAll(any());
        }

        @Test
        @DisplayName("실패: 없는 사번이면 USER_NOT_FOUND")
        void 사용자가_없는_경우() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.changeUserActive(EMPLOYEE_NUMBER, request(UserStatus.SUSPENDED)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("resetUserPassword")
    class ResetUserPassword {

        private static final String EMPLOYEE_NUMBER = "BR001";
        private static final OffsetDateTime CREATED_AT = NOW.minusMonths(3);

        private User user(UserStatus status) {
            return User.builder()
                    .employeeNumber(EMPLOYEE_NUMBER)
                    .name("김지점")
                    .email("br001@hyundaiparts.com")
                    .encodedPassword(passwordEncoder.encode("oldPassword1"))
                    .tenancyType(TenancyType.BRANCH)
                    .tenancyCode("WH-BR-001")
                    .tenancyName("서울 강남지점")
                    .role(Role.BRANCH_STAFF)
                    .workContext(WorkContext.DESK)
                    .status(status)
                    .createdAt(CREATED_AT)
                    .build();
        }

        // 비밀번호를 직접 바꾼 적이 있는 ACTIVE 사용자
        private User activeUser() {
            User user = user(UserStatus.PENDING);
            user.changePassword(passwordEncoder.encode("myPassword1"), CREATED_AT.plusDays(1));
            return user;
        }

        @Test
        @DisplayName("성공: 임시 비밀번호로 바뀌고, PENDING이 되며, refresh 토큰을 모두 폐기한다")
        void 재발급_성공() {
            User user = activeUser();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            AdminResetUserPasswordResponse response = adminUserService.resetUserPassword(EMPLOYEE_NUMBER);

            String temporaryPassword = response.temporaryPassword();
            assertThat(temporaryPassword).hasSize(8);
            assertThat(user.getPassword()).isNotEqualTo(temporaryPassword);                       // 평문 저장 금지
            assertThat(passwordEncoder.matches(temporaryPassword, user.getPassword())).isTrue();  // 임시 비밀번호로 로그인 가능
            assertThat(passwordEncoder.matches("myPassword1", user.getPassword())).isFalse();     // 이전 비밀번호는 무효

            assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING);
            assertThat(user.isPasswordChangeRequired()).isTrue();
            assertThat(user.getPasswordChangedAt()).isNull();
            assertThat(user.getUpdatedAt()).isEqualTo(NOW);
            verify(refreshTokenRepository).deleteAll(EMPLOYEE_NUMBER);
        }

        @Test
        @DisplayName("성공: 재발급 후 정지했다가 풀어도 PENDING으로 돌아가 비밀번호 변경을 건너뛸 수 없다")
        void 재발급_후_정지_해제() {
            User user = activeUser();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            adminUserService.resetUserPassword(EMPLOYEE_NUMBER);
            user.suspend(NOW.plusHours(1));
            user.activate(NOW.plusHours(2));

            assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING);
        }

        @Test
        @DisplayName("성공: PENDING 사용자에게 재발급하면 새 임시 비밀번호로 바뀌고 PENDING이 유지된다")
        void PENDING_사용자_재발급() {
            User user = user(UserStatus.PENDING);
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            AdminResetUserPasswordResponse response = adminUserService.resetUserPassword(EMPLOYEE_NUMBER);

            assertThat(passwordEncoder.matches(response.temporaryPassword(), user.getPassword())).isTrue();
            assertThat(passwordEncoder.matches("oldPassword1", user.getPassword())).isFalse();
            assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING);
        }

        @Test
        @DisplayName("실패: 정지된 사용자면 SUSPENDED_USER_PASSWORD_RESET, 비밀번호와 상태가 바뀌지 않는다")
        void 정지된_사용자() {
            User user = user(UserStatus.SUSPENDED);
            String before = user.getPassword();
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.of(user));

            assertThatThrownBy(() -> adminUserService.resetUserPassword(EMPLOYEE_NUMBER))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.SUSPENDED_USER_PASSWORD_RESET);

            assertThat(user.getPassword()).isEqualTo(before);
            assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);   // 정지가 풀리지 않음
            verify(refreshTokenRepository, never()).deleteAll(any());
        }

        @Test
        @DisplayName("실패: 대상이 ADMIN 계정이면 ADMIN_NOT_MODIFIABLE")
        void ADMIN_계정() {
            User admin = User.builder()
                    .employeeNumber("ADMIN")
                    .name("관리자")
                    .encodedPassword("encoded")
                    .tenancyType(TenancyType.HQ)
                    .tenancyCode("HQ")
                    .tenancyName("HQ")
                    .role(Role.ADMIN)
                    .status(UserStatus.ACTIVE)
                    .createdAt(CREATED_AT)
                    .build();
            given(userRepository.findByEmployeeNumber("ADMIN")).willReturn(Optional.of(admin));

            assertThatThrownBy(() -> adminUserService.resetUserPassword("ADMIN"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ADMIN_NOT_MODIFIABLE);

            assertThat(admin.getPassword()).isEqualTo("encoded");
            verify(refreshTokenRepository, never()).deleteAll(any());
        }

        @Test
        @DisplayName("실패: 없는 사번이면 USER_NOT_FOUND")
        void 사용자가_없는_경우() {
            given(userRepository.findByEmployeeNumber(EMPLOYEE_NUMBER)).willReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.resetUserPassword(EMPLOYEE_NUMBER))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND);
        }
    }
}