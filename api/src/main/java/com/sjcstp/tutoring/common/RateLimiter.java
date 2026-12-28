package com.sjcstp.tutoring.common;

import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** 정해진 시간 동안의 시도 횟수를 Redis 로 센다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimiter {
    // 증가와 만료 설정이 나뉘면 만료 없는 키가 남을 수 있어 한 번에 한다
    private static final RedisScript<Long> INCREMENT = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return n
            """, Long.class);

    private final StringRedisTemplate redis;

    /** 이번 시도를 세고, limit 을 넘으면 429 로 막는다. */
    public void check(String name, String key, int limit, Duration window) {
        var count = redis.execute(INCREMENT, List.of("rate:" + name + ":" + key), String.valueOf(window.toMillis()));
        if (count > limit) throw ApiException.tooManyAttempts();
    }

    /** check 와 같지만 Redis 가 응답하지 않으면 세지 않고 받는다. 막는 것보다 받는 것이 중요한 일에 쓴다. */
    public void checkIfAvailable(String name, String key, int limit, Duration window) {
        try {
            check(name, key, limit, window);
        } catch (DataAccessException e) {
            log.warn("횟수를 세지 못해 그냥 받음: {}, {}", name, e.toString());
        }
    }
}
