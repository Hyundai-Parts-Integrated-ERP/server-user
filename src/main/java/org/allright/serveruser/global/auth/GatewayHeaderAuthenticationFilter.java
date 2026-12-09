package org.allright.serveruser.global.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.WorkContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class GatewayHeaderAuthenticationFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws ServletException, IOException {

        String employeeNumber = request.getHeader(AuthHeaders.EMPLOYEE_NUMBER);
        String role = request.getHeader(AuthHeaders.ROLE);

        if (employeeNumber != null && !employeeNumber.isBlank()
                && role != null && !role.isBlank()) {
            try {
                AuthenticatedUser user = new AuthenticatedUser(
                        employeeNumber,
                        Role.valueOf(role),
                        parseEnum(TenancyType.class, request.getHeader(AuthHeaders.TENANCY_TYPE)),
                        request.getHeader(AuthHeaders.TENANCY_CODE),
                        parseEnum(WorkContext.class, request.getHeader(AuthHeaders.WORK_CONTEXT))
                );

                var authentication = new UsernamePasswordAuthenticationToken(
                        user, null, List.of(
                                new SimpleGrantedAuthority("ROLE_" + user.role().name()))
                );

                 SecurityContextHolder.getContext().setAuthentication(authentication);

            } catch (IllegalArgumentException e) {
                // 알 수 없는 역할 값이면 인증하지 않은 상태로 판단, 401
                SecurityContextHolder.clearContext();
            }
        }

        chain.doFilter(request, response);
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        return value != null && !value.isBlank() ? Enum.valueOf(type, value) : null;
    }
}
