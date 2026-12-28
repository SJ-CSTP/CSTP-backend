package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.judge.queue.JudgeQueues;
import java.time.Clock;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** 멈춘 채점과 큐에서 사라진 요청을 되살린다. */
@Slf4j
@Component
@RequiredArgsConstructor
class JudgeRecovery {
    private static final int MAX_ATTEMPTS = 3;
    /** 컴파일 10초와 여유 60초. 여기에 케이스별 제한의 합을 더한다. */
    private static final Duration MARGIN = Duration.ofSeconds(70);
    /** 커밋하고 큐에 넣는 사이의 요청을 사라진 것으로 보지 않게 기다린다. */
    private static final Duration LOST_AFTER = Duration.ofSeconds(30);

    private final SubmissionRepository submissions;
    private final JudgeDispatcher dispatcher;
    private final StringRedisTemplate redis;
    private final JsonMapper mapper;
    private final TransactionTemplate tx;
    private final Clock clock;

    @Scheduled(initialDelayString = "${app.judge.recovery-interval}", fixedDelayString = "${app.judge.recovery-interval}")
    void run() {
        var running = submissions.findRunning().stream()
                .filter(s -> s.getStartedAt().plus(MARGIN).plusMillis(s.getLimitMs()).isBefore(clock.instant())).toList();
        var waiting = submissions.findWaitingSince(clock.instant().minus(LOST_AFTER));
        if (running.isEmpty() && waiting.isEmpty()) return;

        // 요청은 큐, 워커, 이벤트 순서로만 옮겨 가므로 같은 순서로 읽으면 놓치지 않는다
        var queued = waiting.isEmpty() ? Set.<String>of() : queuedJobs();
        var events = jobIds(List.of(JudgeQueues.EVENTS, JudgeQueues.EVENTS_PROCESSING));
        for (var s : running) if (!events.contains(s.getJobId())) retry(s.getId(), s.getJobId());
        for (var s : waiting) if (!queued.contains(s.getJobId()) && !events.contains(s.getJobId())) resend(s.getId(), s.getJobId());
    }

    private void retry(long submissionId, String jobId) {
        tx.executeWithoutResult(status -> {
            var s = submissions.findByIdForUpdate(submissionId).orElseThrow();
            if (s.getVerdict() != Verdict.JUDGING || !s.getJobId().equals(jobId)) return;
            if (s.getAttempts() >= MAX_ATTEMPTS) {
                log.error("채점이 {}번 멈춰 채점 오류로 끝냄: submissionId={}", MAX_ATTEMPTS, submissionId);
                s.finishJudge(Verdict.SYSTEM_ERROR, null, null, clock.instant());
                return;
            }
            log.warn("멈춘 채점을 다시 넣음: submissionId={}, 시도={}", submissionId, s.getAttempts());
            s.retryJudge();
            dispatcher.sendAfterCommit(s);
        });
    }

    private void resend(long submissionId, String jobId) {
        tx.executeWithoutResult(status -> {
            var s = submissions.findByIdForUpdate(submissionId).orElseThrow();
            if (s.getVerdict() != Verdict.PENDING || !s.getJobId().equals(jobId)) return;
            log.warn("큐에서 사라진 채점 요청을 다시 넣음: submissionId={}", submissionId);
            dispatcher.sendAfterCommit(s);
        });
    }

    private Set<String> queuedJobs() {
        var ids = jobIds(List.of(JudgeQueues.JOBS));
        try (var keys = redis.scan(ScanOptions.scanOptions().match(JudgeQueues.jobsProcessing("*")).count(100).build())) {
            ids.addAll(jobIds(keys.stream().toList()));
        }
        return ids;
    }

    private Set<String> jobIds(List<String> keys) {
        var ids = new HashSet<String>();
        for (var key : keys) {
            for (var body : redis.opsForList().range(key, 0, -1)) {
                try {
                    ids.add(mapper.readTree(body).path("jobId").asString(""));
                } catch (JacksonException e) {
                    // 읽을 수 없는 값은 꺼내는 쪽이 버린다
                }
            }
        }
        return ids;
    }
}
