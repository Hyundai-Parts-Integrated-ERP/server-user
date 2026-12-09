package org.allright.serveruser.global.config;

import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.auth.GatewayHeaderAuthenticationFilter;
import org.allright.serveruser.global.auth.InternalTokenFilter;
import org.allright.serveruser.global.auth.SecurityErrorResponseWriter;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

// 요청 (Gateway 또는 다른 서비스) → [내부 토큰 필터] → [Gateway 헤더 인증 필터] → [경로별 접근 규칙] → 컨트롤러
//      내부 토큰 필터(InternalTokenFilter): /internal/** 전용
//      Gateway 헤더 인증 필터(GatewayHeaderAuthenticationFilter): X-User-Role 등 인증 정보
//      경로별 접근 규칙: 통과 / 401 / 403 판단

// user 서비스는 로그인, 즉 비밀번호 확인을 직접 하지 않는다. 그 작업은 Gateway가 JWT 토큰을 검사하면서 이미 끝냈다.
// 대신 Gateway가 확인해 준 헤더를 받아서 출입증으로 바꾸고, 규칙만 판단한다.

// 요청은 총 2가지이다.
//      사람 요청: 프론트 -> Gateway -> user
//          Gateway가 토큰을 검사하고 X-Employee-Number, X-User-Role 같은 헤더를 붙여준다.
//      서비스 요청: Notification -> user 등
//          Gateway를 거치지 않고 X-Internal-Token을 붙여서 온다. 이는 서비스끼리만 아는 비밀번호이다.

// 필터는 요청이 컨트롤러에 닿기 전에 차례로 지나가는 검사 단계이다.
//      InternalTokenFilter: /internal/** 경로일 때만 검사한다.
//          X-Internal-Token이 맞으면 내부 서비스라고 적힌 출입증(ROLE_INTERNAL)을 준다.
//          틀리거나 없으면 아무것도 하지 않고 그냥 보낸다. 핵심은 직접 쫓아내지 않는 것이다.
//          쫓아내는 작업은 SecurityConfig에서 authorizeHttpRequests가 차례로 규칙을 확인한 다음 수행한다.

//      GatewayHeaderAuthenticationFilter: 실질적인 server-user를 이용하기 위해 꼭 거쳐야 하는 경로이다.
//          사번과 역할이 둘 다 있으면 그 정보를 AuthenticatedUser 라는 객체에 담고, 출입증에 ROLE_ADMIN
//          과 같은 권한 도장을 찍는다.
//          헤더가 없거나 역할 값이 이상하면 출입증을 주지 않는다. 이번에도 쫓아내지 않고 그냥 보낸다.

// 필터에서 만들어진 출입증은 SecurityContext 보관함에 넣는다.
// SecurityContext는 요청 하나가 끝날 때까지 이 요청을 따라다니는 사물함이라고 생각하면 된다.
// SecurityConfig에서 이 사물함을 뒤져 출입증을 꺼내 보고, 요청이 끝나면 이 사물함은 비워진다.
// 세션을 사용하지 않는 STATELESS 방식이라, 매 요청마다 출입증을 새로 만든다.

// SecurityConfig에 도착하면 authorizeHttpRequests가 위에서부터 차례로 규칙을 확인한다.

//      /api/v1/user/auth/** 경로는 permitAll이므로 출입증 없이 누구나 들어올 수 있다.
//      /swagger/** 경로는 permitAll이므로 위와 동일하다.
//      /internal/** 경로는 hasRole("INTERNAL") 이므로 내부 서비스 출입증이 있어야 들어올 수 있다.
//      /api/v1/user/admin/** 경로는 heaRole("ADMIN") 이므로 관리자만 들어올 수 있다.
//      /api/v1/user/users/** 경로는 authenticated 이므로, 출입증이 있다면 누구나 들어올 수 있다.
//      그 외는 denyAll 이므로, 무조건 잠겨있다.

// 만약 출입증 자체가 없으면 401 UNAUTHENTICATED 응답을 띄우고,
// 출입증은 있으나 권한이 없다면 403 FORBIDDEN 응답을 띄운다.
// 예를 들어, 일반 직원(HQ_MANAGER)가 관리자 API를 부르면 403, 헤더 없이 부르면 401이 나오게 된다.
// 관리자가 /internal/** 을 불러도 403이다.
//      이 401, 403 응답은 GlobalExceptionHandler에 접근 전에 판단하기 때문에, 따로 에러를 직접 작성해야 한다.

// 위 과정이 끝나면 권한 확인이 끝나게 된다. 그래서 컨트롤러에 도달하면 들어온 요청이 ADMIN인지 등을 확인할 필요가 없게된다.
// 이 모든 과정의 전제조건은 헤더가 위조되지 않았다는 전제 하이다.
//      기본적으로 헤더는 누구나 위조해서 보낼 수 있다. 그러나 Gateway가 클라이언트에서 보낸 요청은 곧이곧대로 믿지 않고,
//      토큰에서 꺼낸 값으로 다시 넣는 작업을 수행한다.
//      또한 user 서비스는 외부에서 직접 접근할 수 없고, 항상 gateway를 거쳐야 한다.
//      이 과정으로 인해서 전달받은 헤더를 믿을 수 있게 된다.

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    @Value("${internal.token}")
    private String internalToken;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        SecurityErrorResponseWriter errorWriter = new SecurityErrorResponseWriter(objectMapper);

        http
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .sessionManagement(s -> s
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // 필터 추가 (Internal + GatewayHeader)
                .addFilterBefore(new InternalTokenFilter(internalToken),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new GatewayHeaderAuthenticationFilter(),
                        UsernamePasswordAuthenticationFilter.class)

                // 권한에 따른 경로 제한
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/user/auth/**").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html",
                                "/v3/api-docs/**", "/actuator/health").permitAll()
                        .requestMatchers("/internal/**").hasRole("INTERNAL")
                        .requestMatchers("/api/v1/user/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/user/users/**").authenticated()
                        .anyRequest().denyAll())

                // 예외처리 (GlobalHandler 전에 작동)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                errorWriter.write(res, CommonErrorCode.UNAUTHENTICATED))
                        .accessDeniedHandler((req, res, ex) ->
                                errorWriter.write(res, CommonErrorCode.FORBIDDEN)));

        return http.build();
    }
}
