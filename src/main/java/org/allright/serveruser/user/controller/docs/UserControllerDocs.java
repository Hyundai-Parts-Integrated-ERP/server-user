package org.allright.serveruser.user.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.allright.serveruser.global.auth.AuthenticatedUser;
import org.allright.serveruser.user.dto.request.ChangePasswordRequest;
import org.allright.serveruser.user.dto.response.LoginHistoryResponse;
import org.allright.serveruser.user.dto.response.MyActivitiesResponse;
import org.allright.serveruser.user.dto.response.MyInfoResponse;
import org.allright.serveruser.global.exception.ErrorResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;

@Tag(name = "User", description = "로그인한 사용자 본인 정보 조회 · 비밀번호 변경 · 로그인 이력 조회")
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
            @Parameter(hidden = true) AuthenticatedUser user,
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
    MyInfoResponse getMyInfo(@Parameter(hidden = true) AuthenticatedUser user);

    @Operation(summary = "내 로그인 이력 조회",
            description = """
                로그인한 사용자 본인의 최근 로그인 이력을 최신순으로 최대 5건 조회함
                - 마이페이지의 최근 활동 표시용이며, 페이지네이션 없이 배열로 응답함
                - 로그인에 성공한 기록만 남으며, 이력이 없으면 빈 배열(`[]`)로 응답함
                - `tenancyCode`, `tenancyName`은 로그인 당시의 소속임 (이후 소속이 바뀌어도 그대로)
                - `device`는 화면 표시용 접속 환경
                  - 웹 로그인: 브라우저 / OS (예: `Chrome / macOS`)
                  - 앱 로그인: `모바일 앱`
                  - 접속 환경을 알 수 없으면: `알 수 없음`
                """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            array = @ArraySchema(schema = @Schema(implementation = LoginHistoryResponse.class)),
                            examples = @ExampleObject(name = "OK", value = """
                                [
                                    {
                                        "tenancyCode": "WH-BR-001",
                                        "tenancyName": "서울 강남지점",
                                        "clientType": "WEB",
                                        "device": "Chrome / macOS",
                                        "loggedInAt": "2026-12-10T09:14:00+09:00"
                                    },
                                    {
                                        "tenancyCode": "WH-BR-001",
                                        "tenancyName": "서울 강남지점",
                                        "clientType": "APP",
                                        "device": "모바일 앱",
                                        "loggedInAt": "2026-12-09T08:02:00+09:00"
                                    }
                                ]
                                """))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: Gateway 인증 헤더가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class)))
    })
    List<LoginHistoryResponse> getMyLoginHistories(@Parameter(hidden = true) AuthenticatedUser user);

    @Operation(summary = "내 활동 조회",
            description = """
                로그인한 사용자 본인이 처리한 구매 주문(PO)·지점 발주(SO) 활동을 합쳐 최신순으로 최대 5건 조회함
                - 마이페이지의 내 활동 표시용이며, 페이지네이션 없이 응답함
                - Procurement·Sales 서비스의 내부 API를 호출해 합침
                  - 본사 사용자(ADMIN, HQ_MANAGER, HQ_STAFF): PO와 SO 활동
                  - 지점 사용자(BRANCH_MANAGER, BRANCH_STAFF): SO 활동만 (구매 권한이 없어 PO는 조회하지 않음)
                - 조회에 실패한 서비스가 있어도 200으로 응답하며, 실패한 서비스 이름을 `unavailableServices`에 담음
                  - 값: `procurement`, `sales`
                  - 지점 사용자가 PO를 조회하지 않는 것은 실패가 아니므로 포함하지 않음
                - 활동이 없으면 `activities`는 빈 배열(`[]`)
                - `activities[]`
                  - `orderType`: `PO`(구매 주문), `SO`(지점 발주)
                  - `orderNumber`: 주문 번호
                  - `action`: 처리 종류
                    - PO: `CREATED`, `MODIFIED`, `CONFIRMED`, `RECEIVED`, `CANCELED`
                    - SO: `REQUESTED`, `APPROVED`, `REJECTED`, `CANCELED`, `RECEIVED`
                  - `occurredAt`: 처리 시각
                """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공 (일부 서비스 조회 실패 포함)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = MyActivitiesResponse.class),
                            examples = {
                                    @ExampleObject(name = "OK", summary = "정상 조회", value = """
                                        {
                                            "activities": [
                                                {
                                                    "orderType": "PO",
                                                    "orderNumber": "PO-2026-0012",
                                                    "action": "CONFIRMED",
                                                    "occurredAt": "2026-12-21T14:30:00+09:00"
                                                },
                                                {
                                                    "orderType": "SO",
                                                    "orderNumber": "SO-2026-0007",
                                                    "action": "APPROVED",
                                                    "occurredAt": "2026-12-21T11:00:00+09:00"
                                                }
                                            ],
                                            "unavailableServices": []
                                        }
                                        """),
                                    @ExampleObject(name = "PARTIAL", summary = "Sales 조회 실패", value = """
                                        {
                                            "activities": [
                                                {
                                                    "orderType": "PO",
                                                    "orderNumber": "PO-2026-0012",
                                                    "action": "CONFIRMED",
                                                    "occurredAt": "2026-12-21T14:30:00+09:00"
                                                }
                                            ],
                                            "unavailableServices": ["sales"]
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: Gateway 인증 헤더가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class)))
    })
    MyActivitiesResponse getMyActivities(@Parameter(hidden = true) AuthenticatedUser user);
}
