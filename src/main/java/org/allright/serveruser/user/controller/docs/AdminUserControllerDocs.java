package org.allright.serveruser.user.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.allright.serveruser.global.dto.PageResponse;
import org.allright.serveruser.global.exception.ErrorResponse;
import org.allright.serveruser.user.dto.request.AdminChangeUserActiveRequest;
import org.allright.serveruser.user.dto.request.AdminUserSearchRequest;
import org.allright.serveruser.user.dto.request.AdminUserUpdateRequest;
import org.allright.serveruser.user.dto.request.CreateUserRequest;
import org.allright.serveruser.user.dto.response.AdminResetUserPasswordResponse;
import org.allright.serveruser.user.dto.response.AdminUserDetailResponse;
import org.allright.serveruser.user.dto.response.AdminUserSummaryResponse;
import org.allright.serveruser.user.dto.response.CreateUserResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;

@Tag(name = "Admin User", description = "어드민 전용 사용자 관리")
public interface AdminUserControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "사용자 등록",
            description = """
                    어드민이 사용자를 등록하고 임시 비밀번호를 발급함
                    - `ADMIN` 역할만 호출할 수 있으며, `ADMIN` 역할의 사용자는 등록할 수 없음
                    - 소속 유형(`tenancyType`)은 `role`로 결정되므로 요청에 보내지 않음
                      - 본사 역할(`HQ_MANAGER`, `HQ_STAFF`): `tenancyCode`는 `HQ`여야 하며 `tenancyName`은 무시되고 `HQ`로 저장됨
                      - 지점 역할(`BRANCH_MANAGER`, `BRANCH_STAFF`): `tenancyCode`는 Inventory에 등록된 영업 중인 지점 코드여야 함
                        - `tenancyName`은 필수지만, 보낸 값 대신 Inventory에 등록된 이름으로 저장됨
                    - 사번은 앞뒤 공백을 제거하고, 이메일은 앞뒤 공백 제거 후 소문자로 저장함
                    - 등록된 사용자는 `PENDING` 상태이며, 첫 로그인 후 비밀번호를 변경하면 `ACTIVE`가 됨
                    - 응답의 `temporaryPassword`는 이때 한 번만 확인할 수 있으므로 사용자에게 바로 전달해야 함
                    - 액세스 토큰 검증은 Gateway에서 처리하며, 역할은 Gateway가 `X-User-Role` 헤더로 전달함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "등록 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = CreateUserResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 비어 있거나, 길이·이메일 형식이 맞지 않거나, 지점 역할인데 `tenancyName`이 없거나, JSON 형식이 잘못된 경우 (`role`·`workContext`에 없는 값을 보낸 경우 포함)
                            - `ROLE_TENANCY_MISMATCH`: 본사 역할인데 `tenancyCode`가 `HQ`가 아니거나, 지점 역할인데 `tenancyCode`가 `HQ`인 경우
                            - `NOT_BRANCH`: 지점 역할인데 `tenancyCode`가 본사 창고 코드인 경우
                            - `INACTIVE_BRANCH`: 폐점한 지점인 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "email", "reason": "올바른 형식의 이메일 주소여야 합니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "VALIDATION_ERROR (지점 이름 누락)", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "tenancyName", "reason": "지점 사용자는 지점 이름이 필수입니다." }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "ROLE_TENANCY_MISMATCH", value = """
                                            {
                                                "code": "ROLE_TENANCY_MISMATCH",
                                                "message": "역할과 소속이 일치하지 않습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "NOT_BRANCH", value = """
                                        {
                                            "code": "NOT_BRANCH",
                                            "message": "지점 코드가 아닙니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "INACTIVE_BRANCH", value = """
                                        {
                                            "code": "INACTIVE_BRANCH",
                                            "message": "사용되지 않는 지점입니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 요청자가 `ADMIN`이 아니거나, `ADMIN` 역할의 사용자를 등록하려는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                    {
                                        "code": "FORBIDDEN",
                                        "message": "접근 권한이 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `BRANCH_NOT_FOUND`: 지점 코드가 존재하지 않는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "BRANCH_NOT_FOUND", value = """
                                    {
                                        "code": "BRANCH_NOT_FOUND",
                                        "message": "지점을 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `DUPLICATE_EMPLOYEE_NUMBER`: 이미 등록된 사번인 경우
                            - `DUPLICATE_EMAIL`: 이미 등록된 이메일인 경우 (대소문자 구분 없음)
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "DUPLICATE_EMPLOYEE_NUMBER", value = """
                                            {
                                                "code": "DUPLICATE_EMPLOYEE_NUMBER",
                                                "message": "이미 사용중인 사번입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "DUPLICATE_EMAIL", value = """
                                            {
                                                "code": "DUPLICATE_EMAIL",
                                                "message": "이미 존재하는 이메일입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "503",
                    description = "- `UPSTREAM_UNAVAILABLE`: 지점을 확인하는 Inventory 서비스에 연결할 수 없는 경우 (지점 역할을 등록할 때만 발생)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UPSTREAM_UNAVAILABLE", value = """
                                    {
                                        "code": "UPSTREAM_UNAVAILABLE",
                                        "message": "연동 서비스에 일시적으로 연결할 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    CreateUserResponse createUser(CreateUserRequest req);

    @Operation(summary = "사용자 목록 조회",
            description = """
                어드민이 사용자 목록을 검색·필터·페이지 단위로 조회함
                - `ADMIN` 역할만 호출할 수 있음
                - 검색 조건은 모두 선택이며, 값이 있는 조건만 AND로 적용함 (조건이 없으면 전체 조회)
                  - `keyword`: 사번 또는 이름 부분 일치 (대소문자 무시)
                  - `role`, `tenancyType`, `tenancyCode`, `status`: 정확히 일치
                - 페이지: `page`는 0부터 시작, `size` 기본 10, 최대 100 (100을 넘으면 100으로 조정됨)
                - 정렬: 기본 `employeeNumber,asc`
                  - 정렬할 수 있는 항목: `employeeNumber`, `name`, `role`, `status`, `createdAt`, `lastLoginAt`
                  - 예: `sort=createdAt,desc`
                - 액세스 토큰 검증은 Gateway에서 처리하며, 역할은 Gateway가 `X-User-Role` 헤더로 전달함
                """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            examples = @ExampleObject(name = "OK", value = """
                                {
                                    "content": [
                                        {
                                            "employeeNumber": "BR001",
                                            "name": "김지점",
                                            "email": "br001@hyundaiparts.com",
                                            "role": "BRANCH_MANAGER",
                                            "tenancyType": "BRANCH",
                                            "tenancyName": "서울 강남지점",
                                            "tenancyCode": "WH-BR-001",
                                            "position": "지점장",
                                            "workContext": "DESK",
                                            "status": "ACTIVE",
                                            "lastLoginAt": "2026-12-04T09:12:30+09:00",
                                            "createdAt": "2026-01-01T00:00:00+09:00"
                                        }
                                    ],
                                    "page": 0,
                                    "size": 10,
                                    "totalElements": 1,
                                    "totalPages": 1
                                }
                                """))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: 정렬할 수 없는 항목으로 정렬을 요청했거나, `keyword`·`tenancyCode` 길이를 넘었거나, `role`·`tenancyType`·`status`에 없는 값을 보낸 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR (정렬 항목)", value = """
                                {
                                    "code": "VALIDATION_ERROR",
                                    "message": "입력값을 확인해 주세요.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                    "errors": [
                                        { "field": "sort", "reason": "정렬할 수 없는 항목입니다: password" }
                                    ]
                                }
                                """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 요청자가 `ADMIN`이 아닌 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                {
                                    "code": "FORBIDDEN",
                                    "message": "접근 권한이 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    PageResponse<AdminUserSummaryResponse> getUsers(
            @ParameterObject AdminUserSearchRequest searchRequest,
            @ParameterObject Pageable pageable);
    
    @Operation(summary = "사용자 상세 조회",
            description = """
                어드민이 사번으로 사용자 한 명의 상세 정보를 조회함
                - `ADMIN` 역할만 호출할 수 있음
                - 사용자 정보 수정 화면의 초기값으로도 사용함
                - 로그인·비밀번호 변경 이력이 없으면 `lastLoginAt`, `passwordChangedAt`은 `null`
                - 액세스 토큰 검증은 Gateway에서 처리하며, 역할은 Gateway가 `X-User-Role` 헤더로 전달함
                """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = AdminUserDetailResponse.class),
                            examples = @ExampleObject(name = "OK", value = """
                                {
                                    "employeeNumber": "BR001",
                                    "name": "김지점",
                                    "email": "br001@hyundaiparts.com",
                                    "role": "BRANCH_MANAGER",
                                    "tenancyType": "BRANCH",
                                    "tenancyCode": "WH-BR-001",
                                    "tenancyName": "서울 강남지점",
                                    "position": "지점장",
                                    "workContext": "DESK",
                                    "status": "ACTIVE",
                                    "lastLoginAt": "2026-12-04T09:12:30+09:00",
                                    "passwordChangedAt": "2026-01-02T10:00:00+09:00",
                                    "createdAt": "2026-01-01T00:00:00+09:00",
                                    "updatedAt": "2026-01-02T10:00:00+09:00"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 요청자가 `ADMIN`이 아닌 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                {
                                    "code": "FORBIDDEN",
                                    "message": "접근 권한이 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `USER_NOT_FOUND`: 해당 사번의 사용자가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "USER_NOT_FOUND", value = """
                                {
                                    "code": "USER_NOT_FOUND",
                                    "message": "사용자를 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    AdminUserDetailResponse getUser(
            @Parameter(in = ParameterIn.PATH, description = "조회할 사용자의 사번", example = "BR001")
            String employeeNumber);

    @Operation(summary = "사용자 정보 수정",
            description = """
                어드민이 사용자의 기본 정보와 역할·소속을 수정함
                - `ADMIN` 역할만 호출할 수 있음
                - 모든 항목을 함께 보내며, 보낸 값으로 전체를 교체함 (`position`은 비우면 `null`로 저장)
                - 수정할 수 없는 항목: 사번, 상태, 비밀번호 (상태·비밀번호는 별도 API)
                - `ADMIN` 계정은 수정할 수 없고, 다른 사용자를 `ADMIN` 역할로 바꿀 수도 없음
                - 소속 유형(`tenancyType`)은 `role`로 결정되므로 요청에 보내지 않음
                  - 본사 역할(`HQ_MANAGER`, `HQ_STAFF`): `tenancyCode`는 `HQ`여야 하며, `tenancyName`은 무시되고 `HQ`로 저장됨
                  - 지점 역할(`BRANCH_MANAGER`, `BRANCH_STAFF`): `tenancyCode`는 지점 코드(`HQ` 불가)
                    - 소속 지점을 바꾸면 Inventory에서 영업 중인 지점인지 확인하고, `tenancyName`은 보낸 값 대신 Inventory에 등록된 이름으로 저장함
                    - 소속 지점이 그대로면 확인하지 않고 기존 이름을 유지함 (폐점한 지점의 사용자도 수정 가능)
                - `tenancyName`은 저장에 쓰이지 않지만 필수 값이므로 비워 보낼 수 없음
                - 이메일은 앞뒤 공백 제거 후 소문자로 저장하며, 다른 사용자가 쓰는 이메일이면 수정할 수 없음
                - 액세스 토큰 검증은 Gateway에서 처리하며, 역할은 Gateway가 `X-User-Role` 헤더로 전달함
                """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "수정 성공. 수정된 사용자의 상세 정보를 응답함",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = AdminUserDetailResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: 필수 값이 비어 있거나, 길이·이메일 형식이 맞지 않거나, JSON 형식이 잘못된 경우 (`role`·`workContext`에 없는 값을 보낸 경우 포함)
                        - `ROLE_TENANCY_MISMATCH`: 본사 역할인데 `tenancyCode`가 `HQ`가 아니거나, 지점 역할인데 `tenancyCode`가 `HQ`인 경우
                        - `NOT_BRANCH`: 옮기려는 `tenancyCode`가 지점이 아닌 본사 창고 코드인 경우
                        - `INACTIVE_BRANCH`: 폐점한 지점으로 옮기려는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                        {
                                            "code": "VALIDATION_ERROR",
                                            "message": "입력값을 확인해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                            "errors": [
                                                { "field": "tenancyName", "reason": "공백일 수 없습니다" }
                                            ]
                                        }
                                        """),
                                    @ExampleObject(name = "ROLE_TENANCY_MISMATCH", value = """
                                        {
                                            "code": "ROLE_TENANCY_MISMATCH",
                                            "message": "역할과 소속이 일치하지 않습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "NOT_BRANCH", value = """
                                        {
                                            "code": "NOT_BRANCH",
                                            "message": "지점 코드가 아닙니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "INACTIVE_BRANCH", value = """
                                        {
                                            "code": "INACTIVE_BRANCH",
                                            "message": "사용되지 않는 지점입니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "403",
                    description = """
                        - `FORBIDDEN`: 요청자가 `ADMIN`이 아니거나, 사용자를 `ADMIN` 역할로 바꾸려는 경우
                        - `ADMIN_NOT_MODIFIABLE`: 수정 대상이 `ADMIN` 계정인 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "FORBIDDEN", value = """
                                        {
                                            "code": "FORBIDDEN",
                                            "message": "접근 권한이 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "ADMIN_NOT_MODIFIABLE", value = """
                                        {
                                            "code": "ADMIN_NOT_MODIFIABLE",
                                            "message": "관리자 계정은 수정할 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = """
                        - `USER_NOT_FOUND`: 해당 사번의 사용자가 없는 경우
                        - `BRANCH_NOT_FOUND`: 옮기려는 지점 코드가 존재하지 않는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "USER_NOT_FOUND", value = """
                                        {
                                            "code": "USER_NOT_FOUND",
                                            "message": "사용자를 찾을 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "BRANCH_NOT_FOUND", value = """
                                        {
                                            "code": "BRANCH_NOT_FOUND",
                                            "message": "지점을 찾을 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `DUPLICATE_EMAIL`: 다른 사용자가 이미 쓰고 있는 이메일인 경우 (대소문자 구분 없음)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "DUPLICATE_EMAIL", value = """
                                {
                                    "code": "DUPLICATE_EMAIL",
                                    "message": "이미 존재하는 이메일입니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),
            @ApiResponse(
                    responseCode = "503",
                    description = "- `UPSTREAM_UNAVAILABLE`: 지점을 확인하는 Inventory 서비스에 연결할 수 없는 경우 (소속 지점을 바꿀 때만 발생)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UPSTREAM_UNAVAILABLE", value = """
                                {
                                    "code": "UPSTREAM_UNAVAILABLE",
                                    "message": "연동 서비스에 일시적으로 연결할 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    AdminUserDetailResponse updateUser(
            @Parameter(in = ParameterIn.PATH, description = "수정할 사용자의 사번", example = "BR001")
            String employeeNumber,
            AdminUserUpdateRequest req);

    @Operation(summary = "사용자 상태 변경 (정지 / 정지 해제)",
            description = """
                어드민이 사용자 계정을 정지하거나 정지를 해제함
                - `ADMIN` 역할만 호출할 수 있으며, `ADMIN` 계정은 상태를 바꿀 수 없음
                - `status`에는 `SUSPENDED`(정지) 또는 `ACTIVE`(정지 해제)만 보낼 수 있음 (`PENDING`은 400)
                - 정지 해제(`ACTIVE`) 시 돌아가는 상태
                  - 비밀번호를 변경한 적이 있으면 `ACTIVE`
                  - 임시 비밀번호를 아직 바꾸지 않았으면 `PENDING` (다음 로그인 때 비밀번호 변경 필요)
                - 이미 같은 상태여도 에러 없이 처리함
                - 상태가 바뀌면 해당 사용자의 refresh 토큰을 모두 폐기함
                  - 정지된 사용자는 로그인과 토큰 재발급이 거부되며, 이미 발급된 access 토큰은 만료(최대 30분)까지 유효함
                - 액세스 토큰 검증은 Gateway에서 처리하며, 역할은 Gateway가 `X-User-Role` 헤더로 전달함
                """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "변경 성공. 변경된 사용자의 상세 정보를 응답함",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = AdminUserDetailResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `status`가 없거나, `PENDING`이거나, 없는 값인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                {
                                    "code": "VALIDATION_ERROR",
                                    "message": "입력값을 확인해 주세요.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                    "errors": [
                                        { "field": "status", "reason": "ACTIVE 또는 SUSPENDED만 지정할 수 있습니다." }
                                    ]
                                }
                                """))),

            @ApiResponse(
                    responseCode = "403",
                    description = """
                        - `FORBIDDEN`: 요청자가 `ADMIN`이 아닌 경우
                        - `ADMIN_NOT_MODIFIABLE`: 대상이 `ADMIN` 계정인 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "FORBIDDEN", value = """
                                        {
                                            "code": "FORBIDDEN",
                                            "message": "접근 권한이 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "ADMIN_NOT_MODIFIABLE", value = """
                                        {
                                            "code": "ADMIN_NOT_MODIFIABLE",
                                            "message": "관리자 계정은 수정할 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `USER_NOT_FOUND`: 해당 사번의 사용자가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "USER_NOT_FOUND", value = """
                                {
                                    "code": "USER_NOT_FOUND",
                                    "message": "사용자를 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    AdminUserDetailResponse changeUserActive(
            @Parameter(in = ParameterIn.PATH, description = "상태를 바꿀 사용자의 사번", example = "BR001")
            String employeeNumber,
            AdminChangeUserActiveRequest req);

    @Operation(summary = "임시 비밀번호 재발급",
            description = """
                어드민이 사용자의 비밀번호를 새 임시 비밀번호로 초기화함
                - 비밀번호를 잊은 사용자, 처음 받은 임시 비밀번호를 잃어버린 사용자, 계정 도용이 의심되는 경우에 사용함 (자가 복구 기능 없음)
                - `ADMIN` 역할만 호출할 수 있으며, `ADMIN` 계정은 재발급할 수 없음
                - 정지된 사용자는 재발급할 수 없음. 먼저 상태 변경 API로 정지를 해제해야 함
                - 재발급 후 사용자는 `PENDING` 상태가 되며, 임시 비밀번호로 로그인하면 비밀번호를 변경해야 함
                - 해당 사용자의 refresh 토큰을 모두 폐기함 (이미 발급된 access 토큰은 만료(최대 30분)까지 유효)
                - 응답의 `temporaryPassword`는 이때 한 번만 확인할 수 있으므로 사용자에게 바로 전달해야 함
                - 호출할 때마다 새 임시 비밀번호가 발급되며, 이전 임시 비밀번호는 더 이상 사용할 수 없음
                - 액세스 토큰 검증은 Gateway에서 처리하며, 역할은 Gateway가 `X-User-Role` 헤더로 전달함
                """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "재발급 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = AdminResetUserPasswordResponse.class),
                            examples = @ExampleObject(name = "OK", value = """
                                {
                                    "temporaryPassword": "Kp7mXa3Q"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "403",
                    description = """
                        - `FORBIDDEN`: 요청자가 `ADMIN`이 아닌 경우
                        - `ADMIN_NOT_MODIFIABLE`: 대상이 `ADMIN` 계정인 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "FORBIDDEN", value = """
                                        {
                                            "code": "FORBIDDEN",
                                            "message": "접근 권한이 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "ADMIN_NOT_MODIFIABLE", value = """
                                        {
                                            "code": "ADMIN_NOT_MODIFIABLE",
                                            "message": "관리자 계정은 수정할 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `USER_NOT_FOUND`: 해당 사번의 사용자가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "USER_NOT_FOUND", value = """
                                {
                                    "code": "USER_NOT_FOUND",
                                    "message": "사용자를 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `SUSPENDED_USER_PASSWORD_RESET`: 대상 사용자가 정지 상태인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "SUSPENDED_USER_PASSWORD_RESET", value = """
                                {
                                    "code": "SUSPENDED_USER_PASSWORD_RESET",
                                    "message": "정지된 사용자는 비밀번호를 재발급할 수 없습니다. 먼저 정지를 해제해 주세요.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    AdminResetUserPasswordResponse resetUserPassword(
            @Parameter(in = ParameterIn.PATH, description = "비밀번호를 재발급할 사용자의 사번", example = "BR001")
            String employeeNumber);
}
