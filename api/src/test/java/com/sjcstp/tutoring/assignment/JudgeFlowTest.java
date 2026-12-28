package com.sjcstp.tutoring.assignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.judge.queue.JudgeQueues;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

class JudgeFlowTest extends AssignmentTestBase {
    @Autowired JudgeRecovery recovery;
    @Autowired JudgeEventListener listener;
    @Autowired MeterRegistry metrics;

    private long queued() {
        return redis.opsForList().size(JudgeQueues.JOBS);
    }

    private String verdict(JsonNode s) {
        return submission(s, tutee).get("verdict").asString();
    }

    @Test
    void 제출하면_큐에_넣고_결과를_반영한다() {
        var a = codeAssignment();
        var s = submitCode(a, tutee);
        assertThat(s.get("verdict").asString()).isEqualTo("PENDING");
        assertThat(metrics.get("judge.queue.size").gauge().value()).isEqualTo(1);

        var job = takeJob();
        assertThat(job.propertyNames()).containsExactlyInAnyOrder(
                "version", "jobId", "submissionId", "language", "code", "timeLimitMs", "memoryLimitMb", "testCases");
        assertThat(job.get("code").asString()).isEqualTo(CODE);
        assertThat(strings(job.get("testCases"), "input")).containsExactly("1 2", "4 5", "HIDDEN_IN");
        assertThat(job.get("testCases").get(0).has("hidden")).isFalse();

        send(started(job));
        assertThat(verdict(s)).isEqualTo("JUDGING");
        advance(Duration.ofSeconds(5));
        var before = metrics.get("judge.duration").timer().totalTime(TimeUnit.SECONDS);
        send(finished(job, "ACCEPTED", "WRONG_ANSWER", "ACCEPTED"));

        var done = submission(s, tutee);
        assertThat(done.get("verdict").asString()).isEqualTo("WRONG_ANSWER");
        // 10 * 2 / 3 반올림
        assertThat(done.get("score").asInt()).isEqualTo(7);
        assertThat(done.get("graded").asBoolean()).isFalse();
        assertThat(done.get("results").get(1).get("actualOutput").asString()).isEqualTo("ACTUAL_1");
        assertThat(done.get("results").get(1).get("input").asString()).isEqualTo("4 5");
        assertThat(metrics.get("judge.duration").timer().totalTime(TimeUnit.SECONDS) - before).isEqualTo(5);
    }

    @Test
    void 코드_제출은_한_사람이_1분에_10번까지() {
        var one = codeAssignment();
        var other = codeAssignment();
        for (var i = 0; i < 5; i++) {
            submitCode(one, tutee);
            submitCode(other, tutee);
        }
        var blocked = post("/api/assignments/" + one.get("id").asLong() + "/submissions/code", tutee, "{\"language\":\"C\",\"code\":\"x\"}");
        assertThat(blocked.status()).isEqualTo(429);
        assertThat(blocked.code()).isEqualTo("TOO_MANY_ATTEMPTS");
        assertThat(redis.opsForList().size(JudgeQueues.JOBS)).isEqualTo(10);
        assertThat(jdbc.queryForObject("select count(*) from submissions", Long.class)).isEqualTo(10);
        submitCode(one, userToken(3));

        assertThat(redis.getExpire("rate:submit:" + user(2).getId())).isBetween(1L, 60L);
        redis.delete("rate:submit:" + user(2).getId());
        submitCode(one, tutee);
    }

    @Test
    void 숨김_케이스의_입출력은_어디에도_없다() {
        var a = codeAssignment();
        var s = submitCode(a, tutee);
        send(finished(takeJob(), "ACCEPTED", "ACCEPTED", "WRONG_ANSWER"));
        var id = a.get("id").asLong();
        var paths = List.of("/api/submissions/" + s.get("id").asLong(), "/api/assignments/" + id + "/submissions/me",
                "/api/assignments/" + id, "/api/teams/" + teamId + "/assignments");
        for (var path : paths) assertThat(get(path, tutee).text()).doesNotContain("HIDDEN", "ACTUAL_2");
        // 결과 화면에서는 튜터에게도 보이지 않는다
        assertThat(get("/api/assignments/" + id + "/submissions", tutor).text()).doesNotContain("HIDDEN", "ACTUAL_2");
        var hidden = submission(s, tutee).get("results").get(2);
        assertThat(hidden.propertyNames()).containsExactlyInAnyOrder("testCaseId", "hidden", "verdict", "timeMs", "memoryKb");
        assertThat(jdbc.queryForList("select actual_output from submission_results", String.class)).doesNotContain("ACTUAL_2");
    }

    @Test
    void 컴파일_오류는_0점() {
        var s = submitCode(codeAssignment(), tutee);
        send(finishedWith(takeJob(), "COMPILE_ERROR", "\"" + "e".repeat(9000) + "\"", "[]"));
        var done = submission(s, tutee);
        assertThat(done.get("score").asInt()).isZero();
        assertThat(done.get("compileMessage").asString()).hasSize(4096);
        assertThat(done.get("results")).isEmpty();
    }

    @Test
    void 겹치거나_늦은_이벤트는_버린다() {
        var s = submitCode(codeAssignment(), tutee);
        var job = takeJob();
        var done = finished(job, "ACCEPTED", "ACCEPTED", "ACCEPTED");
        send(done, done, started(job), finished(job, "WRONG_ANSWER"));
        assertThat(submission(s, tutee).get("score").asInt()).isEqualTo(10);
        assertThat(verdict(s)).isEqualTo("ACCEPTED");
        send(done.replace(job.get("jobId").asString(), "other"), done.replace("\"submissionId\":", "\"submissionId\":9"));
        assertThat(verdict(s)).isEqualTo("ACCEPTED");
    }

    @Test
    void 읽을_수_없는_이벤트가_있어도_다음을_처리한다() {
        var s = submitCode(codeAssignment(), tutee);
        var job = takeJob();
        send("not json", "{}", "{\"version\":2,\"type\":\"FINISHED\",\"submissionId\":1}",
                finishedWith(job, "ACCEPTED", "null", "[null]"), finished(job, "ACCEPTED", "ACCEPTED", "ACCEPTED"));
        assertThat(verdict(s)).isEqualTo("ACCEPTED");
    }

    @Test
    void 처리하다_죽어도_이벤트를_잃지_않는다() {
        var s = submitCode(codeAssignment(), tutee);
        var job = takeJob();
        listener.stop();
        // 꺼내 둔 채 죽은 상태를 만든다. 먼저 꺼낸 것이 오른쪽에 있다
        redis.opsForList().leftPush(JudgeQueues.EVENTS_PROCESSING, started(job));
        redis.opsForList().leftPush(JudgeQueues.EVENTS_PROCESSING, finished(job, "ACCEPTED", "ACCEPTED", "ACCEPTED"));
        assertThat(verdict(s)).isEqualTo("PENDING");
        listener.start();
        waitForEvents();
        assertThat(verdict(s)).isEqualTo("ACCEPTED");
    }

    @Test
    void 튜터가_넣은_점수가_자동_점수보다_앞선다() {
        var s = submitCode(codeAssignment(), tutee);
        var job = takeJob();
        put("/api/submissions/" + s.get("id").asLong() + "/grade", tutor, "{\"score\":3,\"comment\":\"표절\"}");
        send(finished(job, "ACCEPTED", "ACCEPTED", "ACCEPTED"));
        var done = submission(s, tutee);
        assertThat(done.get("score").asInt()).isEqualTo(3);
        assertThat(done.get("verdict").asString()).isEqualTo("ACCEPTED");
        assertThat(done.get("results")).hasSize(3);
    }

    @Test
    void 채점_오류는_점수가_없고_다시_채점할_수_있다() {
        var a = codeAssignment();
        var s = submitCode(a, tutee);
        var url = "/api/submissions/" + s.get("id").asLong() + "/rejudge";
        assertThat(post(url, tutee, null).code()).isEqualTo("NOT_REJUDGEABLE");
        var old = takeJob();
        send(finishedWith(old, "SYSTEM_ERROR", "null", "[]"));
        assertThat(submission(s, tutee).get("score").isNull()).isTrue();

        assertThat(post(url, userToken(3), null).status()).isEqualTo(403);
        advance(Duration.ofDays(3));
        var again = post(url, tutee, null);
        assertThat(again.status()).isEqualTo(202);
        assertThat(again.body().get("verdict").asString()).isEqualTo("PENDING");
        assertThat(again.body().get("submittedAt")).isEqualTo(s.get("submittedAt"));
        assertThat(again.body().get("late").asBoolean()).isFalse();
        var job = takeJob();
        assertThat(job.get("jobId")).isNotEqualTo(old.get("jobId"));
        send(finished(job, "ACCEPTED", "ACCEPTED", "ACCEPTED"));
        assertThat(submission(s, tutee).get("score").asInt()).isEqualTo(10);
    }

    @Test
    void 동시에_다시_채점해도_한_번만_넣는다() throws Exception {
        var s = submitCode(codeAssignment(), tutee);
        send(finishedWith(takeJob(), "SYSTEM_ERROR", "null", "[]"));
        var results = concurrently(5, () -> post("/api/submissions/" + s.get("id").asLong() + "/rejudge", tutee, null).status());
        assertThat(results).containsOnlyOnce(202);
        assertThat(queued()).isEqualTo(1);
    }

    @Test
    void 최신_제출은_채점_오류를_건너뛴다() {
        var a = codeAssignment();
        var url = "/api/assignments/" + a.get("id").asLong();
        var first = submitCode(a, tutee);
        send(finishedWith(takeJob(), "SYSTEM_ERROR", "null", "[]"));
        assertThat(get(url, tutee).body().get("mySubmission").get("id")).isEqualTo(first.get("id"));
        advance(Duration.ofMinutes(1));
        var good = submitCode(a, tutee);
        send(finished(takeJob(), "ACCEPTED", "ACCEPTED", "ACCEPTED"));
        advance(Duration.ofMinutes(1));
        submitCode(a, tutee);
        send(finishedWith(takeJob(), "SYSTEM_ERROR", "null", "[]"));
        assertThat(get(url, tutee).body().get("mySubmission").get("id")).isEqualTo(good.get("id"));
        assertThat(strings(get(url + "/submissions", tutor).body(), "id")).containsExactly(good.get("id").asString());
    }

    @Test
    void 멈춘_채점은_다시_넣고_세_번이면_채점_오류() {
        var s = submitCode(codeAssignment(), tutee);
        JsonNode first = null;
        for (var attempt = 1; attempt <= 3; attempt++) {
            var job = takeJob();
            if (first == null) first = job;
            send(started(job));
            // 컴파일 10초 + 케이스 3개 * 1초 + 여유 60초
            advance(Duration.ofSeconds(73));
            recovery.run();
            assertThat(verdict(s)).isEqualTo("JUDGING");
            advance(Duration.ofMillis(1));
            recovery.run();
            assertThat(queued()).isEqualTo(attempt < 3 ? 1 : 0);
        }
        assertThat(verdict(s)).isEqualTo("SYSTEM_ERROR");
        // 처음 시도의 결과가 이제 와도 버린다
        send(finished(first, "ACCEPTED", "ACCEPTED", "ACCEPTED"));
        assertThat(verdict(s)).isEqualTo("SYSTEM_ERROR");
    }

    @Test
    void 결과가_이미_와_있으면_멈춘_것으로_보지_않는다() {
        var s = submitCode(codeAssignment(), tutee);
        var job = takeJob();
        send(started(job));
        listener.stop();
        redis.opsForList().leftPush(JudgeQueues.EVENTS, finished(job, "ACCEPTED", "ACCEPTED", "ACCEPTED"));
        advance(Duration.ofMinutes(10));
        recovery.run();
        assertThat(queued()).isZero();
        listener.start();
        waitForEvents();
        assertThat(verdict(s)).isEqualTo("ACCEPTED");
    }

    @Test
    void 큐에서_사라진_요청만_다시_넣는다() {
        submitCode(codeAssignment(), tutee);
        recovery.run();
        assertThat(queued()).isEqualTo(1);
        // 오래 기다리는 것은 실패가 아니다
        advance(Duration.ofHours(1));
        recovery.run();
        assertThat(queued()).isEqualTo(1);
        // 워커가 가져갔다
        redis.opsForList().rightPopAndLeftPush(JudgeQueues.JOBS, JudgeQueues.jobsProcessing("w1"));
        recovery.run();
        assertThat(queued()).isZero();
        // 커밋 뒤 큐에 넣기 전에 죽었거나 Redis 가 비워졌다
        var jobId = mapper.readTree(redis.opsForList().rightPop(JudgeQueues.jobsProcessing("w1"))).get("jobId");
        recovery.run();
        assertThat(takeJob().get("jobId")).isEqualTo(jobId);
    }
}
