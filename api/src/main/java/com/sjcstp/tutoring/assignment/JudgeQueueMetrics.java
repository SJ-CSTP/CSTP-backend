package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.judge.queue.JudgeQueues;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
class JudgeQueueMetrics {
    /** 워커가 아직 가져가지 않은 채점 요청 수. Redis 를 읽지 못하면 NaN 이 된다. */
    @Bean
    MeterBinder judgeQueueSize(StringRedisTemplate redis) {
        return registry -> Gauge.builder("judge.queue.size", () -> redis.opsForList().size(JudgeQueues.JOBS)).register(registry);
    }
}
