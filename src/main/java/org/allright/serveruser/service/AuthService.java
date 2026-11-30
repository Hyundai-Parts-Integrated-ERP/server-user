package org.allright.serveruser.service;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.dto.LoginRequest;
import org.allright.serveruser.dto.LoginResponse;
import org.allright.serveruser.dto.RefreshRequest;
import org.allright.serveruser.dto.TokenResponse;
import org.allright.serveruser.entity.User;
import org.allright.serveruser.entity.UserStatus;
import org.allright.serveruser.exception.UserErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.jwt.JwtProvider;
import org.allright.serveruser.repository.RefreshTokenRepository;
import org.allright.serveruser.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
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

        String accessToken = createAccessToken(user);
        String refreshToken = jwtProvider.createRefreshToken(user.getEmployeeNumber());

        refreshTokenRepository.save(user.getEmployeeNumber(), refreshToken,
                jwtProvider.getRefreshTokenValiditySeconds());

        user.updateLastLogin();
        log.info("로그인 성공 employeeNumber={}", user.getEmployeeNumber());

        return LoginResponse.of(
                accessToken,
                refreshToken,
                jwtProvider.getAccessTokenValiditySeconds(),
                jwtProvider.getRefreshTokenValiditySeconds(),
                user
        );
    }

    @Transactional(readOnly = true)     // DB는 사용자 조회만 한다.
    public TokenResponse refresh(RefreshRequest req) {
        Claims claims = parseRefreshClaims(req.refreshToken());
        String employeeNumber = claims.getSubject();

        String stored = refreshTokenRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.REFRESH_TOKEN_INVALID));

        // 이미 교체된 옛 토큰이 다시 들어온다면 탈취를 의심하고 저장된 토큰을 폐기한다.
        if (!stored.equals(req.refreshToken())) {
            refreshTokenRepository.deleteByEmployeeNumber(employeeNumber);
            log.warn("리프레시 토큰 재사용 감지 employeeNumber={}", employeeNumber);
            throw new BusinessException(UserErrorCode.REFRESH_TOKEN_INVALID);
        }

        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(UserErrorCode.REFRESH_TOKEN_INVALID));

        if (user.getStatus() == UserStatus.SUSPENDED) {
            refreshTokenRepository.deleteByEmployeeNumber(employeeNumber);
            log.info("정지 계정의 토큰 재발급 거부 employeeNumber={}", employeeNumber);
            throw new BusinessException(UserErrorCode.ACCOUNT_SUSPENDED);
        }

        String newAccessToken = createAccessToken(user);
        String newRefreshToken = jwtProvider.createRefreshToken(employeeNumber);

        refreshTokenRepository.save(employeeNumber, newRefreshToken,
                jwtProvider.getRefreshTokenValiditySeconds());

        log.info("토큰 재발급 employeeNumber={}", employeeNumber);

        return TokenResponse.of(newAccessToken, newRefreshToken,
                jwtProvider.getAccessTokenValiditySeconds(),
                jwtProvider.getRefreshTokenValiditySeconds());
    }

    @Transactional
    public void logout(RefreshRequest req) {
        try {
            Claims claims = parseRefreshClaims(req.refreshToken());
            refreshTokenRepository.deleteByEmployeeNumber(claims.getSubject());
            log.info("로그아웃 employeeNumber={}", claims.getSubject());
        } catch (BusinessException e) {
            log.info("로그아웃 요청의 토큰이 이미 유효하지 않음");
        }
    }

    private String createAccessToken(User user) {
        return jwtProvider.createAccessToken(
                user.getEmployeeNumber(),
                user.getRole().name(),
                user.getTenancyType().name(),
                user.getTenancyCode()
        );
    }

    private Claims parseRefreshClaims(String token) {
        try {
            Claims claims = jwtProvider.parseClaims(token);
            if (!jwtProvider.isRefreshToken(claims)) {
                throw new BusinessException(UserErrorCode.REFRESH_TOKEN_INVALID);
            }

            return claims;
        } catch (BusinessException e) {
            throw new BusinessException(UserErrorCode.REFRESH_TOKEN_INVALID, e);
        }
    }
}
