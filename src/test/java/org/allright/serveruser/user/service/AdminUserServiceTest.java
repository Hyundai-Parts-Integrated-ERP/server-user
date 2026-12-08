package org.allright.serveruser.user.service;

import org.allright.serveruser.global.dto.PageResponse;
import org.allright.serveruser.user.domain.*;
import org.allright.serveruser.user.dto.*;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;


@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    // 테스트 시각 고정: 2026-12-04 18:00 (KST)
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T09:00:00Z"),
            ZoneId.of("Asia/Seoul"));
    private static final OffsetDateTime NOW = OffsetDateTime.now(CLOCK);

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AdminUserService adminUserService;

    @BeforeEach
    void setUp() {
        adminUserService = new AdminUserService(userRepository, passwordEncoder, CLOCK);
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


    @Nested
    @DisplayName("createUser")
    class CreateUser {

        @Test
        @DisplayName("성공: PENDING 상태로 저장되고 암호화된 임시 비밀번호를 반환한다.")
        void 사용자_등록_성공() {
            CreateUserResponse response = adminUserService.createUser(branchStaffRequest());

            // ArgumentCaptor: 객체를 만들어 repo.save()에 넘기기만 한다.
            //      repo가 가짜라서 저장된 걸 다시 꺼내볼 수가 없었는데, save에 넘어간 객체를 꺼낼 수 있다.
            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(captor.capture());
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

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("실패: 본사 역할인데 소속 코드가 HQ가 아닐 경우 - ROLE_TENANCY_MISMATCH")
        void 본사_역할인데_소속코드가_NOT_HQ() {
            CreateUserRequest req = request(Role.HQ_STAFF, "WH-BR-001", null);

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ROLE_TENANCY_MISMATCH);

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("실패: 지점 역할인데 소속 코드가 HQ일 경우 - ROLE_TENANCY_MISMATCH")
        void 지점_역할인데_소속코드가_HQ() {
            CreateUserRequest req = request(Role.BRANCH_STAFF, "HQ", "서울 강남지점");

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(UserErrorCode.ROLE_TENANCY_MISMATCH);

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("실패: 지점 역할인데 지점 이름이 없는 경우 - VALIDATION_ERROR")
        void 지점_역할인데_지점_이름이_없는_경우() {
            CreateUserRequest req = request(Role.BRANCH_MANAGER, "WH-BR-001", null);

            assertThatThrownBy(() -> adminUserService.createUser(req))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(CommonErrorCode.VALIDATION_ERROR);

            verify(userRepository, never()).save(any());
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
            verify(userRepository, never()).save(any());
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

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("성공: 본사 사용자는 소속 이름이 HQ로 저장된다.")
        void 본사_사용자는_소속이_HQ() {
            CreateUserRequest req = request(Role.HQ_STAFF, "HQ", "본사");

            adminUserService.createUser(req);

            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(captor.capture());
            User saved = captor.getValue();

            assertThat(saved.getRole()).isEqualTo(Role.HQ_STAFF);
            assertThat(saved.getTenancyCode()).isEqualTo("HQ");
            assertThat(saved.getTenancyName()).isEqualTo("HQ");
        }

        @Test
        @DisplayName("성공: 사번에 공백이 있다면 제거하고, 이메일에 대문자가 있어도 소문자로 저장된다.")
        void 사번_공백_제거와_이메일은_소문자_저장() {
            CreateUserRequest req = new CreateUserRequest(
                    " BR010 ", "김지점", " BR010@HyundaiParts.COM",
                    Role.BRANCH_STAFF, "WH-BR-001", "서울 강남지점", "주임",
                    null
            );

            adminUserService.createUser(req);

            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(captor.capture());
            User saved = captor.getValue();

            assertThat(saved.getEmployeeNumber()).isEqualTo("BR010");
            assertThat(saved.getEmail()).isEqualTo("br010@hyundaiparts.com");

            verify(userRepository).existsByEmployeeNumber("BR010");
            verify(userRepository).existsByEmail("br010@hyundaiparts.com");
        }

        @Test
        @DisplayName("성공: 임시 비밀번호는 매번 다르게 발급된다.")
        void 임시_비밀번호는_매번_다르다() {
            CreateUserResponse req1 = adminUserService.createUser(branchStaffRequest());
            CreateUserResponse req2 = adminUserService.createUser(branchStaffRequest());

            assertThat(req1.temporaryPassword()).isNotEqualTo(req2.temporaryPassword());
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
}