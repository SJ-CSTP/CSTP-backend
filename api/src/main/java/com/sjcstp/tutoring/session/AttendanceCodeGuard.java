package com.sjcstp.tutoring.session;

import com.sjcstp.tutoring.common.ApiException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** 4자리 코드를 하나씩 대입하지 못하게, 한 튜티가 5번 틀리면 1분 막는다. 팀을 잠근 상태에서 부른다. */
@Component
@RequiredArgsConstructor
class AttendanceCodeGuard {
    private static final int MAX_FAILURES = 5;
    private static final Duration BLOCK = Duration.ofMinutes(1);
    private static final Duration KEEP = Duration.ofHours(12);

    private final StringRedisTemplate redis;

    void check(long sessionId, long userId, boolean correct) {
        var failures = "attendance:failures:" + sessionId + ":" + userId;
        var blocked = "attendance:blocked:" + sessionId + ":" + userId;
        // 막힌 동안에는 맞는 코드도 받지 않아야 맞았는지 알 수 없다
        if (redis.hasKey(blocked)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", "출석 코드를 여러 번 틀렸습니다. 1분 뒤에 다시 시도해 주세요.");
        }
        if (correct) return;
        var count = redis.opsForValue().increment(failures);
        redis.expire(failures, KEEP);
        if (count >= MAX_FAILURES) {
            redis.opsForValue().set(blocked, "1", BLOCK);
            redis.delete(failures);
        }
        throw ApiException.badRequest("INVALID_ATTENDANCE_CODE", "출석 코드가 올바르지 않습니다.");
    }
}
