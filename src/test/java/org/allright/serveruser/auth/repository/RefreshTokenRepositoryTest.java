package org.allright.serveruser.auth.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RefreshTokenRepository 단위 테스트.
 * - Redis 없이, 의도한 키와 명령(SET NX / SET XX 등)을 보내는지만 확인한다.
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenRepositoryTest {

    private static final String SESSIONS_KEY = "refresh:sessions:HQ001";
    private static final String TOKEN_KEY = "refresh:HQ001:session-1";
    private static final long TTL_SECONDS = 604_800L;
    private static final Duration TTL = Duration.ofSeconds(TTL_SECONDS);

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private SetOperations<String, String> setOperations;

    private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        lenient().when(redisTemplate.opsForSet()).thenReturn(setOperations);
        refreshTokenRepository = new RefreshTokenRepository(redisTemplate);
    }

    @Test
    @DisplayName("save: 세션 키에 토큰을 저장하고, 세션 목록에 추가하며 목록의 만료 시간을 연장한다")
    void 저장() {
        refreshTokenRepository.save("HQ001", "session-1", "token", TTL_SECONDS);

        verify(valueOperations).set(TOKEN_KEY, "token", TTL);
        verify(setOperations).add(SESSIONS_KEY, "session-1");
        verify(redisTemplate).expire(SESSIONS_KEY, TTL);
    }

    @Test
    @DisplayName("replace: 세션이 남아 있으면 토큰을 교체하고 true를 반환한다")
    void 교체_성공() {
        when(valueOperations.setIfPresent(TOKEN_KEY, "new-token", TTL)).thenReturn(true);

        assertThat(refreshTokenRepository.replace("HQ001", "session-1", "new-token", TTL_SECONDS)).isTrue();
        verify(redisTemplate).expire(SESSIONS_KEY, TTL);
    }

    @Test
    @DisplayName("replace: 이미 폐기된 세션이면 false를 반환한다")
    void 교체_실패() {
        when(valueOperations.setIfPresent(TOKEN_KEY, "new-token", TTL)).thenReturn(false);

        assertThat(refreshTokenRepository.replace("HQ001", "session-1", "new-token", TTL_SECONDS)).isFalse();
    }

    @Test
    @DisplayName("markUsed: 같은 토큰은 처음 한 번만 true를 반환한다")
    void 사용_표시() {
        when(valueOperations.setIfAbsent("refresh:used:token-id", "1", Duration.ofSeconds(10)))
                .thenReturn(true, false);

        assertThat(refreshTokenRepository.markUsed("token-id")).isTrue();
        assertThat(refreshTokenRepository.markUsed("token-id")).isFalse();
    }

    @Test
    @DisplayName("delete: 해당 세션의 토큰만 지우고 세션 목록에서 제거한다")
    void 세션_삭제() {
        refreshTokenRepository.delete("HQ001", "session-1");

        verify(redisTemplate).delete(TOKEN_KEY);
        verify(setOperations).remove(SESSIONS_KEY, "session-1");
    }

    @Test
    @DisplayName("deleteAll: 목록에 있는 모든 세션의 토큰과 목록을 함께 지운다")
    void 전체_삭제() {
        when(setOperations.members(SESSIONS_KEY))
                .thenReturn(new LinkedHashSet<>(List.of("session-1", "session-2")));

        refreshTokenRepository.deleteAll("HQ001");

        verify(redisTemplate).delete(List.of(SESSIONS_KEY, TOKEN_KEY, "refresh:HQ001:session-2"));
    }
}
