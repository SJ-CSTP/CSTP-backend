package com.sjcstp.tutoring.assignment;

import static java.util.stream.Collectors.toMap;

import com.sjcstp.tutoring.judge.queue.JudgeEvent;
import com.sjcstp.tutoring.judge.queue.JudgeEvent.CaseResult;
import com.sjcstp.tutoring.judge.queue.JudgeVerdict;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 채점 이벤트를 제출에 반영한다. 같은 이벤트가 두 번 오거나 늦게 와도 결과가 같다. */
@Component
class JudgeResults {
    /** 계약은 4KB 까지지만, 어긋난 값 때문에 결과 저장이 실패하지 않게 한다. */
    private static final int MAX_TEXT = 4096;

    private final SubmissionRepository submissions;
    private final SubmissionResultRepository results;
    private final AssignmentRepository assignments;
    private final TestCaseRepository testCases;
    private final Clock clock;
    private final Timer duration;

    JudgeResults(SubmissionRepository submissions, SubmissionResultRepository results, AssignmentRepository assignments,
            TestCaseRepository testCases, Clock clock, MeterRegistry metrics) {
        this.submissions = submissions;
        this.results = results;
        this.assignments = assignments;
        this.testCases = testCases;
        this.clock = clock;
        this.duration = Timer.builder("judge.duration").description("채점을 요청한 때부터 결과를 저장할 때까지")
                .publishPercentileHistogram().register(metrics);
    }

    @Transactional
    public void apply(JudgeEvent event) {
        var submission = submissions.findByIdForUpdate(event.submissionId()).orElse(null);
        if (submission == null || !submission.isJudging() || !submission.getJobId().equals(event.jobId())) return;
        switch (event.type()) {
            case STARTED -> {
                if (submission.getVerdict() == Verdict.PENDING) submission.startJudge(clock.instant());
            }
            case FINISHED -> finish(submission, event);
        }
    }

    private void finish(Submission submission, JudgeEvent event) {
        var cases = testCases.findByAssignmentIdOrderByPosition(submission.getAssignmentId());
        var given = (event.results() == null ? List.<CaseResult>of() : event.results()).stream()
                .collect(toMap(CaseResult::testCaseId, r -> r, (first, again) -> first));
        results.deleteBySubmissionId(submission.getId());
        results.saveAll(cases.stream().filter(t -> given.containsKey(t.getId())).map(t -> {
            var r = given.get(t.getId());
            return new SubmissionResult(submission.getId(), t.getId(), Verdict.valueOf(r.verdict().name()), r.timeMs(), r.memoryKb(),
                    t.isHidden() ? null : cut(r.actualOutput()));
        }).toList());

        var passed = cases.stream().map(t -> given.get(t.getId())).filter(Objects::nonNull)
                .filter(r -> r.verdict() == JudgeVerdict.ACCEPTED).count();
        // 채점 환경 문제는 0점이 아니라 점수 없음이다
        var score = event.verdict() == JudgeVerdict.SYSTEM_ERROR ? null
                : (Integer) (int) Math.round((double) assignments.findById(submission.getAssignmentId()).orElseThrow().getMaxScore() * passed / cases.size());
        var now = clock.instant();
        submission.finishJudge(Verdict.valueOf(event.verdict().name()), cut(event.compileMessage()), score, now);
        duration.record(Duration.between(submission.getQueuedAt(), now));
    }

    private static String cut(String s) {
        return s == null || s.length() <= MAX_TEXT ? s : s.substring(0, MAX_TEXT);
    }
}
