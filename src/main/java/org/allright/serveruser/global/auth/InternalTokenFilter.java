package org.allright.serveruser.global.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.server.RequestPath;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

// OncePerRequestFilter: 요청 하나당 딱 한 번만 실행되도록 보장하는 추상 클래스
public class InternalTokenFilter extends OncePerRequestFilter {

    private static final PathPattern INTERNAL = PathPatternParser.defaultInstance.parse(
            "/internal/**");

    private final byte[] expected;      // MessageDigest.isEqual()이 바이트 배열을 비교하므로 byte[]로 저장

    public InternalTokenFilter(String token) {

        // GlobalExceptionHandler는 사용하지 않는다. 이는 요청을 처리하다가 컨트롤러 쪽에서 난 예외를 잡아
        // JSON 에러 응답으로 바꿔주는 장치인데, 응답을 돌려줄 요청이 있어야 의미가 있다.
        // 생성자 검사는 요청도 없고 응답을 돌려줄 상대도 없으므로 여기에서는 맞지 않는다.
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("internal.token(INTERNAL_TOKEN)이 비어 있습니다.");
        }

        this.expected = token.getBytes(StandardCharsets.UTF_8);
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

        String token = request.getHeader(AuthHeaders.INTERNAL_TOKEN);

        // 토큰이 맞을 때만 내부 서비스로 인증한다. 틀리면 그대로 넘기고, 401은 접근 규칙이 판단한다.
        if (token != null && MessageDigest.isEqual(
                expected, token.getBytes(StandardCharsets.UTF_8))) {

            var authentication = new UsernamePasswordAuthenticationToken(
                    "internal-service", null, List.of(
                            new SimpleGrantedAuthority("ROLE_INTERNAL")));

            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        // 필터를 통과하면(토큰이 맞으면) 다음 필터로 넘긴다.
        // 최종적으로 모든 필터를 통과하면 InternalUserController까지 도달한다.
        chain.doFilter(request, response);
    }
}
