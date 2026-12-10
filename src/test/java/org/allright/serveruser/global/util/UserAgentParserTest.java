package org.allright.serveruser.global.util;

import org.allright.serveruser.auth.domain.ClientType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

class UserAgentParserTest {
    @ParameterizedTest(name = "{1}")
    @CsvSource(delimiter = '|', value = {
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 | Chrome / macOS",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 | Chrome / Windows",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0 | Edge / Windows",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Whale/4.29.282.14 Safari/537.36 | Whale / Windows",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0 | Firefox / Windows",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15 | Safari / macOS",
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1 | Safari / iOS",
            "Mozilla/5.0 (Linux; Android 14; SM-S921N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 | Chrome / Android",
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 | Chrome / Linux"
    })
    @DisplayName("웹 로그인은 User-Agent에서 브라우저와 OS를 구분한다")
    void 웹_UA_파싱(String userAgent, String expected) {
        assertThat(UserAgentParser.describe(ClientType.WEB, userAgent)).isEqualTo(expected);
    }

    @Test
    @DisplayName("앱 로그인은 User-Agent와 관계없이 모바일 앱으로 표시한다")
    void 앱_로그인() {
        assertThat(UserAgentParser.describe(ClientType.APP, "Dart/3.5 (dart:io)")).isEqualTo("모바일 앱");
        assertThat(UserAgentParser.describe(ClientType.APP, null)).isEqualTo("모바일 앱");
    }

    @Test
    @DisplayName("웹 로그인인데 User-Agent가 없으면 알 수 없음으로 표시한다")
    void UA_없음() {
        assertThat(UserAgentParser.describe(ClientType.WEB, null)).isEqualTo("알 수 없음");
    }

    @Test
    @DisplayName("알아볼 수 없는 User-Agent는 기타로 표시한다")
    void 알_수_없는_UA() {
        assertThat(UserAgentParser.describe(ClientType.WEB, "curl/8.7.1")).isEqualTo("기타 브라우저 / 기타 OS");
    }
}