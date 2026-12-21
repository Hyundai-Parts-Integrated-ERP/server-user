package org.allright.serveruser.auth.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.allright.serveruser.auth.dto.request.InitialPasswordRequest;
import org.allright.serveruser.auth.dto.request.LoginRequest;
import org.allright.serveruser.auth.dto.request.RefreshRequest;
import org.allright.serveruser.auth.dto.response.AppLoginResponse;
import org.allright.serveruser.auth.dto.response.AppTokenResponse;
import org.allright.serveruser.auth.dto.response.WebLoginResponse;
import org.allright.serveruser.auth.dto.response.WebTokenResponse;
import org.allright.serveruser.global.exception.ErrorResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "Auth", description = "로그인 · 토큰 재발급 · 로그아웃 (Web은 쿠키, App은 본문으로 리프레시 토큰을 주고받음)")
public interface AuthControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    // Web

    @Operation(summary = "[Web] 로그인",
            description = """
                    사번과 비밀번호로 로그인하고 액세스 토큰을 발급함
                    - 액세스 토큰은 응답 본문, 리프레시 토큰은 `Set-Cookie` 헤더(HttpOnly 쿠키)로 내려감
                    - 리프레시 토큰 쿠키는 JS에서 읽을 수 없으며, `/api/v1/user/auth/web` 경로 요청에만 브라우저가 자동으로 붙임
                    - 쿠키를 저장하고 보내려면 요청에 `credentials: 'include'`(axios는 `withCredentials: true`)가 필요함
                    - 임시 비밀번호를 변경하지 않은 사용자(`PENDING`)는 200으로 응답하지만 토큰을 발급하지 않음 (`passwordChangeRequired`: true, `accessToken`: null)
                    - 이때 리프레시 토큰 쿠키도 내려주지 않으며, 브라우저에 남아 있던 쿠키는 삭제함
                    - `passwordChangeRequired`가 true면 토큰을 저장하지 말고 비밀번호 변경 화면으로 이동해, `POST /api/v1/user/auth/initial-password`로 변경한 뒤 다시 로그인해야 함
                    - 사번이 없는 경우와 비밀번호가 틀린 경우는 보안상 같은 에러(`INVALID_CREDENTIALS`)로 응답함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "로그인 성공",
                    headers = @Header(name = "Set-Cookie", description = "리프레시 토큰 쿠키 (`refreshToken=...; Path=/api/v1/user/auth/web; Max-Age=604800; Secure; HttpOnly; SameSite=Lax`)",
                            schema = @Schema(type = "string")),
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = WebLoginResponse.class),
                            examples = {
                                    @ExampleObject(name = "ACTIVE", value = """
                                            {
                                                "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
                                                "tokenType": "Bearer",
                                                "expiresIn": 1800,
                                                "passwordChangeRequired": false,
                                                "user": {
                                                    "employeeNumber": "BR001",
                                                    "name": "이상철",
                                                    "role": "BRANCH_MANAGER",
                                                    "tenancyType": "BRANCH",
                                                    "tenancyCode": "WH-BR-001",
                                                    "tenancyName": "서울 강남지점",
                                                    "status": "ACTIVE"
                                                }
                                            }
                                            """),
                                    @ExampleObject(name = "PENDING", value = """
                                            {
                                                "accessToken": null,
                                                "tokenType": null,
                                                "expiresIn": 0,
                                                "passwordChangeRequired": true,
                                                "user": {
                                                    "employeeNumber": "BR001",
                                                    "name": "이상철",
                                                    "role": "BRANCH_MANAGER",
                                                    "tenancyType": "BRANCH",
                                                    "tenancyCode": "WH-BR-001",
                                                    "tenancyName": "서울 강남지점",
                                                    "status": "PENDING"
                                                }
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: 사번 또는 비밀번호가 비어 있거나 JSON 형식이 잘못된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "employeeNumber", "reason": "공백일 수 없습니다" }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `INVALID_CREDENTIALS`: 사번이 없거나 비밀번호가 틀린 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "INVALID_CREDENTIALS", value = """
                                    {
                                        "code": "INVALID_CREDENTIALS",
                                        "message": "사번 또는 비밀번호가 올바르지 않습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `ACCOUNT_SUSPENDED`: 비밀번호는 맞지만 정지된 계정인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "ACCOUNT_SUSPENDED", value = """
                                    {
                                        "code": "ACCOUNT_SUSPENDED",
                                        "message": "정지된 계정입니다. 관리자에게 문의해주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    ResponseEntity<WebLoginResponse> webLogin(
            @Parameter(hidden = true) String userAgent,
            LoginRequest req
    );

    @Operation(summary = "[Web] 토큰 재발급",
            description = """
                    리프레시 토큰 쿠키로 액세스 토큰을 새로 발급함
                    - 요청 본문 없이 호출하면 브라우저가 쿠키를 자동으로 붙임 (`credentials: 'include'` 필요)
                    - 리프레시 토큰도 함께 교체되며, 새 쿠키가 `Set-Cookie`로 내려감
                    - 로그인할 때마다 별도의 세션이 만들어지며, 여러 기기에서 동시에 로그인해도 서로 영향을 주지 않음
                    - 이미 교체된 이전 토큰이 다시 들어오면 탈취로 판단하고 해당 세션만 폐기함
                    - 같은 토큰으로 거의 동시에(10초 이내) 다시 요청하면 409로 거부하지만 세션은 유지됨. 잠시 후 한 번만 다시 요청해야 함 (새 쿠키가 자동으로 사용됨)
                    - 401을 받으면 재시도하지 말고 로그인 화면으로 보내야 함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "재발급 성공",
                    headers = @Header(name = "Set-Cookie", description = "새 리프레시 토큰 쿠키",
                            schema = @Schema(type = "string")),
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = WebTokenResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `REFRESH_TOKEN_INVALID`: 쿠키가 없거나, 토큰이 만료·위조됐거나, 이미 교체된 이전 토큰이거나, 로그아웃된 경우 또는 App용 토큰인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "REFRESH_TOKEN_INVALID", value = """
                                    {
                                        "code": "REFRESH_TOKEN_INVALID",
                                        "message": "유효하지 않은 리프레시 토큰입니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = """
                            - `ACCOUNT_SUSPENDED`: 로그인 이후 계정이 정지된 경우 (해당 사용자의 모든 세션도 폐기됨)
                            - `PASSWORD_CHANGE_REQUIRED`: 임시 비밀번호를 아직 변경하지 않은 경우 (해당 사용자의 모든 세션도 폐기됨)
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "ACCOUNT_SUSPENDED", value = """
                                            {
                                                "code": "ACCOUNT_SUSPENDED",
                                                "message": "정지된 계정입니다. 관리자에게 문의해주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "PASSWORD_CHANGE_REQUIRED", value = """
                                            {
                                                "code": "PASSWORD_CHANGE_REQUIRED",
                                                "message": "비밀번호를 변경한 후 로그인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `CONCURRENT_MODIFICATION`: 같은 리프레시 토큰으로 재발급이 동시에 요청된 경우 (세션은 유지됨)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                    {
                                        "code": "CONCURRENT_MODIFICATION",
                                        "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    ResponseEntity<WebTokenResponse> webRefresh(
            @Parameter(in = ParameterIn.COOKIE, description = "리프레시 토큰 쿠키. 브라우저가 자동으로 보냄")
            String refreshToken);

    @Operation(summary = "[Web] 로그아웃",
            description = """
                    현재 세션의 리프레시 토큰을 폐기하고 쿠키를 삭제함 (다른 기기의 로그인은 유지됨)
                    - 쿠키가 없거나 토큰이 이미 유효하지 않아도 항상 204로 응답함
                    - 응답의 `Set-Cookie`(Max-Age=0)로 브라우저의 리프레시 토큰 쿠키가 삭제됨
                    - 메모리에 들고 있는 액세스 토큰은 프론트에서 직접 지워야 함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "204",
                    description = "로그아웃 성공 (본문 없음)",
                    headers = @Header(name = "Set-Cookie", description = "리프레시 토큰 쿠키 삭제 (`refreshToken=; Max-Age=0`)",
                            schema = @Schema(type = "string")))
    })
    ResponseEntity<Void> webLogout(
            @Parameter(in = ParameterIn.COOKIE, description = "리프레시 토큰 쿠키. 브라우저가 자동으로 보냄")
            String refreshToken);

    // App

    @Operation(summary = "[App] 로그인",
            description = """
                    사번과 비밀번호로 로그인하고 액세스·리프레시 토큰을 응답 본문으로 발급함
                    - 리프레시 토큰은 앱의 안전한 저장소에 보관해야 함
                    - 임시 비밀번호를 변경하지 않은 사용자(`PENDING`)는 200으로 응답하지만 토큰을 발급하지 않음 (`passwordChangeRequired`: true, `accessToken`·`refreshToken`: null)
                    - `passwordChangeRequired`가 true면 토큰을 저장하지 말고 비밀번호 변경 화면으로 이동해, `POST /api/v1/user/auth/initial-password`로 변경한 뒤 다시 로그인해야 함
                    - 사번이 없는 경우와 비밀번호가 틀린 경우는 보안상 같은 에러(`INVALID_CREDENTIALS`)로 응답함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "로그인 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = AppLoginResponse.class),
                            examples = {
                                    @ExampleObject(name = "ACTIVE", value = """
                                            {
                                                "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
                                                "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
                                                "tokenType": "Bearer",
                                                "expiresIn": 1800,
                                                "refreshExpiresIn": 604800,
                                                "passwordChangeRequired": false,
                                                "user": {
                                                    "employeeNumber": "BR001",
                                                    "name": "이상철",
                                                    "role": "BRANCH_MANAGER",
                                                    "tenancyType": "BRANCH",
                                                    "tenancyCode": "WH-BR-001",
                                                    "tenancyName": "서울 강남지점",
                                                    "status": "ACTIVE"
                                                }
                                            }
                                            """),
                                    @ExampleObject(name = "PENDING", value = """
                                            {
                                                "accessToken": null,
                                                "refreshToken": null,
                                                "tokenType": null,
                                                "expiresIn": 0,
                                                "refreshExpiresIn": 0,
                                                "passwordChangeRequired": true,
                                                "user": {
                                                    "employeeNumber": "BR001",
                                                    "name": "이상철",
                                                    "role": "BRANCH_MANAGER",
                                                    "tenancyType": "BRANCH",
                                                    "tenancyCode": "WH-BR-001",
                                                    "tenancyName": "서울 강남지점",
                                                    "status": "PENDING"
                                                }
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: 사번 또는 비밀번호가 비어 있거나 JSON 형식이 잘못된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "employeeNumber", "reason": "공백일 수 없습니다" }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `INVALID_CREDENTIALS`: 사번이 없거나 비밀번호가 틀린 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "INVALID_CREDENTIALS", value = """
                                    {
                                        "code": "INVALID_CREDENTIALS",
                                        "message": "사번 또는 비밀번호가 올바르지 않습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `ACCOUNT_SUSPENDED`: 비밀번호는 맞지만 정지된 계정인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "ACCOUNT_SUSPENDED", value = """
                                    {
                                        "code": "ACCOUNT_SUSPENDED",
                                        "message": "정지된 계정입니다. 관리자에게 문의해주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    AppLoginResponse appLogin(@Parameter(hidden = true) String userAgent, LoginRequest req);

    @Operation(summary = "[App] 토큰 재발급",
            description = """
                    리프레시 토큰으로 액세스·리프레시 토큰을 새로 발급함 (Refresh Token Rotation)
                    - 응답의 새 리프레시 토큰으로 반드시 교체 저장해야 함
                    - 로그인할 때마다 별도의 세션이 만들어지며, 여러 기기에서 동시에 로그인해도 서로 영향을 주지 않음
                    - 이미 교체된 이전 토큰을 다시 보내면 탈취로 판단하고 해당 세션만 폐기함
                    - 같은 토큰으로 거의 동시에(10초 이내) 다시 요청하면 409로 거부하지만 세션은 유지됨. 잠시 후 저장소에서 최신 리프레시 토큰을 다시 읽어 한 번만 요청해야 함
                    - 401을 받으면 재시도하지 말고 로그인 화면으로 보내야 함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "재발급 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = AppTokenResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: 리프레시 토큰이 비어 있거나 JSON 형식이 잘못된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "refreshToken", "reason": "공백일 수 없습니다" }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `REFRESH_TOKEN_INVALID`: 토큰이 만료·위조됐거나, 이미 교체된 이전 토큰이거나, 로그아웃된 경우 또는 Web용 토큰인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "REFRESH_TOKEN_INVALID", value = """
                                    {
                                        "code": "REFRESH_TOKEN_INVALID",
                                        "message": "유효하지 않은 리프레시 토큰입니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = """
                            - `ACCOUNT_SUSPENDED`: 로그인 이후 계정이 정지된 경우 (해당 사용자의 모든 세션도 폐기됨)
                            - `PASSWORD_CHANGE_REQUIRED`: 임시 비밀번호를 아직 변경하지 않은 경우 (해당 사용자의 모든 세션도 폐기됨)
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "ACCOUNT_SUSPENDED", value = """
                                            {
                                                "code": "ACCOUNT_SUSPENDED",
                                                "message": "정지된 계정입니다. 관리자에게 문의해주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "PASSWORD_CHANGE_REQUIRED", value = """
                                            {
                                                "code": "PASSWORD_CHANGE_REQUIRED",
                                                "message": "비밀번호를 변경한 후 로그인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `CONCURRENT_MODIFICATION`: 같은 리프레시 토큰으로 재발급이 동시에 요청된 경우 (세션은 유지됨)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                    {
                                        "code": "CONCURRENT_MODIFICATION",
                                        "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    AppTokenResponse appRefresh(RefreshRequest req);

    @Operation(summary = "[App] 로그아웃",
            description = """
                    현재 세션의 리프레시 토큰을 폐기함 (다른 기기의 로그인은 유지됨)
                    - 토큰이 이미 만료됐거나 유효하지 않아도 204로 응답함
                    - 응답과 관계없이 앱에 저장된 액세스·리프레시 토큰을 지워야 함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "204",
                    description = "로그아웃 성공 (본문 없음)"),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: 리프레시 토큰이 비어 있거나 JSON 형식이 잘못된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "refreshToken", "reason": "공백일 수 없습니다" }
                                        ]
                                    }
                                    """)))
    })
    void appLogout(RefreshRequest req);

    // Web, App 공통

    @Operation(summary = "[공통] 초기 비밀번호 변경",
            description = """
                    임시 비밀번호를 받은 사용자(`PENDING`)가 로그인하지 않고 새 비밀번호로 변경함
                    - Web과 App이 같은 API를 사용하며, 액세스 토큰이 필요 없음
                    - `currentPassword`에는 관리자에게 받은 임시 비밀번호를 보냄
                    - 성공하면 계정이 `ACTIVE`로 바뀌며, 토큰은 발급하지 않으므로 새 비밀번호로 다시 로그인해야 함
                    - 이미 `ACTIVE`인 사용자는 로그인 후 `PATCH /api/v1/user/users/me/password`를 사용해야 함
                    - 사번이 없는 경우와 비밀번호가 틀린 경우는 보안상 같은 에러(`INVALID_CREDENTIALS`)로 응답함
                    """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "204",
                    description = "변경 성공 (본문 없음)"),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 필수 값이 비어 있거나, 새 비밀번호가 8~64자가 아니거나, JSON 형식이 잘못된 경우
                            - `SAME_AS_CURRENT_PASSWORD`: 새 비밀번호가 임시 비밀번호와 같은 경우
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
                                    @ExampleObject(name = "SAME_AS_CURRENT_PASSWORD", value = """
                                            {
                                                "code": "SAME_AS_CURRENT_PASSWORD",
                                                "message": "새 비밀번호가 현재 비밀번호와 같습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `INVALID_CREDENTIALS`: 사번이 없거나 임시 비밀번호가 틀린 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "INVALID_CREDENTIALS", value = """
                                    {
                                        "code": "INVALID_CREDENTIALS",
                                        "message": "사번 또는 비밀번호가 올바르지 않습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `ACCOUNT_SUSPENDED`: 비밀번호는 맞지만 정지된 계정인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "ACCOUNT_SUSPENDED", value = """
                                    {
                                        "code": "ACCOUNT_SUSPENDED",
                                        "message": "정지된 계정입니다. 관리자에게 문의해주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `PASSWORD_CHANGE_NOT_REQUIRED`: 비밀번호는 맞지만 이미 `ACTIVE`인 계정인 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "PASSWORD_CHANGE_NOT_REQUIRED", value = """
                                    {
                                        "code": "PASSWORD_CHANGE_NOT_REQUIRED",
                                        "message": "초기 비밀번호 변경 대상이 아닙니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    ResponseEntity<Void> changeInitialPassword(InitialPasswordRequest req);
}
