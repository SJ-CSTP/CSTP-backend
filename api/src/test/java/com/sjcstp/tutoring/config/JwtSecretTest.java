package com.sjcstp.tutoring.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class JwtSecretTest {
    private static final String EXAMPLE = "change-me-to-a-long-random-string-at-least-32-bytes";

    private static void start(String profiles, String secret) {
        var env = new MockEnvironment();
        if (!profiles.isEmpty()) env.setActiveProfiles(profiles.split(","));
        var jwt = new AppProperties.Jwt(secret, Duration.ofMinutes(30));
        new SecurityConfig().jwtEncoder(new AppProperties(false, jwt, null, null, null, null, null), env);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "dev", "prod", "staging", "local,dev", "local,prod"})
    void 예시_비밀값이면_local_과_test_밖에서_시작하지_않는다(String profiles) {
        assertThatThrownBy(() -> start(profiles, EXAMPLE)).hasMessageContaining("예시 값");
        assertThatCode(() -> start(profiles, "x".repeat(32))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({"local", "test"})
    void 로컬과_테스트에서는_예시_값도_된다(String profile) {
        assertThatCode(() -> start(profile, EXAMPLE)).doesNotThrowAnyException();
    }

    @Test
    void 짧은_비밀값은_어디서나_막는다() {
        assertThatThrownBy(() -> start("local", "x".repeat(31))).hasMessageContaining("32바이트");
    }
}
