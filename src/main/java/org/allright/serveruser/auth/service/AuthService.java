package org.allright.serveruser.auth.service;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.auth.dto.InitialPasswordRequest;
import org.allright.serveruser.auth.dto.LoginRequest;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.auth.exception.AuthErrorCode;
import org.allright.serveruser.user.domain.LoginHistory;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.auth.jwt.JwtProvider;
import org.allright.serveruser.auth.repository.RefreshTokenRepository;
import org.allright.serveruser.user.exception.UserErrorCode;
import org.allright.serveruser.user.repository.LoginHistoryRepository;
import org.allright.serveruser.user.repository.UserRepository;
import org.allright.serveruser.auth.service.dto.IssuedTokens;
import org.allright.serveruser.auth.service.dto.LoginResult;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginHistoryRepository loginHistoryRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;

    private final Clock clock;

    // clientType: 로그인한 클라이언트 (WEB, APP)
    @Transactional
    public LoginResult login(LoginRequest req, ClientType clientType, String userAgent) {

        User user = userRepository.findByEmployeeNumber(req.employeeNumber())
                .orElseThrow(() -> {
                    log.warn("로그인 실패: 사번 없음 employeeNumber={}", req.employeeNumber());
                    return new BusinessException(AuthErrorCode.INVALID_CREDENTIALS);
                });

        // 비밀번호 검증
        if (!passwordEncoder.matches(req.password(), user.getPassword())) {
            log.warn("로그인 실패: 비밀번호 불일치 employeeNumber={}", user.getEmployeeNumber());
            throw new BusinessException(AuthErrorCode.INVALID_CREDENTIALS);
        }

        // 정지 계정 확인
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new BusinessException(AuthErrorCode.ACCOUNT_SUSPENDED);
        }

        // 임시 비밀번호를 변경하지 않은 계정은 토큰 발급 제한
        if (user.isPasswordChangeRequired()) {
            log.info("로그인 거부: 비밀번호 변경 필요 employeeNumber={}", user.getEmployeeNumber());
            throw new BusinessException(AuthErrorCode.PASSWORD_CHANGE_REQUIRED);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);

        IssuedTokens tokens = issueTokens(user, clientType);

        user.updateLastLogin(now);
        loginHistoryRepository.save(LoginHistory.of(user, clientType, userAgent, now));
        log.info("로그인 성공 employeeNumber={} client={}", user.getEmployeeNumber(), clientType);

        return new LoginResult(tokens, user);
    }

    // 리프레시 토큰으로 토큰 재발급
    // expectedClient: 클라이언트 구분 (쿠키는 WEB, 본문 응답은 APP)
    @Transactional(readOnly = true)     // DB는 사용자 조회만 한다.
    public IssuedTokens refresh(String refreshToken, ClientType expectedClient) {
        Claims claims = parseRefreshClaims(refreshToken);
        String employeeNumber = claims.getSubject();
        ClientType clientType = jwtProvider.getClientType(claims);

        // 웹 토큰을 본문으로 보내는 경우, 앱 토큰을 쿠키로 보내는 경우 검증
        if (clientType != expectedClient) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        String stored = refreshTokenRepository.find(employeeNumber, clientType)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID));

        // 이미 교체된 옛 토큰이 다시 들어온다면 탈취를 의심하고 저장된 토큰을 폐기한다.
        if (!stored.equals(refreshToken)) {
            refreshTokenRepository.deleteAll(employeeNumber);
            log.warn("리프레시 토큰 재사용 감지 employeeNumber={} client={}", employeeNumber, clientType);
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID));

        // 정지된 계정이 토큰을 재발급 하는지 확인
        if (user.getStatus() == UserStatus.SUSPENDED) {
            refreshTokenRepository.deleteAll(employeeNumber);
            log.info("정지 계정의 토큰 재발급 거부 employeeNumber={}", employeeNumber);
            throw new BusinessException(AuthErrorCode.ACCOUNT_SUSPENDED);
        }

        // 임시 비밀번호를 변경하지 않은 계정은 토큰 발급 제한
        if (user.isPasswordChangeRequired()) {
            refreshTokenRepository.deleteAll(employeeNumber);
            log.info("토큰 재발급 거부: 비밀번호 변경 필요 employeeNumber={}", employeeNumber);
            throw new BusinessException(AuthErrorCode.PASSWORD_CHANGE_REQUIRED);
        }

        log.info("토큰 재발급 employeeNumber={} client={}", employeeNumber, clientType);
        return issueTokens(user, clientType);
    }

    // 로그아웃
    // DB를 건들지 않고 Redis만 접근하므로 트랜잭션 불필요
    public void logout(String refreshToken, ClientType expectedClient) {
        try {
            Claims claims = parseRefreshClaims(refreshToken);
            ClientType clientType = jwtProvider.getClientType(claims);

            if (clientType != expectedClient) {
                log.info("로그아웃 클라이언트 불일치 employeeNumber={} token={} endpoint={}",
                        claims.getSubject(), clientType, expectedClient);

                return;
            }

            refreshTokenRepository.delete(claims.getSubject(), clientType);
            log.info("로그아웃 employeeNumber={} client={}", claims.getSubject(), clientType);

        } catch (BusinessException e) {
            log.info("로그아웃 요청의 토큰이 이미 유효하지 않음");
        }
    }

    // access, refresh 토큰을 만든다. refresh는 Redis에 저장한다.
    private IssuedTokens issueTokens(User user, ClientType clientType) {
        String accessToken = createAccessToken(user);
        String refreshToken = jwtProvider.createRefreshToken(user.getEmployeeNumber(), clientType);

        refreshTokenRepository.save(user.getEmployeeNumber(), clientType, refreshToken,
                jwtProvider.getRefreshTokenValiditySeconds());

        return new IssuedTokens(accessToken, refreshToken, clientType,
                jwtProvider.getAccessTokenValiditySeconds(),
                jwtProvider.getRefreshTokenValiditySeconds());
    }

    private String createAccessToken(User user) {
        return jwtProvider.createAccessToken(
                user.getEmployeeNumber(),
                user.getRole().name(),
                user.getTenancyType().name(),
                user.getTenancyCode(),
                user.getWorkContext() != null ? user.getWorkContext().name() : null
        );
    }

    private Claims parseRefreshClaims(String token) {
        try {
            Claims claims = jwtProvider.parseClaims(token);
            if (!jwtProvider.isRefreshToken(claims)) {
                throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
            }

            return claims;
        } catch (BusinessException e) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, e);
        }
    }

    @Transactional
    public void changeInitialPassword(InitialPasswordRequest req) {
        User user = userRepository.findByEmployeeNumber(req.employeeNumber())
                .orElseThrow(() -> {
                    log.warn("초기 비밀번호 변경 실패: 사번 없음 employeeNumber={}", req.employeeNumber());
                    return new BusinessException(AuthErrorCode.INVALID_CREDENTIALS);
                });

        // 비밀번호 검증
        if (!passwordEncoder.matches(req.currentPassword(), user.getPassword())) {
            log.warn("비밀번호 변경 실패: 비밀번호 불일치 employeeNumber={}", user.getEmployeeNumber());
            throw new BusinessException(AuthErrorCode.INVALID_CREDENTIALS);
        }

        // 정지된 계정 확인
        if (user.getStatus() == UserStatus.SUSPENDED) {
            log.info("정지 계정의 비밀번호 변경 거부 employeeNumber={}", user.getEmployeeNumber());
            throw new BusinessException(AuthErrorCode.ACCOUNT_SUSPENDED);
        }

        // PENDING이 아닐 경우
        if (!user.isPasswordChangeRequired()) {
            log.info("초기 비밀번호 변경 거부: PENDING 아님 employeeNumber={} status={}",
                    user.getEmployeeNumber(), user.getStatus());
            throw new BusinessException(AuthErrorCode.PASSWORD_CHANGE_NOT_REQUIRED);
        }

        // 새 비밀번호 중복
        if (passwordEncoder.matches(req.newPassword(), user.getPassword())) {
            log.info("초기 비밀번호 변경 거부: 기존 비밀번호와 동일 employeeNumber={}", user.getEmployeeNumber());
            throw new BusinessException(UserErrorCode.SAME_AS_CURRENT_PASSWORD);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        user.changePassword(passwordEncoder.encode(req.newPassword()), now);

        refreshTokenRepository.deleteAll(user.getEmployeeNumber());

        log.info("최초 비밀번호 변경 성공 employeeNumber={}", user.getEmployeeNumber());
    }
}
