package org.allright.serveruser.auth.service.dto;

import org.allright.serveruser.user.domain.User;

public record LoginResult(IssuedTokens tokens, User user) { }
