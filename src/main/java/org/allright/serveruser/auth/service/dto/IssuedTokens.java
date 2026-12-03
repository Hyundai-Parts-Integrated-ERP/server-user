package org.allright.serveruser.auth.service.dto;

import org.allright.serveruser.auth.domain.ClientType;

public record IssuedTokens(
        String accessToken,
        String refreshToken,
        ClientType clientType,
        long expiresIn,
        long refreshExpiresIn
) { }
