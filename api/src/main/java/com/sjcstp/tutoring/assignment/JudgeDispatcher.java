package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.judge.queue.JudgeJob;
import com.sjcstp.tutoring.judge.queue.JudgeQueues;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

/** 채점 요청을 큐에 넣는다. */
@Slf4j
@Component
@RequiredArgsConstructor
class JudgeDispatcher {
    private final AssignmentRepository assignments;
    private final TestCaseRepository testCases;
    private final StringRedisTemplate redis;
    private final JsonMapper mapper;

    /** 워커가 DB 보다 먼저 끝내지 않도록 커밋한 뒤에 넣는다. 넣지 못하면 JudgeRecovery 가 다시 넣는다. */
    void sendAfterCommit(Submission s) {
        var a = assignments.findById(s.getAssignmentId()).orElseThrow();
        var cases = testCases.findByAssignmentIdOrderByPosition(a.getId()).stream()
                .map(t -> new JudgeJob.Case(t.getId(), t.getInput(), t.getExpectedOutput())).toList();
        var job = mapper.writeValueAsString(new JudgeJob(JudgeJob.VERSION, s.getJobId(), s.getId(), s.getLanguage(), s.getCode(),
                a.getTimeLimitMs(), a.getMemoryLimitMb(), cases));
        var submissionId = s.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    redis.opsForList().leftPush(JudgeQueues.JOBS, job);
                } catch (RuntimeException e) {
                    log.warn("채점 요청을 큐에 넣지 못함(복구 작업이 다시 넣는다): submissionId={}", submissionId, e);
                }
            }
        });
    }
}
