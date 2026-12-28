package com.sjcstp.tutoring.auth;

import com.sjcstp.tutoring.auth.portal.PortalStudent;
import com.sjcstp.tutoring.common.Tokens;
import com.sjcstp.tutoring.config.AppProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** 재학생 인증 결과를 가입할 때까지 잠깐 보관한다. */
@Component
@RequiredArgsConstructor
class VerificationStore {
    record Verification(PortalStudent student, Instant expiresAt) {}

    private final StringRedisTemplate redis;
    private final JsonMapper mapper;
    private final AppProperties properties;
    private final Clock clock;

    String create(PortalStudent student) {
        var token = Tokens.random();
        put(token, new Verification(student, clock.instant().plus(properties.verificationTokenTtl())));
        return token;
    }

    Optional<Verification> find(String token) {
        return read(redis.opsForValue().get(key(token)));
    }

    /** 동시에 여러 번 불러도 한 번만 값을 돌려준다. */
    Optional<Verification> consume(String token) {
        return read(redis.opsForValue().getAndDelete(key(token)));
    }

    /** 가입에 실패해 다시 쓸 수 있게 되돌린다. 만료 시각은 그대로다. */
    void put(String token, Verification verification) {
        var ttl = Duration.between(clock.instant(), verification.expiresAt());
        if (ttl.isPositive()) redis.opsForValue().set(key(token), mapper.writeValueAsString(verification), ttl);
    }

    private Optional<Verification> read(String json) {
        return Optional.ofNullable(json)
                .map(j -> mapper.readValue(j, Verification.class))
                .filter(v -> v.expiresAt().isAfter(clock.instant()));
    }

    private static String key(String token) {
        return "verification:" + Tokens.hash(token);
    }
}
