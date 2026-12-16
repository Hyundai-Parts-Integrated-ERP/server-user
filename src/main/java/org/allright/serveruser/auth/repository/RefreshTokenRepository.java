package org.allright.serveruser.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

    // Spring이 제공하는 Redis 명령 도구.
    private final StringRedisTemplate redisTemplate;

    // 리프레시 토큰 저장: 세션당 1개
    //      .opsFor...: operation for ... 에 대한 준말로, "~~에 대한 작업" 이라는 뜻이다.
    //          .opsForValue(): 키 하나에 값 하나. 자바로 치면 Map<String, String>
    //          .opsForSet(): 키 하나에 중복 없는 값 여러개. 자바로 치면 Map<String, Set<String>>
    //          .set(key, value, ttl): 키가 있으면 덮어쓰고, 없으면 새로 만든다.

    // 문법 예시
    //      opsForValue().set(key, value, ttl): 저장하고, ttl이 지나면 자동 삭제. 있으면 덮어쓴다.
    //      opsForValue().get(key): 조회. 없으면 null
    //      opsForValue().setIfAbsent(key, value, ttl): 없을 때만 저장. 저장했으면 true
    //      opsForSet().add(key, value): 목록에 추가. 이미 있으면 그대로
    //      opsForSet().remove(key, value): 목록에서 하나 제거
    //      expire(key, ttl): 키의 만료 시간을 다시 설정
    //      delete(key): 키 삭제
    public void save(String employeeNumber, String sessionId, String token, long ttlSeconds) {
        // 목록의 만료시간 연장: 목록이 토큰보다 먼저 사라지면 살아있는 세션을 찾지 못할 수도 있다.
        Duration ttl = Duration.ofSeconds(ttlSeconds);

        redisTemplate.opsForSet().add(sessionsKey(employeeNumber), sessionId);
        redisTemplate.expire(sessionsKey(employeeNumber), ttl);
        redisTemplate.opsForValue().set(key(employeeNumber, sessionId), token, ttl);
    }

    // Optional.ofNullable(): null일 수 있는 값을 Optional로 감싼다.
    public Optional<String> find(String employeeNumber, String sessionId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(employeeNumber, sessionId)));
    }

    public void delete(String employeeNumber, String sessionId) {
        redisTemplate.delete(key(employeeNumber, sessionId));
        redisTemplate.opsForSet().remove(sessionsKey(employeeNumber), sessionId);
    }

    public void deleteAll(String employeeNumber) {
        Set<String> sessionIds = redisTemplate.opsForSet().members(sessionsKey(employeeNumber));

        List<String> keys = new ArrayList<>();
        keys.add(sessionsKey(employeeNumber));
        if (sessionIds != null) {
            sessionIds.forEach(id -> keys.add(key(employeeNumber, id)));
        }

        redisTemplate.delete(keys);
    }

    // 동시 요청 막기
    // 탭 2개가 같은 토큰으로 거의 동시에 재발급을 요청하는 경우를 막기 위해, "해당 토큰은 사용되었다"고 마크한다.
    // 도장은 먼저 온 하나만 찍을 수 있다.
    // mark는 10초 간격을 두어, mark가 사라진 후에 다시 이전 토큰으로 요청이 들어온다면 저장된 토큰과 다르므로 폐기
    public boolean markUsed(String tokenId) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue()
                .setIfAbsent("refresh:used:" + tokenId, "1", Duration.ofSeconds(10)));
    }

    // 재발급하는 사이에 정지나 비밀번호 변경 등으로 세션이 폐기된 경우를 방지하기 위한 확인 작업
    // 세션이 있을때만(Present) 저장한다. 세션이 폐기된 경우 따로 저장하지 않고 false를 반환하게 한다.
    public boolean replace(String employeeNumber, String sessionId, String token, long ttlSeconds) {
        Duration ttl = Duration.ofSeconds(ttlSeconds);
        redisTemplate.expire(sessionsKey(employeeNumber), ttl);
        return Boolean.TRUE.equals(redisTemplate.opsForValue()
                .setIfPresent(key(employeeNumber, sessionId), token, ttl));
    }

    private String key(String employeeNumber, String sessionId) {
        return "refresh:" + employeeNumber + ":" + sessionId;
    }

    private String sessionsKey(String employeeNumber) {
        return "refresh:sessions:" + employeeNumber;
    }
}
