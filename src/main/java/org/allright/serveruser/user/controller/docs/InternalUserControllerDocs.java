package org.allright.serveruser.user.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.exception.ErrorResponse;
import org.allright.serveruser.user.dto.response.InternalUserResponse;
import org.allright.serveruser.user.dto.request.InternalUserSearchRequest;
import org.allright.serveruser.user.dto.response.InternalUserNameResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;

import java.util.List;

@Tag(name = "Internal User", description = "서비스 간 내부 호출 전용 사용자 조회")
public interface InternalUserControllerDocs {

    @Operation(summary = "알림 수신자 조회",
            description = """
                    Notification 서비스가 알림 수신자를 정하기 위해, 조건에 맞는 사용자 목록을 조회함
                    - 서비스 간 내부 호출 전용. Gateway를 거치지 않으며 외부에서는 호출할 수 없음
                    - `X-Internal-Token` 헤더의 공유 비밀값으로 인증하며, 없거나 틀리면 401
                    - `role`은 필수, `tenancyCode`와 `status`는 선택
                      - `tenancyCode`: 지점 코드(예: `WH-BR-001`). 보내면 해당 지점 사용자만 조회
                      - `status`: 기본 `ACTIVE`
                    - 조건에 맞는 사용자가 없으면 빈 배열(`[]`)로 응답함
                    - 응답의 `tenancyCode`는 본사 사용자면 `null`
                    - 결과는 사번 오름차순이며 페이지네이션 없이 전체를 응답함
                    - `X-User-Id`, `X-Trace-Id`는 추적용으로 로그에만 남기며 처리 결과에는 영향 없음
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            array = @ArraySchema(schema = @Schema(implementation = InternalUserResponse.class)),
                            examples = @ExampleObject(name = "OK", value = """
                                    [
                                        {
                                            "employeeNumber": "HQ001",
                                            "name": "김영희",
                                            "role": "HQ_MANAGER",
                                            "tenancyCode": "HQ",
                                            "status": "ACTIVE"
                                        }
                                    ]
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `role`이 없거나, `role`·`status`에 없는 값을 보냈거나, `tenancyCode`가 30자를 넘는 경우",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-Internal-Token`이 없거나 틀린 경우",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UNAUTHENTICATED", value = """
                                    {
                                        "code": "UNAUTHENTICATED",
                                        "message": "인증이 필요합니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    @Parameter(name = AuthHeaders.INTERNAL_TOKEN, in = ParameterIn.HEADER, required = true,
            description = "서비스 간 공유 비밀값", example = "test-internal-token")
    List<InternalUserResponse> getNotificationUsers(
            @Parameter(in = ParameterIn.HEADER, description = "원 요청 사번 (추적용)", example = "BR001")
            String requesterId,
            @Parameter(in = ParameterIn.HEADER, description = "원 요청 traceId (추적용)", example = "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47")
            String traceId,
            @Valid @ParameterObject InternalUserSearchRequest req);

    @Operation(summary = "사번으로 사원 이름 조회",
            description = """
                    다른 서비스가 처리자 등을 이름으로 보여 주기 위해, 사번 목록에 해당하는 사원 이름을 조회함
                    - 서비스 간 내부 호출 전용. Gateway를 거치지 않으며 외부에서는 호출할 수 없음
                    - `X-Internal-Token` 헤더의 공유 비밀값으로 인증하며, 없거나 틀리면 401
                    - `employeeNumbers`는 필수이며 한 번에 최대 100개
                      - `?employeeNumbers=HQ001,BR001` 또는 `?employeeNumbers=HQ001&employeeNumbers=BR001` 중 한 가지 형식으로 보냄 (두 형식을 섞으면 쉼표가 나뉘지 않음)
                    - 중복된 사번은 한 번만 응답함
                    - 없는 사번은 에러 없이 응답에서 제외하며, 정지된 사용자도 이름을 응답함
                    - 응답 순서는 요청 순서와 같지 않으므로 사번을 키로 사용해야 함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            array = @ArraySchema(schema = @Schema(implementation = InternalUserNameResponse.class)),
                            examples = @ExampleObject(name = "OK", value = """
                                    [
                                        { "employeeNumber": "HQ001", "name": "김영희" },
                                        { "employeeNumber": "BR001", "name": "이상철" }
                                    ]
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `employeeNumbers`가 없거나 비어 있거나, 빈 사번이 있거나, 100개를 넘는 경우",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-Internal-Token`이 없거나 틀린 경우",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Parameter(name = AuthHeaders.INTERNAL_TOKEN, in = ParameterIn.HEADER, required = true,
            description = "서비스 간 공유 비밀값", example = "test-internal-token")
    List<InternalUserNameResponse> getUserNames(
            @Parameter(description = "조회할 사번 목록 (최대 100개)", example = "HQ001,BR001")
            @NotEmpty @Size(max = 100) List<@NotBlank String> employeeNumbers);
}
