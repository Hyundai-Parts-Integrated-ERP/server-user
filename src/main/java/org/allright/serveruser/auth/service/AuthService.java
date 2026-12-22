package org.allright.serveruser.auth.service;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.auth.dto.request.InitialPasswordRequest;
import org.allright.serveruser.auth.dto.request.LoginRequest;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.auth.exception.AuthErrorCode;
import org.allright.serveruser.global.exception.CommonErrorCode;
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
import java.util.UUID;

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

        if (user.isPasswordChangeRequired()) {
            log.info("로그인 토큰 미발급: 비밀번호 변경 필요 employeeNumber={}", user.getEmployeeNumber());
            return new LoginResult(null, user);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        String sessionId = UUID.randomUUID().toString();

        // 토큰을 만들고 새 세션으로 저장
        IssuedTokens tokens = createTokens(user, clientType, sessionId);
        refreshTokenRepository.save(user.getEmployeeNumber(), sessionId, tokens.refreshToken(),
                tokens.refreshExpiresIn());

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

        // 거의 동시에 같은 토큰으로 재발급을 요청하는 경우, 나중에 온 요청은 반환
        // 첫 번째 요청은 새 토큰을 받고, 두 번째 토믄은 이미 marked된 요청이 있어 409 에러.
        //      세션은 그대로라 로그아웃 되진 않는다.
        if (!refreshTokenRepository.markUsed(claims.getId())) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        String sessionId = jwtProvider.getSessionId(claims);
        String stored = refreshTokenRepository.find(employeeNumber, sessionId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID));

        // 이미 교체된 옛 토큰이 다시 들어온다면 탈취를 의심하고 저장된 토큰을 폐기한다.
        if (!stored.equals(refreshToken)) {
            refreshTokenRepository.delete(employeeNumber, sessionId);
            log.warn("리프레시 토큰 재사용 감지 employeeNumber={} client={}", employeeNumber, clientType);
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        User user = userRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID));

        // 정지된 계정이 토큰을 재발급 하는지 확인
        if (user.isSuspended()) {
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

        // 토큰을 만들고, 세션이 아직 남아 있을 때만 교체한다.
        IssuedTokens tokens = createTokens(user, clientType, sessionId);
        boolean replaced = refreshTokenRepository.replace(employeeNumber, sessionId,
                tokens.refreshToken(), tokens.refreshExpiresIn());

        // 재발급하는 사시에 정지나 비밀번호 변경 등으로 세션이 폐기된 경우 저장하지 않는다.
        if (!replaced) {
            log.info("토큰 재발급 거부: 이미 폐기된 세션 employeeNumber={}", employeeNumber);
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        log.info("토큰 재발급 employeeNumber={} client={}", employeeNumber, clientType);
        return tokens;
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

            String sessionId = jwtProvider.getSessionId(claims);
            refreshTokenRepository.delete(claims.getSubject(), sessionId);
            log.info("로그아웃 employeeNumber={} client={}", claims.getSubject(), clientType);

        } catch (BusinessException e) {
            log.info("로그아웃 요청의 토큰이 이미 유효하지 않음");
        }
    }

    // access, refresh 토큰을 만든다. refresh는 Redis에 저장한다.
    private IssuedTokens createTokens(User user, ClientType clientType, String sessionId) {
        String accessToken = createAccessToken(user);
        String refreshToken = jwtProvider.createRefreshToken(
                user.getEmployeeNumber(), clientType, sessionId);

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
