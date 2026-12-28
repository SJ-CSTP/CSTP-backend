package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.judge.queue.JudgeEvent;
import com.sjcstp.tutoring.judge.queue.JudgeQueues;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.connection.RedisListCommands.Direction;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 채점 이벤트를 하나씩 꺼내 DB 에 반영한다. 꺼낸 이벤트는 processing 목록에 두고 커밋한 뒤에 지우므로,
 * 도중에 죽거나 연결이 끊겨도 다음에 다시 읽는다. API 서버는 한 대라고 본다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class JudgeEventListener implements SmartLifecycle {
    private static final Duration WAIT = Duration.ofSeconds(1);
    private static final long RETRY_DELAY_MS = 1000;

    private final StringRedisTemplate redis;
    private final JsonMapper mapper;
    private final JudgeResults results;
    private volatile Thread thread;

    @Override
    public void start() {
        // 먼저 등록하고 시작한다. 새 스레드가 등록보다 앞서 돌면 멈추라는 뜻으로 알고 끝나 버린다
        var created = Thread.ofPlatform().name("judge-events").unstarted(this::run);
        thread = created;
        created.start();
    }

    @Override
    public void stop() {
        var running = thread;
        thread = null;
        if (running == null) return;
        try {
            running.join(Duration.ofSeconds(10));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        var current = thread;
        return current != null && current.isAlive();
    }

    private void run() {
        try {
            var restore = true;
            while (thread == Thread.currentThread()) restore = !readOne(restore);
        } finally {
            if (thread == Thread.currentThread()) log.error("채점 이벤트 읽기가 멈춤. 서버를 다시 켜야 채점 결과가 반영된다");
        }
    }

    /** @return 문제없이 읽었는지. 아니면 다음에 꺼낸 이벤트를 되돌리고 다시 읽는다 */
    private boolean readOne(boolean restore) {
        try {
            if (restore) restoreProcessing();
            var body = redis.opsForList().move(JudgeQueues.EVENTS, Direction.RIGHT, JudgeQueues.EVENTS_PROCESSING, Direction.LEFT, WAIT);
            if (body != null) handle(body);
            return true;
        } catch (RuntimeException | Error e) {
            // Redis 나 DB 가 잠깐 끊긴 경우. 여기서 끝나면 채점 결과가 더는 반영되지 않으므로 Error 도 잡는다
            log.warn("채점 이벤트를 처리하지 못해 다시 시도함: {}", e.toString());
            sleep();
            return false;
        }
    }

    private void handle(String body) {
        try {
            var event = mapper.readValue(body, JudgeEvent.class);
            if (event.version() != 1 || event.type() == null || (event.type() == JudgeEvent.Type.FINISHED && event.verdict() == null)) {
                log.error("모르는 형식의 채점 이벤트를 버림: submissionId={}, version={}", event.submissionId(), event.version());
            } else {
                results.apply(event);
            }
        } catch (JacksonException e) {
            log.error("읽을 수 없는 채점 이벤트를 버림: {}", e.getClass().getSimpleName());
        } catch (DataAccessException | TransactionException e) {
            // 다시 해도 똑같이 실패할 이벤트만 버린다. 그 제출은 시간 초과로 다시 채점된다
            if (!(e instanceof DataIntegrityViolationException)) throw e;
            log.error("저장할 수 없는 채점 이벤트를 버림", e);
        } catch (RuntimeException e) {
            log.error("처리할 수 없는 채점 이벤트를 버림", e);
        }
        redis.opsForList().remove(JudgeQueues.EVENTS_PROCESSING, 1, body);
    }

    /** 꺼낸 순서대로 다시 읽도록 최근 것부터 되돌린다. */
    private void restoreProcessing() {
        while (redis.opsForList().move(JudgeQueues.EVENTS_PROCESSING, Direction.LEFT, JudgeQueues.EVENTS, Direction.RIGHT) != null) {
            // 빌 때까지
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(RETRY_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
