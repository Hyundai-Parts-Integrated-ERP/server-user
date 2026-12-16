package org.allright.serveruser.auth.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.auth.exception.AuthErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtProvider {

    private final SecretKey key;
    private final long accessTokenValidityMs;
    private final long refreshTokenValidityMs;

    public JwtProvider(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-validity.ms}") long accessTokenValidityMs,
            @Value("${jwt.refresh-token-validity.ms}") long refreshTokenValidityMs
    ) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.accessTokenValidityMs = accessTokenValidityMs;
        this.refreshTokenValidityMs = refreshTokenValidityMs;
    }

    // 토큰 생성
    public String createAccessToken(
            String employeeNumber,
            String role,
            String tenancyType,
            String tenancyCode,
            String workContext
    ) {
        Date now = new Date();

        return Jwts.builder()
                .subject(employeeNumber)
                .claim("type", "access")
                .claim("role", role)
                .claim("tenancyType", tenancyType)
                .claim("tenancyCode", tenancyCode)
                .claim("workContext", workContext)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + accessTokenValidityMs))
                .signWith(key)
                .compact()
                ;
    }

    public String createRefreshToken(
            String employeeNumber,
            ClientType clientType,
            String sessionId
    ) {
        Date now = new Date();

        return Jwts.builder()
                .subject(employeeNumber)
                .id(UUID.randomUUID().toString())
                .claim("type", "refresh")
                .claim("client", clientType.name())
                .claim("sid", sessionId)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + refreshTokenValidityMs))
                .signWith(key)
                .compact()
                ;
    }

    public boolean isRefreshToken(Claims claims) {
        return "refresh".equals(claims.get("type", String.class));
    }

    // 토큰에서 Claim 정보 추출. 토큰 검증 포함
    public Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload()
                    ;
        } catch (ExpiredJwtException e) {
            throw new BusinessException(AuthErrorCode.TOKEN_EXPIRED, e);       // 만료
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(CommonErrorCode.UNAUTHENTICATED, e);   // 위조, 형식 오류
        }
    }

    public ClientType getClientType(Claims claims) {
        String client = claims.get("client", String.class);
        if (client == null) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        return ClientType.valueOf(client);
    }

    public String getSessionId(Claims claims) {
        String sessionId = claims.get("sid", String.class);
        if (sessionId == null) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        return sessionId;
    }

    public long getAccessTokenValiditySeconds() { return accessTokenValidityMs / 1000; }
    public long getRefreshTokenValiditySeconds() { return refreshTokenValidityMs / 1000; }
}
