package org.allright.serveruser.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.dto.LoginRequest;
import org.allright.serveruser.dto.LoginResponse;
import org.allright.serveruser.entity.User;
import org.allright.serveruser.entity.UserStatus;
import org.allright.serveruser.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.jwt.JwtProvider;
import org.allright.serveruser.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;

    @Transactional
    public LoginResponse login(LoginRequest req) {

        User user = userRepository.findByEmployeeNumber(req.employeeNumber())
                .orElseThrow(() -> {
                    log.warn("로그인 실패: 사번 없음 employeeNumber={}", req.employeeNumber());
                    return new BusinessException(UserErrorCode.INVALID_CREDENTIALS);
                });

        boolean matches = passwordEncoder.matches(req.password(), user.getPassword());
        log.warn("비밀번호 비교 결과 employeeNumber={} matches={}", user.getEmployeeNumber(), matches);

        if (!matches) {
            throw new BusinessException(UserErrorCode.INVALID_CREDENTIALS);
        }

        // 정지 계정 확인
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new BusinessException(UserErrorCode.ACCOUNT_SUSPENDED);
        }

        String accessToken = jwtProvider.createAccessToken(
                user.getEmployeeNumber(),
                user.getRole().name(),
                user.getTenancyType().name(),
                user.getTenancyCode()
        );

        user.updateLastLogin();
        log.info("로그인 성공 employeeNumber={}", user.getEmployeeNumber());

        return LoginResponse.of(accessToken, user);
    }
}
