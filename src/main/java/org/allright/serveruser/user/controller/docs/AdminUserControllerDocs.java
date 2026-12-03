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
import org.allright.serveruser.user.dto.CreateUserRequest;
import org.allright.serveruser.user.dto.CreateUserResponse;
import org.allright.serveruser.global.exception.ErrorResponse;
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
                      - 지점 역할(`BRANCH_MANAGER`, `BRANCH_STAFF`): `tenancyCode`는 지점 코드(`HQ` 불가)이고 `tenancyName`은 필수임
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
                            }))
    })
    CreateUserResponse createUser(
            @Parameter(in = ParameterIn.HEADER, description = "요청자 역할. Gateway가 액세스 토큰에서 꺼내 넣으며 프론트는 보내지 않음", example = "ADMIN")
            String role,
            CreateUserRequest req);
}
