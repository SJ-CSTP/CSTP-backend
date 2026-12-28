package com.sjcstp.tutoring.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

class JudgeEventListenerTest {
    /** 스레드가 자기가 등록되기 전에 먼저 돌면 조용히 끝나 버려, 채점 결과가 영영 반영되지 않는다. */
    @Test
    void 시작하면_언제나_이벤트를_읽기_시작한다() throws Exception {
        // CPU 가 바빠야 두 스레드의 순서가 뒤바뀐다
        var busy = new AtomicBoolean(true);
        for (var n = 0; n < Runtime.getRuntime().availableProcessors() * 2; n++) {
            Thread.ofPlatform().daemon().start(() -> {
                while (busy.get()) Thread.onSpinWait();
            });
        }
        try {
            for (var i = 1; i <= 3000; i++) assertReads(i);
        } finally {
            busy.set(false);
        }
    }

    /** 메모리 부족 같은 Error 가 나도 읽기를 멈추지 않는다. */
    @Test
    void 오류가_나도_다시_읽는다() throws Exception {
        var calls = new AtomicInteger();
        var again = new CountDownLatch(1);
        @SuppressWarnings("unchecked")
        ListOperations<String, String> lists = mock(ListOperations.class, withSettings().stubOnly().defaultAnswer(call -> {
            if (calls.incrementAndGet() == 1) throw new OutOfMemoryError("시험");
            again.countDown();
            return null;
        }));
        var redis = mock(StringRedisTemplate.class, withSettings().stubOnly());
        when(redis.opsForList()).thenReturn(lists);
        var listener = new JudgeEventListener(redis, null, null);
        assertThat(listener.isRunning()).isFalse();
        listener.start();
        try {
            assertThat(again.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(listener.isRunning()).isTrue();
        } finally {
            listener.stop();
        }
        assertThat(listener.isRunning()).isFalse();
    }

    private static void assertReads(int attempt) throws InterruptedException {
        var reading = new CountDownLatch(1);
        @SuppressWarnings("unchecked")
        ListOperations<String, String> lists = mock(ListOperations.class, withSettings().stubOnly().defaultAnswer(call -> {
            reading.countDown();
            return null;
        }));
        var redis = mock(StringRedisTemplate.class, withSettings().stubOnly());
        when(redis.opsForList()).thenReturn(lists);
        var listener = new JudgeEventListener(redis, null, null);
        listener.start();
        try {
            assertThat(reading.await(10, TimeUnit.SECONDS)).as("%d번째 시작", attempt).isTrue();
        } finally {
            listener.stop();
        }
    }
}
