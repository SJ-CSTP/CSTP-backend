package com.sjcstp.tutoring.assignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.judge.queue.JudgeQueues;
import com.sjcstp.tutoring.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.JsonNode;

/** 채점 워커 대신 테스트가 큐에서 요청을 꺼내고 이벤트를 넣는다. */
abstract class AssignmentTestBase extends IntegrationTest {
    static final String CODE = "int main(void){return 0;}";

    @Autowired StringRedisTemplate redis;
    String tutor;
    String tutee;
    long teamId;

    @BeforeEach
    void setUpTeam() {
        clock.set(Instant.parse("2027-03-10T01:00:00Z"));
        teamId = team("STUDENT_LEARNING", 2, 3);
        login();
    }

    void login() {
        tutor = userToken(1);
        tutee = userToken(2);
    }

    void advance(Duration duration) {
        clock.advance(duration);
        login();
    }

    String body(String type, String cases) {
        return """
                {"sessionId":null,"title":"두 수의 합","description":"설명","type":"%s","dueAt":"2027-03-11T01:00:00Z",
                 "maxScore":10,"timeLimitMs":1000,"memoryLimitMb":128,"testCases":%s}""".formatted(type, cases);
    }

    /** 공개 2개, 숨김 1개 */
    JsonNode codeAssignment() {
        var res = post("/api/teams/" + teamId + "/assignments", tutor, body("CODE", """
                [{"input":"1 2","expectedOutput":"3","hidden":false},{"input":"4 5","expectedOutput":"9","hidden":false},
                 {"input":"HIDDEN_IN","expectedOutput":"HIDDEN_EXPECTED","hidden":true}]"""));
        assertThat(res.status()).isEqualTo(201);
        return res.body();
    }

    JsonNode manualAssignment() {
        return post("/api/teams/" + teamId + "/assignments", tutor, body("MANUAL", "[]")).body();
    }

    JsonNode submitCode(JsonNode assignment, String token) {
        var res = post("/api/assignments/" + assignment.get("id").asLong() + "/submissions/code", token,
                "{\"language\":\"C\",\"code\":\"%s\"}".formatted(CODE));
        assertThat(res.status()).isEqualTo(202);
        return res.body();
    }

    JsonNode submission(JsonNode s, String token) {
        return get("/api/submissions/" + s.get("id").asLong(), token).body();
    }

    JsonNode takeJob() {
        var body = redis.opsForList().rightPop(JudgeQueues.JOBS);
        assertThat(body).as("큐에 들어간 채점 요청").isNotNull();
        return mapper.readTree(body);
    }

    String started(JsonNode job) {
        return """
                {"version":1,"type":"STARTED","jobId":"%s","submissionId":%d,"workerId":"w1","verdict":null,"compileMessage":null,"results":[]}"""
                .formatted(job.get("jobId").asString(), job.get("submissionId").asLong());
    }

    /** 케이스별 결과. 전체 결과는 첫 실패 케이스의 것 */
    String finished(JsonNode job, String... verdicts) {
        var cases = job.get("testCases");
        var results = new StringBuilder();
        for (var i = 0; i < verdicts.length; i++) {
            results.append(i == 0 ? "" : ",").append("""
                    {"testCaseId":%d,"verdict":"%s","timeMs":%d,"memoryKb":1000,"actualOutput":"ACTUAL_%d"}"""
                    .formatted(cases.get(i).get("testCaseId").asLong(), verdicts[i], i + 1, i));
        }
        var overall = List.of(verdicts).stream().filter(v -> !v.equals("ACCEPTED")).findFirst().orElse("ACCEPTED");
        return finishedWith(job, overall, "null", "[" + results + "]");
    }

    String finishedWith(JsonNode job, String verdict, String compileMessage, String results) {
        return """
                {"version":1,"type":"FINISHED","jobId":"%s","submissionId":%d,"workerId":"w1","verdict":"%s","compileMessage":%s,"results":%s}"""
                .formatted(job.get("jobId").asString(), job.get("submissionId").asLong(), verdict, compileMessage, results);
    }

    /** 이벤트를 넣고 API 가 모두 처리할 때까지 기다린다. */
    void send(String... events) {
        for (var e : events) redis.opsForList().leftPush(JudgeQueues.EVENTS, e);
        waitForEvents();
    }

    void waitForEvents() {
        var deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (redis.opsForList().size(JudgeQueues.EVENTS) + redis.opsForList().size(JudgeQueues.EVENTS_PROCESSING) > 0) {
            assertThat(System.nanoTime()).as("이벤트 처리 시간").isLessThan(deadline);
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static List<String> strings(JsonNode array, String field) {
        return StreamSupport.stream(array.spliterator(), false).map(n -> n.get(field).asString()).toList();
    }
}
