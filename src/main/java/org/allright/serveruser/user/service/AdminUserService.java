package org.allright.serveruser.user.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.auth.repository.RefreshTokenRepository;
import org.allright.serveruser.global.dto.PageResponse;
import org.allright.serveruser.user.client.WarehouseClient;
import org.allright.serveruser.user.client.WarehouseInfo;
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
import org.allright.serveruser.global.exception.ErrorResponse;
import org.allright.serveruser.user.repository.UserRepository;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;
import org.allright.serveruser.user.repository.UserSpecs;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    // 비밀번호 생성 시 헷갈리는 글자는 제외함: [ (0, O, o), (1, l, I) ]
    private static final String PASSWORD_CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    private static final int TEMP_PASSWORD_LENGTH = 8;

    // SecureRandom: 무작위 숫자를 만드는 클래스
    //      Random 클래스도 존재하나, Random은 몇 개의 결과를 보면 다음 값을 계산할 수가 있으므로
    //      보안에는 적합하지 않다.
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("employeeNumber", "name", "role", "status", "createdAt", "lastLoginAt");

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    private final WarehouseClient warehouseClient;

    @Transactional
    public CreateUserResponse createUser(CreateUserRequest req) {

        // 어드민 직급은 생성 불가
        if (req.role() == Role.ADMIN) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        // Role과 Tenancy가 일치하는지 검증
        TenancyType tenancyType = req.role().getTenancyType();
        validateTenancy(req, tenancyType);

        // EmployeeNumber 중복 검증
        String employeeNumber = req.employeeNumber().trim();
        if (userRepository.existsByEmployeeNumber(employeeNumber)) {
            throw new BusinessException(UserErrorCode.DUPLICATE_EMPLOYEE_NUMBER);
        }

        // email 중복 검증
        String email = req.email().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(UserErrorCode.DUPLICATE_EMAIL);
        }

        String tenancyName = tenancyType == TenancyType.HQ
                ? "HQ"
                : requireActiveBranchName(req.tenancyCode());

        String temporaryPassword = generateTemporaryPassword();

        User user = User.builder()
                .employeeNumber(employeeNumber)
                .name(req.name())
                .email(email)
                .encodedPassword(passwordEncoder.encode(temporaryPassword))
                .tenancyType(tenancyType)
                .tenancyCode(req.tenancyCode())
                .tenancyName(tenancyName)
                .role(req.role())
                .position(req.position())
                .workContext(req.workContext())
                .status(UserStatus.PENDING)
                .createdAt(OffsetDateTime.now(clock))
                .build()
                ;

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            log.info("사용자 등록 unique 제약 위반 employeeNumber={}", employeeNumber);

            String message = e.getMostSpecificCause().getMessage();
            if (message != null && message.contains("uk_users_email")) {
                throw new BusinessException(UserErrorCode.DUPLICATE_EMAIL, e);
            }
            throw new BusinessException(UserErrorCode.DUPLICATE_EMPLOYEE_NUMBER, e);
        }

        log.info("사용자 등록 employeeNumber={} role={}", user.getEmployeeNumber(), user.getRole());

        return CreateUserResponse.of(user, temporaryPassword);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummaryResponse> getUsers(
            AdminUserSearchRequest searchRequest,
            Pageable pageable
    ) {
        validateSort(pageable.getSort());

        // 매번 검색할 때마다 같은 우선순위에 대해 결과가 달라질 수 있다.
        // 때문에 사번을 추가적으로 덧붙여 순서를 지정한다.
        Sort sort = pageable.getSort();
        if (sort.getOrderFor("employeeNumber") == null) {
            sort = sort.and(Sort.by("employeeNumber"));
        }

        // 사번이 추가로 등록된 새 정렬을 만든다.
        Pageable stablePageable = PageRequest.of(
                pageable.getPageNumber(),   // 클라이언트가 요청한 페이지 번호
                pageable.getPageSize(),     // 클라이언트가 요청한 페이지 크기
                sort                        // 사번이 덧붙여진 새 정렬
        );

        Page<AdminUserSummaryResponse> users = userRepository
                .findAll(UserSpecs.search(searchRequest), stablePageable)
                .map(AdminUserSummaryResponse::from);

        return PageResponse.from(users);
    }

    @Transactional(readOnly = true)
    public AdminUserDetailResponse getUser(String employeeNumber) {
        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        return AdminUserDetailResponse.from(user);
    }


    @Transactional
    public AdminUserDetailResponse updateUser(String employeeNumber, AdminUserUpdateRequest req) {

        // 어드민 직급으로는 수정 불가
        if (req.role() == Role.ADMIN) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        // 관리자 권한을 잃는 것을 막기 위해, 어드민 계정은 수정 대상이 될 수 없다.
        requireNotAdminTarget(user.getRole());

        // 이메일을 변경하지 않았을 때도 함께 고려
        String email = req.email().toLowerCase();
        if (!email.equals(user.getEmail()) && userRepository.existsByEmail(email)) {
            throw new BusinessException(UserErrorCode.DUPLICATE_EMAIL);
        }

        if (!req.role().isCompatibleWith(req.tenancyCode())) {
            throw new BusinessException(UserErrorCode.ROLE_TENANCY_MISMATCH);
        }

        String tenancyName;
        if (req.role().getTenancyType() == TenancyType.HQ) {
            tenancyName = "HQ";
        } else if (user.getTenancyCode().equals(req.tenancyCode())) {
            tenancyName = user.getTenancyName();
        } else {
            tenancyName = requireActiveBranchName(req.tenancyCode());
        }

        // 토큰에 담긴 값이 바뀌는지 수정 전에 확인한다. (role, tenancyCode, workContext)
        boolean tokenClaimsChanged = user.getRole() != req.role()
                || !user.getTenancyCode().equals(req.tenancyCode())
                || user.getWorkContext() != req.workContext();

        user.update(req.name(), email, req.role(), req.position(), req.tenancyCode(),
                tenancyName, req.workContext(), OffsetDateTime.now(clock));

        // user.update() 만으로도 저장은 수행되겠지만, 대신 메서드가 끝나고 수행된다.
        // 동시성 문제로 문제가 생긴다면 바로 예외가 잡히도록 .flush()를 명시적으로 붙여준다.
        try {
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(UserErrorCode.DUPLICATE_EMAIL);
        }

        // 역할이나 소속이 바뀌면 refresh 토큰을 모두 삭제해, 재로그인 시 새 권한이 적용되도록 한다.
        // 이미 발급된 액세스 토큰은 만료까지 이전 권한이 유지된다.
        if (tokenClaimsChanged) {
            refreshTokenRepository.deleteAll(user.getEmployeeNumber());
            log.info("사용자 권한 변경으로 refresh 토큰 폐기 employeeNumber={}", user.getEmployeeNumber());
        }

        return AdminUserDetailResponse.from(user);
    }

    @Transactional
    public AdminUserDetailResponse changeUserActive(String employeeNumber,
                                                    AdminChangeUserActiveRequest req) {

        // 상태 변경에 PENDING은 고려하지 않는다.
        if (req.status() == UserStatus.PENDING) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation(
                            "status", "ACTIVE 또는 SUSPENDED만 지정할 수 있습니다.")
            ));
        }

        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        // 어드민 계정은 상태 변경 불가
        requireNotAdminTarget(user.getRole());

        // 따로 저장하지 않아도 Dirty Checking이 인식된다.
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (req.status() == UserStatus.SUSPENDED) {
            user.suspend(now);
        } else {
            user.activate(now);
        }

        // 어느 상태로 변경되든 리프레시 토큰 폐기
        refreshTokenRepository.deleteAll(user.getEmployeeNumber());
        log.info("사용자 활성 상태 변경으로 refresh 토큰 폐기 employeeNumber={} status={}",
                user.getEmployeeNumber(), user.getStatus());

        return AdminUserDetailResponse.from(user);
    }

    @Transactional
    public AdminResetUserPasswordResponse resetUserPassword(String employeeNumber) {

        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        // 어드민은 비밀번호 리셋 불가
        requireNotAdminTarget(user.getRole());

        // 정지된 사용자는 비밀번호 리셋 불가
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new BusinessException(UserErrorCode.SUSPENDED_USER_PASSWORD_RESET);
        }

        String temporaryPassword = generateTemporaryPassword();
        user.resetPassword(
                passwordEncoder.encode(temporaryPassword),
                OffsetDateTime.now(clock)
        );

        refreshTokenRepository.deleteAll(employeeNumber);

        log.info("임시 비밀번호 재발급 employeeNumber={}", employeeNumber);
        return AdminResetUserPasswordResponse.from(temporaryPassword);

    }

    private void validateTenancy(CreateUserRequest req, TenancyType tenancyType) {

        // tenancyType은 HQ인데 tenancyCode는 HQ가 아닌 경우
        if (tenancyType == TenancyType.HQ && !"HQ".equals(req.tenancyCode())) {
            throw new BusinessException(UserErrorCode.ROLE_TENANCY_MISMATCH);
        }

        // tenancyType은 BRANCH인데 tenancyCode는 HQ인 경우
        if (tenancyType == TenancyType.BRANCH && "HQ".equals(req.tenancyCode())) {
            throw new BusinessException(UserErrorCode.ROLE_TENANCY_MISMATCH);
        }

        // tenancyType이 BRANCH인데 tenancyName이 비어있는 경우
        //      StringUtils.hasText(): 공백 아닌 글자가 하나라도 있으면 true
        //      StringUtils.hasLength(): 길이가 1 이상이면 true
        if (tenancyType == TenancyType.BRANCH && !StringUtils.hasText(req.tenancyName())) {
            throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                    new ErrorResponse.FieldViolation(
                            "tenancyName", "지점 사용자는 지점 이름이 필수입니다.")));
        }
    }

    // 현재 방식은 "숫자가 최소 하나 포함"과 같은 규칙이 보장되지 않고, 특수문자도 없다.
    private String generateTemporaryPassword() {
        StringBuilder sb = new StringBuilder(TEMP_PASSWORD_LENGTH);
        for (int i = 0; i < TEMP_PASSWORD_LENGTH; i++) {
            int idx = RANDOM.nextInt(PASSWORD_CHARS.length());      // 0~55 무작위 숫자
            sb.append(PASSWORD_CHARS.charAt(idx));
        }

        return sb.toString();
    }

    private void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new BusinessException(CommonErrorCode.VALIDATION_ERROR, List.of(
                        new ErrorResponse.FieldViolation(
                                "sort", "정렬할 수 없는 항목입니다: " + order.getProperty()
                        )
                ));
            }
        }
    }

    private void requireNotAdminTarget(Role role) {
        if (role == Role.ADMIN) {
            throw new BusinessException(UserErrorCode.ADMIN_NOT_MODIFIABLE);
        }
    }

    private String requireActiveBranchName(String tenancyCode) {
        WarehouseInfo branch = warehouseClient.find(tenancyCode)
                .orElseThrow(() -> new BusinessException(UserErrorCode.BRANCH_NOT_FOUND));

        if (!branch.isBranch()) {
            throw new BusinessException(UserErrorCode.NOT_BRANCH);
        }
        if (!branch.active()) {
            throw new BusinessException(UserErrorCode.INACTIVE_BRANCH);
        }

        return branch.name();
    }
}
