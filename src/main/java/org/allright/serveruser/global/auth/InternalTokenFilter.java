package org.allright.serveruser.global.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.allright.serveruser.global.exception.ErrorResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

// OncePerRequestFilter: 요청 하나당 딱 한 번만 실행되도록 보장하는 추상 클래스
@Component
public class InternalTokenFilter extends OncePerRequestFilter {

    private static final PathPattern INTERNAL = PathPatternParser.defaultInstance.parse(
            "/internal/**");

    private final byte[] expected;      // MessageDigest.isEqual()이 바이트 배열을 비교하므로 byte[]로 저장
    private final ObjectMapper objectMapper;        // 401 응답 본문을 JSON으로 쓸 때 사용

    public InternalTokenFilter(@Value("${internal.token}") String token, ObjectMapper objectMapper) {

        // GlobalExceptionHandler는 사용하지 않는다. 이는 요청을 처리하다가 컨트롤러 쪽에서 난 예외를 잡아
        // JSON 에러 응답으로 바꿔주는 장치인데, 응답을 돌려줄 요청이 있어야 의미가 있다.
        // 생성자 검사는 요청도 없고 응답을 돌려줄 상대도 없으므로 여기에서는 맞지 않는다.
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("internal.token(INTERNAL_TOKEN)이 비어 있습니다.");
        }

        this.expected = token.getBytes(StandardCharsets.UTF_8);
        this.objectMapper = objectMapper;
    }

    // /internal/ 로 시작하지 않는 요청은 그대로 TokenFilter를 통과한다.
    // 사용자 API는 게이트웨이가 JWT로 이미 검증하므로 내부 토큰을 요구하지 않는다.
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {

        // 요청 주소를 Spring MVC가 컨트롤러를 찾을 때와 똑같은 방식으로 분석한다.
        // %69 같은 인코딩(i에 해당)을 풀어서 비교하고, 앞에 붙은 컨텍스트 경로를 따로 분리해 둔다.
        // 예를 들어, /%69nternal/users 로 요청이 오더라도 검사가 이루어진다.
        RequestPath path = ServletRequestPathUtils.parseAndCache(request);

        // path.pathWithinApplication(): 컨텍스트 경로를 뺀 앱 안에서의 경로
        //      예를 들어, /context/internal/users 이면 /internal/users 가 된다.
        // INTERNAL.matches(): 그 경로가 /internal/** 패턴에 맞는지 확인한다. 내부 경로가 맞다면 검사한다.
        return !INTERNAL.matches(path.pathWithinApplication());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws ServletException, IOException {

        // 토큰 검증
        //      token == null: 헤더가 없으면 바로 실패 처리
        //      MessageDigest.isEqual(): String.equals() 대신 사용하여, 타이밍 공격을 방지한다.
        //          타이밍 공격: 예를 들어, String.equals()를 사용하면 두 변수를 앞에서부터 비교하다가 다른 글자를
        //          만나는 순간 그때 false를 반환한다. 공격자가 이 응답 시간 차이를 계속 확인하여 토큰을 한 글자씩
        //          알아볼 수 있게 된다. 대신 MessageDigest.isEqual()를 사용하면 처음부터 끝까지 다 비교한 후
        //          값을 반환하므로 타이밍 공격을 방지한다.
        //      내부망이라 현실적인 위협은 크지 않지만, 비밀값 비교에는 습관적으로 이렇게 작성하는 편이 좋다.
        String token = request.getHeader(AuthHeaders.INTERNAL_TOKEN);
        if (token == null || !MessageDigest.isEqual(
                expected, token.getBytes(StandardCharsets.UTF_8))) {

            // GlobalExceptionHandler를 이용한 예외를 던지지 않고 응답을 직접 작성한다.
            //      Filter 작업은 Servlet 단계에서 실행되므로 GlobalException보다 먼저 일어난다.
            //      때문에 ErrorResponse를 직접 만들어 JSON 형식으로 응답한다.
            var error = CommonErrorCode.UNAUTHENTICATED;

            response.setStatus(error.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());

            objectMapper.writeValue(response.getWriter(), new ErrorResponse(
                    error.getCode(), error.getMessage(), UUID.randomUUID().toString(), List.of()
            ));

            return;
        }

        // 필터를 통과하면(토큰이 맞으면) 다음 필터로 넘긴다.
        // 최종적으로 모든 필터를 통과하면 InternalUserController까지 도달한다.
        chain.doFilter(request, response);
    }
}
