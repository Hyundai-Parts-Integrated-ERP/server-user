package org.allright.serveruser.service.dto;

import org.allright.serveruser.entity.User;

public record LoginResult(IssuedTokens tokens, User user) { }
