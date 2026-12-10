package org.allright.serveruser.global.util;

import org.allright.serveruser.auth.domain.ClientType;

public final class UserAgentParser {

    public static String describe(ClientType clientType, String userAgent) {
        if (clientType == ClientType.APP) return "모바일 앱";
        if (userAgent == null) return "알 수 없음";
        return browser(userAgent) + " / " + os(userAgent);
    }

    private static String browser(String userAgent) {
        if (userAgent.contains("Edg/")) return "Edge";
        if (userAgent.contains("Whale/")) return "Whale";
        if (userAgent.contains("Chrome/")) return "Chrome";
        if (userAgent.contains("Firefox/")) return "Firefox";
        if (userAgent.contains("Safari/")) return "Safari";
        return "기타 브라우저";
    }

    private static String os(String userAgent) {
        if (userAgent.contains("Windows")) return "Windows";
        if (userAgent.contains("iPhone") || userAgent.contains("iPad")) return "iOS";
        if (userAgent.contains("Mac OS X")) return "macOS";
        if (userAgent.contains("Android")) return "Android";
        if (userAgent.contains("Linux")) return "Linux";
        return "기타 OS";
    }
}
