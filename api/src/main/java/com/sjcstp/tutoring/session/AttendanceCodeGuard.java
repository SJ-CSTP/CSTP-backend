package com.sjcstp.tutoring.session;

import com.sjcstp.tutoring.common.ApiException;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** 4자리 코드를 하나씩 대입하지 못하게, 한 튜티가 5번 틀리면 1분 막는다. */
@Component
@RequiredArgsConstructor
class AttendanceCodeGuard {
    private static final int MAX_FAILURES = 5;
    private static final Duration BLOCK = Duration.ofMinutes(1);
    private static final Duration KEEP = Duration.ofHours(12);

    /** 막혔으면 0, 아니면 1. 한꺼번에 와도 정한 횟수까지만 확인해 주도록 한 번에 한다. */
    private static final RedisScript<Long> CHECK = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[2]) == 1 then return 0 end
            if ARGV[1] == '1' then return 1 end
            if redis.call('INCR', KEYS[1]) >= tonumber(ARGV[2]) then
                redis.call('SET', KEYS[2], '1', 'PX', ARGV[3])
                redis.call('DEL', KEYS[1])
            else
                redis.call('PEXPIRE', KEYS[1], ARGV[4])
            end
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;

    /** Redis 가 느려도 다른 일을 막지 않게 트랜잭션과 팀 잠금 밖에서 부른다. */
    void check(long sessionId, long userId, boolean correct) {
        var id = sessionId + ":" + userId;
        var allowed = redis.execute(CHECK, List.of("attendance:failures:" + id, "attendance:blocked:" + id),
                correct ? "1" : "0", String.valueOf(MAX_FAILURES), String.valueOf(BLOCK.toMillis()), String.valueOf(KEEP.toMillis()));
        // 막힌 동안에는 맞는 코드도 받지 않아야 맞았는지 알 수 없다
        if (allowed == 0) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", "출석 코드를 여러 번 틀렸습니다. 1분 뒤에 다시 시도해 주세요.");
        }
        if (!correct) throw ApiException.badRequest("INVALID_ATTENDANCE_CODE", "출석 코드가 올바르지 않습니다.");
    }
}
