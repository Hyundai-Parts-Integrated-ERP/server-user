package org.allright.serveruser.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

    // Spring이 제공하는 Redis 명령 도구.
    private final StringRedisTemplate redisTemplate;

    // 리프레시 토큰 저장
    // 사용자 당 1개 유지를 위해, 이미 있으면 덮어 씌운다.
    //      opsForValue(): 키 하나에 값 하나를 저장하는 가장 기본적인 방식을 사용하겠다고 명시
    //      .set(key, value, ttl): 키가 있으면 덮어쓰고, 없으면 새로 만든다.
    public void save(String employeeNumber, String token, long ttlSeconds) {
        redisTemplate.opsForValue()
                .set(key(employeeNumber), token, Duration.ofSeconds(ttlSeconds));
    }

    // Optional.ofNullable(): null일 수 있는 값을 Optional로 감싼다.
    // .get(key): key에 해당하는 value를 반환한다. 키가 없으면 null이 온다.
    public Optional<String> findByEmployeeNumber(String employeeNumber) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(employeeNumber)));
    }

    public void deleteByEmployeeNumber(String employeeNumber) {
        redisTemplate.delete(key(employeeNumber));
    }

    private String key(String employeeNumber) {
        return "refresh:" + employeeNumber;
    }
}
