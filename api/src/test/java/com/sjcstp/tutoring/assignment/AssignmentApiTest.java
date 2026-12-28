package com.sjcstp.tutoring.assignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.evidence.TestImages;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

class AssignmentApiTest extends AssignmentTestBase {
    private Response submitFiles(JsonNode assignment, String token, Object... parts) {
        return upload("/api/assignments/" + assignment.get("id").asLong() + "/submissions", token, parts);
    }

    private static Part photo(String name) {
        return new Part("files", name, "image/jpeg", TestImages.jpeg());
    }

    private Response grade(JsonNode submission, String token, String body) {
        return put("/api/submissions/" + submission.get("id").asLong() + "/grade", token, body);
    }

    @Test
    void 튜티에게는_숨김_케이스가_없다() {
        var created = codeAssignment();
        assertThat(created.get("testCases")).hasSize(3);
        assertThat(created.get("submissionCount").asInt()).isZero();
        assertThat(created.get("mySubmission").isNull()).isTrue();
        assertThat(created.get("sessionNumber").isNull()).isTrue();

        for (var path : List.of("/api/assignments/" + created.get("id").asLong(), "/api/teams/" + teamId + "/assignments")) {
            var res = get(path, tutee);
            assertThat(res.text()).doesNotContain("HIDDEN", "submissionCount");
            assertThat(res.text()).contains("\"mySubmission\":null", "1 2");
        }
        assertThat(manualAssignment().get("testCases")).isEmpty();
        // 최신순
        assertThat(strings(get("/api/teams/" + teamId + "/assignments", tutee).body(), "type")).containsExactly("MANUAL", "CODE");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"timeLimitMs\":1000 -> \"timeLimitMs\":99", "\"timeLimitMs\":1000 -> \"timeLimitMs\":10001",
        "\"memoryLimitMb\":128 -> \"memoryLimitMb\":15", "\"memoryLimitMb\":128 -> \"memoryLimitMb\":null",
        "\"maxScore\":10 -> \"maxScore\":0", "\"maxScore\":10 -> \"maxScore\":101", "\"title\":\"두 수의 합\" -> \"title\":\" \"", "\"title\":\"두 수의 합\" -> \"title\":\"\\u0000\"",
        "\"description\":\"설명\" -> \"description\":\"\\u0000\"", "\"maxScore\":10 -> \"maxScore\":9.5",
        "\"dueAt\":\"2027-03-11T01:00:00Z\" -> \"dueAt\":null", "\"sessionId\":null -> \"sessionId\":999999",
        "\"hidden\":false}] -> \"hidden\":false},null]",
    })
    void 과제_입력을_확인한다(String change) {
        var cases = "[{\"input\":\"\",\"expectedOutput\":\"1\",\"hidden\":false}]";
        var pair = change.split(" -> ");
        assertThat(body("CODE", cases)).contains(pair[0]);
        assertThat(post("/api/teams/" + teamId + "/assignments", tutor, body("CODE", cases).replace(pair[0], pair[1])).code())
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void 테스트케이스는_1개에서_20개() {
        var one = "{\"input\":\"\",\"expectedOutput\":\"1\",\"hidden\":false}";
        var url = "/api/teams/" + teamId + "/assignments";
        assertThat(post(url, tutor, body("CODE", "[]")).code()).isEqualTo("VALIDATION_FAILED");
        assertThat(post(url, tutor, body("CODE", "[" + (one + ",").repeat(20) + one + "]")).code()).isEqualTo("VALIDATION_FAILED");
        assertThat(post(url, tutor, body("CODE", "[" + (one + ",").repeat(19) + one + "]")).status()).isEqualTo(201);
    }

    /** 큐와 채점 워커의 메모리를 지킨다. 글자 수가 아니라 UTF-8 바이트로 센다. */
    @Test
    void 테스트케이스는_칸마다_64KB_합계_1MB_까지() {
        var url = "/api/teams/" + teamId + "/assignments";
        var one = "{\"input\":\"%s\",\"expectedOutput\":\"%s\",\"hidden\":false}";
        var kb64 = "a".repeat(64 * 1024);
        assertThat(post(url, tutor, body("CODE", "[" + one.formatted(kb64, kb64) + "]")).status()).isEqualTo(201);
        for (var bad : List.of(one.formatted(kb64 + "a", ""), one.formatted("", kb64 + "a"), one.formatted("가".repeat(21_846), ""))) {
            assertThat(post(url, tutor, body("CODE", "[" + bad + "]")).code()).isEqualTo("VALIDATION_FAILED");
        }
        var full = String.join(",", Collections.nCopies(8, one.formatted(kb64, kb64)));
        assertThat(post(url, tutor, body("CODE", "[" + full + "]")).status()).isEqualTo(201);
        assertThat(post(url, tutor, body("CODE", "[" + full + "," + one.formatted("", "a") + "]")).code()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void 회차에_연결한다() {
        var session = post("/api/teams/" + teamId + "/sessions", tutor, "{\"mode\":\"OFFLINE\"}").body().get("id").asLong();
        var created = post("/api/teams/" + teamId + "/assignments", tutor, body("MANUAL", "[]").replace("null", "" + session)).body();
        assertThat(created.get("sessionNumber").asInt()).isEqualTo(1);
        delete("/api/sessions/" + session, tutor);
        var after = get("/api/assignments/" + created.get("id").asLong(), tutor).body();
        assertThat(after.get("sessionId").isNull()).isTrue();
        assertThat(after.get("sessionNumber").isNull()).isTrue();
    }

    @Test
    void 파일을_내고_채점한다() {
        var a = manualAssignment();
        var pdf = new Part("files", "../풀이 1.pdf", "text/html", "%PDF-1.7 <script>".getBytes());
        var res = submitFiles(a, tutee, photo("a.jpg"), pdf);
        assertThat(res.status()).isEqualTo(201);
        var s = res.body();
        assertThat(s.get("late").asBoolean()).isFalse();
        assertThat(s.get("verdict").isNull()).isTrue();
        assertThat(strings(s.get("files"), "name")).containsExactly("a.jpg", "풀이 1.pdf");
        assertThat(strings(s.get("files"), "contentType")).containsExactly("image/jpeg", "application/pdf");
        // 브라우저에서 열리지 않고 항상 내려받아진다
        var file = download(s.get("files").get(1).get("url").asString());
        assertThat(file.statusCode()).isEqualTo(200);
        assertThat(file.headers().firstValue("Content-Disposition").orElseThrow()).startsWith("attachment");
        assertThat(file.headers().firstValue("Content-Type")).contains("application/pdf");

        assertThat(grade(s, tutor, "{\"score\":11,\"comment\":null}").code()).isEqualTo("INVALID_SCORE");
        assertThat(grade(s, tutor, "{\"score\":-1}").code()).isEqualTo("INVALID_SCORE");
        assertThat(grade(s, tutor, "{}").code()).isEqualTo("INVALID_SCORE");
        assertThat(grade(s, tutee, "{\"score\":10}").status()).isEqualTo(403);
        assertThat(grade(s, tutor, "{\"score\":9,\"comment\":\"잘했어요\"}").status()).isEqualTo(200);
        var mine = get("/api/assignments/" + a.get("id").asLong(), tutee).body().get("mySubmission");
        assertThat(mine.get("score").asInt()).isEqualTo(9);
        assertThat(mine.get("graded").asBoolean()).isTrue();
        assertThat(mine.propertyNames()).containsExactlyInAnyOrder("id", "submittedAt", "late", "verdict", "score", "graded");
    }

    @Test
    void 제출_입력을_확인한다() {
        var manual = manualAssignment();
        var code = codeAssignment();
        assertThat(submitFiles(manual, tutor, photo("a.jpg")).code()).isEqualTo("NOT_TUTEE");
        assertThat(submitFiles(code, tutee, photo("a.jpg")).code()).isEqualTo("WRONG_TYPE");
        assertThat(submitFiles(manual, tutee, "x=1").code()).isEqualTo("NO_FILE");
        for (var bad : List.of("<html>", "<svg xmlns=\"\">", "MZ")) {
            assertThat(submitFiles(manual, tutee, photo("a.jpg"), new Part("files", "b.png", "image/png", bad.getBytes())).code())
                    .isEqualTo("VALIDATION_FAILED");
        }
        var url = "/submissions/code";
        assertThat(post("/api/assignments/" + manual.get("id").asLong() + url, tutee, "{\"language\":\"C\",\"code\":\"x\"}").code()).isEqualTo("WRONG_TYPE");
        var codeUrl = "/api/assignments/" + code.get("id").asLong() + url;
        assertThat(post(codeUrl, tutor, "{\"language\":\"C\",\"code\":\"x\"}").code()).isEqualTo("NOT_TUTEE");
        assertThat(post(codeUrl, tutee, "{\"language\":\"JAVA\",\"code\":\"x\"}").code()).isEqualTo("VALIDATION_FAILED");
        assertThat(post(codeUrl, tutee, "{\"language\":\"C\",\"code\":\" \"}").code()).isEqualTo("VALIDATION_FAILED");
        // 글자 수가 아니라 바이트로 센다
        var tooLarge = post(codeUrl, tutee, "{\"language\":\"C\",\"code\":\"%s\"}".formatted("가".repeat(22_000)));
        assertThat(tooLarge.status()).isEqualTo(413);
        assertThat(tooLarge.code()).isEqualTo("CODE_TOO_LARGE");
        assertThat(post(codeUrl, tutee, "{\"language\":\"C\",\"code\":\"%s\"}".formatted("a".repeat(65_536))).status()).isEqualTo(202);
    }

    @Test
    void 마감_뒤에도_내고_지각으로_표시한다() {
        var a = manualAssignment();
        clock.advance(Duration.ofDays(1));
        login();
        assertThat(submitFiles(a, tutee, photo("a.jpg")).body().get("late").asBoolean()).isFalse();
        advance(Duration.ofMillis(1));
        assertThat(submitFiles(a, tutee, photo("a.jpg")).body().get("late").asBoolean()).isTrue();
    }

    @Test
    void 제출은_본인과_튜터만_본다() {
        var a = manualAssignment();
        var id = a.get("id").asLong();
        var first = submitFiles(a, tutee, photo("old.jpg")).body();
        advance(Duration.ofMinutes(1));
        var second = submitFiles(a, tutee, photo("new.jpg")).body();
        var other = submitFiles(a, userToken(3), photo("other.jpg")).body();

        assertThat(get("/api/submissions/" + other.get("id").asLong(), tutee).code()).isEqualTo("FORBIDDEN");
        assertThat(get("/api/submissions/" + other.get("id").asLong(), userToken(9)).status()).isEqualTo(403);
        assertThat(get("/api/assignments/" + id + "/submissions", tutee).status()).isEqualTo(403);
        assertThat(strings(get("/api/assignments/" + id + "/submissions/me", tutee).body(), "id"))
                .containsExactly(second.get("id").asString(), first.get("id").asString());
        // 튜터는 튜티마다 최신 하나
        assertThat(strings(get("/api/assignments/" + id + "/submissions", tutor).body(), "id"))
                .containsExactly(second.get("id").asString(), other.get("id").asString());
        assertThat(get("/api/assignments/" + id, tutor).body().get("submissionCount").asInt()).isEqualTo(2);
        assertThat(get("/api/submissions/" + first.get("id").asLong(), tutor).status()).isEqualTo(200);
        assertThat(get("/api/submissions/999999", tutor).status()).isEqualTo(404);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "GET  | /api/teams/{t}/assignments             | 200",
        "GET  | /api/assignments/{a}                   | 200",
        "GET  | /api/assignments/{a}/submissions/me    | 200",
        "GET  | /api/assignments/{a}/submissions       | 403",
        "POST | /api/teams/{t}/assignments             | 403",
        "POST | /api/assignments/{a}/submissions/code  | 400",
    })
    void 권한(String method, String path, int tuteeStatus) {
        var url = path.replace("{t}", "" + teamId).replace("{a}", "" + manualAssignment().get("id").asLong());
        var json = method.equals("GET") ? null : path.endsWith("code") ? "{\"language\":\"C\",\"code\":\"x\"}" : body("MANUAL", "[]");
        assertThat(call(method, url, null, json).status()).isEqualTo(401);
        assertThat(call(method, url, userToken(9), json).status()).isEqualTo(403);
        assertThat(call(method, url, tutee, json).status()).isEqualTo(tuteeStatus);
    }
}
