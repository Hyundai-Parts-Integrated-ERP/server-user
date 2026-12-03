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
import org.allright.serveruser.user.dto.ChangePasswordRequest;
import org.allright.serveruser.user.dto.MyInfoResponse;
import org.allright.serveruser.global.exception.ErrorResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "User", description = "로그인한 사용자 본인 정보 조회 · 비밀번호 변경")
public interface UserControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "비밀번호 변경",
            description = """
                    로그인한 사용자 본인의 비밀번호를 변경함
                    - 새 비밀번호는 8~64자이며, 현재 비밀번호와 같으면 변경할 수 없음
                    - 임시 비밀번호 상태(`PENDING`) 계정은 변경 후 `ACTIVE`로 바뀜
                    - 변경 후 해당 사용자의 Web·App 리프레시 토큰이 모두 폐기되므로 다시 로그인해야 함
                    - 액세스 토큰 검증은 Gateway에서 처리하며, 사번은 Gateway가 `X-Employee-Number` 헤더로 전달함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "204",
                    description = "변경 성공 (본문 없음)"),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 현재·새 비밀번호가 비어 있거나, 새 비밀번호가 8~64자가 아니거나, JSON 형식이 잘못된 경우
                            - `INVALID_CURRENT_PASSWORD`: 현재 비밀번호가 틀린 경우
                            - `SAME_AS_CURRENT_PASSWORD`: 새 비밀번호가 현재 비밀번호와 같은 경우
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
                                                    { "field": "newPassword", "reason": "크기가 8에서 64 사이여야 합니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "INVALID_CURRENT_PASSWORD", value = """
                                            {
                                                "code": "INVALID_CURRENT_PASSWORD",
                                                "message": "현재 비밀번호가 올바르지 않습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "SAME_AS_CURRENT_PASSWORD", value = """
                                            {
                                                "code": "SAME_AS_CURRENT_PASSWORD",
                                                "message": "새 비밀번호가 현재 비밀번호와 같습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `USER_NOT_FOUND`: 토큰의 사번에 해당하는 사용자가 없는 경우",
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
    ResponseEntity<Void> changePassword(
            @Parameter(in = ParameterIn.HEADER, description = "사번. Gateway가 액세스 토큰에서 꺼내 넣으며 프론트는 보내지 않음", example = "HQ001")
            String employeeNumber,
            ChangePasswordRequest req);

    @Operation(summary = "내 정보 조회",
            description = """
                    로그인한 사용자 본인의 정보를 조회함
                    - 액세스 토큰 검증은 Gateway에서 처리하며, 사번은 Gateway가 `X-Employee-Number` 헤더로 전달함
                    - `lastLoginAt`, `passwordChangedAt`은 해당 이력이 없으면 null임
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = MyInfoResponse.class))),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `USER_NOT_FOUND`: 토큰의 사번에 해당하는 사용자가 없는 경우",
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
    MyInfoResponse getMyInfo(
            @Parameter(in = ParameterIn.HEADER, description = "사번. Gateway가 액세스 토큰에서 꺼내 넣으며 프론트는 보내지 않음", example = "HQ001")
            String employeeNumber);
}
