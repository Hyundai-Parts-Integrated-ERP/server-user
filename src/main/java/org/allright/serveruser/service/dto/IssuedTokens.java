package org.allright.serveruser.service.dto;

import org.allright.serveruser.entity.ClientType;

public record IssuedTokens(
        String accessToken,
        String refreshToken,
        ClientType clientType,
        long expiresIn,
        long refreshExpiresIn
) { }
