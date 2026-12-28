package com.sjcstp.tutoring.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.evidence.TestImages;
import com.sjcstp.tutoring.storage.StorageService;
import com.sjcstp.tutoring.support.IntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.StreamSupport;
import java.util.zip.ZipInputStream;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

class ReportApiTest extends IntegrationTest {
    private static final String BODY = """
            {"learningMethod":"문제 풀이","textbook":"교안","topic":"%s","content":"%s","achievements":"성과","suggestions":"건의",
             "nextPlan":"다음 계획","tutorEvaluation":"튜터 평가"%s}""";

    @Autowired StorageService storage;
    @Autowired EntityManagerFactory entityManagers;
    private String tutor;
    private String tutee;
    private long teamId;

    @BeforeEach
    void setUp() {
        clock.set(Instant.parse("2027-03-10T01:00:00Z"));
        teamId = team("FRESHMAN_SW", 2, 3);
        login();
    }

    private void login() {
        tutor = userToken(1);
        tutee = userToken(2);
    }

    private void advance(Duration duration) {
        clock.advance(duration);
        login();
    }

    /** 2번 튜티만 출석한 100분짜리 회차 */
    private long endedSession(long team) {
        var id = post("/api/teams/" + team + "/sessions", tutor, "{\"mode\":\"ONLINE\",\"onlineTool\":\"Zoom\"}").body().get("id").asLong();
        put("/api/sessions/" + id + "/attendances/" + user(2).getId(), tutor, null);
        advance(Duration.ofMinutes(100));
        assertThat(post("/api/sessions/" + id + "/end", tutor, null).status()).isEqualTo(200);
        return id;
    }

    private static String report(long sessionId) {
        return "/api/sessions/" + sessionId + "/weekly-report";
    }

    private void photos(long sessionId) {
        for (var kind : List.of("GROUP", "CONTENT")) {
            assertThat(upload("/api/sessions/" + sessionId + "/evidences", tutor, "kind=" + kind, "source=CAMERA",
                    new Part("image", "a.jpg", "image/jpeg", TestImages.photo(kind.equals("GROUP") ? 640 : 800, 480, "jpg"))).status()).isEqualTo(201);
        }
    }

    private void save(long sessionId) {
        assertThat(put(report(sessionId), tutor, BODY.formatted("주제", "내용", "")).status()).isEqualTo(200);
    }

    private long assignment(long sessionId, String title) {
        return post("/api/teams/" + teamId + "/assignments", tutor, """
                {"sessionId":%d,"title":"%s","description":"d","type":"MANUAL","dueAt":"2027-04-01T00:00:00Z","maxScore":10,"testCases":[]}"""
                .formatted(sessionId, title)).body().get("id").asLong();
    }

    private long submit(long assignmentId, int n) {
        return upload("/api/assignments/" + assignmentId + "/submissions", userToken(n),
                new Part("files", "a.jpg", "image/jpeg", TestImages.jpeg())).body().get("id").asLong();
    }

    private void grade(long submissionId, int score, String comment) {
        assertThat(put("/api/submissions/" + submissionId + "/grade", tutor, "{\"score\":%d,\"comment\":\"%s\"}".formatted(score, comment)).status())
                .isEqualTo(200);
    }

    private static List<String> strings(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asString).toList();
    }

    private record Docx(String fileName, String disposition, String text, int images) {}

    private Docx docx(String path, String token) throws Exception {
        HttpResponse<byte[]> res;
        try (var http = HttpClient.newHttpClient()) {
            res = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Authorization", "Bearer " + token).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.headers().firstValue("Content-Type")).contains("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        var disposition = res.headers().firstValue("Content-Disposition").orElseThrow();
        var entries = unzip(res.body());
        return new Docx(URLDecoder.decode(disposition.substring(disposition.indexOf("UTF-8''") + 7), StandardCharsets.UTF_8), disposition,
                new String(entries.get("word/document.xml"), StandardCharsets.UTF_8).replaceAll("<[^>]+>", ""),
                (int) entries.keySet().stream().filter(k -> k.startsWith("word/media/")).count());
    }

    private static Map<String, byte[]> unzip(byte[] body) throws IOException {
        var entries = new HashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(body))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) entries.put(e.getName(), zip.readAllBytes());
        }
        return entries;
    }

    @Test
    void 저장하고_제출하고_다시_연다() {
        var running = post("/api/teams/" + teamId + "/sessions", tutor, "{\"mode\":\"OFFLINE\"}").body().get("id").asLong();
        assertThat(get(report(running), tutor).code()).isEqualTo("SESSION_NOT_ENDED");
        assertThat(put(report(running), tutor, "{}").code()).isEqualTo("SESSION_NOT_ENDED");
        delete("/api/sessions/" + running, tutor);

        var s = endedSession(teamId);
        var draft = get(report(s), tutee).body();
        assertThat(draft.get("status").asString()).isEqualTo("DRAFT");
        assertThat(strings(draft.get("attendees"))).containsExactly("사용자1", "사용자2");
        assertThat(draft.get("participants").get(1)).isEqualTo(mapper.readTree("{\"name\":\"사용자2\",\"department\":\"컴퓨터공학과\"}"));
        assertThat(strings(draft.get("absentees"))).containsExactly("사용자3");
        assertThat(draft.get("updatedAt")).isEqualTo(draft.get("endedAt"));
        assertThat(draft.get("teamNumber").isNull()).isTrue();

        assertThat(post(report(s) + "/submit", tutor, null).code()).isEqualTo("EVIDENCE_REQUIRED");
        photos(s);
        assertThat(post(report(s) + "/submit", tutor, null).code()).isEqualTo("REPORT_INCOMPLETE");
        assertThat(put(report(s), tutor, BODY.formatted("가".repeat(201), "내용", "")).code()).isEqualTo("VALIDATION_FAILED");
        put(report(s), tutor, BODY.formatted("\\u0000", "내용", ""));
        assertThat(post(report(s) + "/submit", tutor, null).code()).isEqualTo("REPORT_INCOMPLETE");
        put(report(s), tutor, BODY.formatted("주제", " ", ""));
        assertThat(post(report(s) + "/submit", tutor, null).code()).isEqualTo("REPORT_INCOMPLETE");
        assertThat(post(report(s) + "/reopen", tutor, null).code()).isEqualTo("REPORT_NOT_SUBMITTED");

        // 빠진 칸 중 nextPlan, tutorEvaluation 은 저장된 값을 지킨다
        var saved = put(report(s), tutor, "{\"topic\":\"주제\",\"content\":\"내용\"}").body();
        assertThat(saved.get("nextPlan").asString()).isEqualTo("다음 계획");
        assertThat(saved.get("tutorEvaluation").asString()).isEqualTo("튜터 평가");
        assertThat(saved.get("textbook").asString()).isEmpty();

        advance(Duration.ofMinutes(5));
        var submitted = post(report(s) + "/submit", tutor, null).body();
        assertThat(submitted.get("status").asString()).isEqualTo("SUBMITTED");
        advance(Duration.ofMinutes(5));
        assertThat(post(report(s) + "/submit", tutor, null).body().get("updatedAt")).isEqualTo(submitted.get("updatedAt"));
        assertThat(put(report(s), tutor, "{}").code()).isEqualTo("REPORT_SUBMITTED");
        assertThat(delete("/api/sessions/" + s, tutor).code()).isEqualTo("REPORT_SUBMITTED");

        assertThat(post(report(s) + "/reopen", tutor, null).body().get("status").asString()).isEqualTo("DRAFT");
        save(s);
    }

    @Test
    void 활동평가는_초안을_따라가다가_제출하면_굳는다() {
        var s = endedSession(teamId);
        var a = assignment(s, "손풀이");
        assignment(s, "안 낸 과제");
        var submission = submit(a, 2);
        var evaluation = get(report(s), tutor).body().get("tuteeEvaluations");
        assertThat(evaluation.get(0).get("text").asString()).isEqualTo("손풀이: 채점 전\n안 낸 과제: 미제출");
        assertThat(evaluation.get(0).get("sources").get(0).has("passed")).isFalse();
        grade(submission, 8, "좋아요");
        assertThat(get(report(s), tutor).body().get("tuteeEvaluations").get(0).get("text").asString())
                .isEqualTo("손풀이: 8/10점. 좋아요\n안 낸 과제: 미제출");

        var id2 = user(2).getId();
        var id3 = user(3).getId();
        var edit = ",\"tuteeEvaluations\":[{\"userId\":%d,\"text\":\"%s\"},{\"userId\":%d,\"text\":\"%s\"}]";
        var edited = put(report(s), tutor, BODY.formatted("주제", "내용", edit.formatted(id2, "손풀이: 8/10점. 좋아요\\n안 낸 과제: 미제출", id3, "결석")))
                .body().get("tuteeEvaluations");
        // 초안과 같은 문장은 고친 것으로 보지 않는다
        assertThat(edited.get(0).get("editedByTutor").asBoolean()).isFalse();
        assertThat(edited.get(1).get("editedByTutor").asBoolean()).isTrue();
        assertThat(edited.get(1).get("text").asString()).isEqualTo("결석");
        var reverted = put(report(s), tutor, BODY.formatted("주제", "내용", edit.formatted(id2, "", id3, " "))).body().get("tuteeEvaluations");
        assertThat(reverted.get(1).get("editedByTutor").asBoolean()).isFalse();
        assertThat(put(report(s), tutor, BODY.formatted("주제", "내용", edit.formatted(id2, "", user(1).getId(), "x"))).code()).isEqualTo("VALIDATION_FAILED");

        photos(s);
        post(report(s) + "/submit", tutor, null);
        grade(submission, 3, "다시");
        assertThat(get(report(s), tutor).body().get("tuteeEvaluations").get(0).get("text").asString()).startsWith("손풀이: 8/10점");
        post(report(s) + "/reopen", tutor, null);
        assertThat(get(report(s), tutor).body().get("tuteeEvaluations").get(0).get("text").asString()).startsWith("손풀이: 3/10점. 다시");
    }

    /** 화면은 튜터가 고친 항목만 보낸다. */
    @Test
    void 보내지_않은_활동평가는_그대로_둔다() {
        var s = endedSession(teamId);
        var edit = ",\"tuteeEvaluations\":[{\"userId\":%d,\"text\":\"%s\"}]";
        put(report(s), tutor, BODY.formatted("주제", "내용", edit.formatted(user(2).getId(), "2번 문장")));
        put(report(s), tutor, BODY.formatted("주제", "내용", edit.formatted(user(3).getId(), "3번 문장")));
        // 빈 배열은 바꾼 것이 없다는 뜻이다
        put(report(s), tutor, BODY.formatted("주제", "내용", ",\"tuteeEvaluations\":[]"));
        var evaluations = put(report(s), tutor, BODY.formatted("주제", "내용", "")).body().get("tuteeEvaluations");
        assertThat(evaluations.get(0).get("text").asString()).isEqualTo("2번 문장");
        assertThat(evaluations.get(1).get("text").asString()).isEqualTo("3번 문장");
    }

    @Test
    void 초안을_그대로_보내면_고친_것으로_보지_않는다() {
        var s = endedSession(teamId);
        var submission = submit(assignment(s, "과제"), 2);
        assertThat(put("/api/submissions/" + submission + "/grade", tutor, "{\"score\":1,\"comment\":\"%s\"}".formatted("가".repeat(1001))).code())
                .isEqualTo("VALIDATION_FAILED");
        for (var comment : List.of("끝에 공백 \\n ", "😀".repeat(500))) {
            grade(submission, 1, comment);
            var draft = get(report(s), tutor).body().get("tuteeEvaluations").get(0).get("text");
            var saved = put(report(s), tutor, BODY.formatted("주제", "내용", ",\"tuteeEvaluations\":[{\"userId\":%d,\"text\":%s}]"
                    .formatted(user(2).getId(), draft)));
            assertThat(saved.status()).isEqualTo(200);
            assertThat(saved.body().get("tuteeEvaluations").get(0).get("editedByTutor").asBoolean()).isFalse();
        }
    }

    @Test
    void 튜티는_자기_활동평가만_본다() {
        var s = endedSession(teamId);
        var a = assignment(s, "손풀이");
        grade(submit(a, 2), 8, "COMMENT_FOR_2");
        grade(submit(a, 3), 3, "COMMENT_FOR_3");
        photos(s);
        save(s);
        assertOwnEvaluationOnly(s);
        // 제출하면 굳은 문장을 보여 주는데 거기에도 모두의 평가가 있다
        post(report(s) + "/submit", tutor, null);
        assertOwnEvaluationOnly(s);

        for (var path : List.of("/api/teams/" + teamId, "/api/teams/" + teamId + "/dashboard", "/api/teams/" + teamId + "/sessions",
                "/api/sessions/" + s, "/api/teams/" + teamId + "/assignments", "/api/assignments/" + a,
                "/api/assignments/" + a + "/submissions/me", "/api/notifications")) {
            var res = get(path, tutee);
            assertThat(res.status()).as(path).isEqualTo(200);
            assertThat(res.text()).as(path).doesNotContain("COMMENT_FOR_3", "3/10");
        }
        // 나중에 들어온 튜티는 이 회차에 자기 평가가 없다
        join(teamId, 4);
        assertThat(get(report(s), userToken(4)).body().get("tuteeEvaluations")).isEmpty();
    }

    private void assertOwnEvaluationOnly(long sessionId) {
        assertThat(get(report(sessionId), tutor).body().get("tuteeEvaluations")).hasSize(2);
        for (var n : List.of(2, 3)) {
            var res = get(report(sessionId), userToken(n));
            assertThat(res.body().get("tuteeEvaluations")).hasSize(1);
            assertThat(res.body().get("tuteeEvaluations").get(0).get("userId").asLong()).isEqualTo(user(n).getId());
            assertThat(res.text()).contains("COMMENT_FOR_" + n).doesNotContain("COMMENT_FOR_" + (5 - n));
        }
    }

    @Test
    void 제출과_삭제가_겹쳐도_하나만_된다() throws Exception {
        for (var round = 0; round < 3; round++) {
            var s = endedSession(teamId);
            photos(s);
            save(s);
            var turn = new AtomicInteger();
            var statuses = concurrently(2, () -> turn.getAndIncrement() == 0
                    ? post(report(s) + "/submit", tutor, null).status() : delete("/api/sessions/" + s, tutor).status());
            // 제출이 먼저면 삭제는 409, 삭제가 먼저면 제출은 404
            assertThat(statuses.stream().sorted().toList()).isIn(List.of(200, 409), List.of(204, 404));
        }
    }

    @Test
    void 회차가_끝난_뒤_승인된_튜티는_세지_않는다() {
        var s = endedSession(teamId);
        advance(Duration.ofDays(1));
        join(teamId, 4);
        assertThat(strings(get(report(s), tutor).body().get("absentees"))).containsExactly("사용자3");
        assertThat(get(report(s), tutor).body().get("tuteeEvaluations")).hasSize(2);
        var stats = get("/api/teams/" + teamId + "/result-report", tutor).body().get("tutees");
        assertThat(StreamSupport.stream(stats.spliterator(), false).map(t -> t.get("absences").asInt())).containsExactly(0, 1, 0);
        // 튜티 2명 중 1명이면 인정. 3명으로 세면 인정되지 않는다
        assertThat(get("/api/teams/" + teamId + "/dashboard", tutor).body().get("validSessionCount").asInt()).isEqualTo(1);
    }

    /** 튜티 3명 중 1명 출석이면 미달, 2명이면 인정이다. 네 화면이 같은 대상을 세야 한다. */
    @Test
    void 나중에_승인됐어도_출석_기록이_있으면_참여_대상이다() {
        var s = endedSession(teamId);
        advance(Duration.ofDays(1));
        join(teamId, 4);
        join(teamId, 5);
        assertParticipation(s, List.of("사용자1", "사용자2"), List.of("사용자3"), List.of(0, 1, 0, 0), 1);

        assertThat(put("/api/sessions/" + s + "/attendances/" + user(4).getId(), tutor, null).status()).isEqualTo(200);
        assertParticipation(s, List.of("사용자1", "사용자2", "사용자4"), List.of("사용자3"), List.of(0, 1, 0, 0), 1);

        // 대상이 2, 3, 4번 세 명이 됐으므로 한 명만 남으면 모자란다
        delete("/api/sessions/" + s + "/attendances/" + user(2).getId(), tutor);
        assertParticipation(s, List.of("사용자1", "사용자4"), List.of("사용자2", "사용자3"), List.of(1, 1, 0, 0), 0);

        // 출석을 취소하면 다시 대상에서 빠진다
        delete("/api/sessions/" + s + "/attendances/" + user(4).getId(), tutor);
        assertParticipation(s, List.of("사용자1"), List.of("사용자2", "사용자3"), List.of(1, 1, 0, 0), 0);
    }

    /** 분자와 분모에 같은 집합을 쓴다. 2명 중 1명이면 인정이다. */
    @Test
    void 나중에_승인된_튜티의_출석도_이수_판정에_센다() {
        var other = post("/api/teams", tutor, "{\"name\":\"나\",\"subject\":\"C\",\"program\":\"STUDENT_LEARNING\",\"track\":\"CORE\"}")
                .body().get("id").asLong();
        join(other, 2);
        var s = endedSession(other);
        delete("/api/sessions/" + s + "/attendances/" + user(2).getId(), tutor);
        advance(Duration.ofDays(1));
        join(other, 4);
        assertThat(get("/api/teams/" + other + "/dashboard", tutor).body().get("validSessionCount").asInt()).isZero();
        put("/api/sessions/" + s + "/attendances/" + user(4).getId(), tutor, null);
        assertThat(get("/api/teams/" + other + "/dashboard", tutor).body().get("validSessionCount").asInt()).isEqualTo(1);
    }

    private void assertParticipation(long sessionId, List<String> attendees, List<String> absentees, List<Integer> absences, int validSessions) {
        var weekly = get(report(sessionId), tutor).body();
        assertThat(strings(weekly.get("attendees"))).isEqualTo(attendees);
        assertThat(strings(weekly.get("absentees"))).isEqualTo(absentees);
        assertThat(weekly.get("tuteeEvaluations")).hasSize(attendees.size() - 1 + absentees.size());
        var stats = get("/api/teams/" + teamId + "/result-report", tutor).body().get("tutees");
        assertThat(StreamSupport.stream(stats.spliterator(), false).map(t -> t.get("absences").asInt()).toList()).isEqualTo(absences);
        assertThat(get("/api/teams/" + teamId + "/dashboard", tutor).body().get("validSessionCount").asInt()).isEqualTo(validSessions);
    }

    @Test
    void 결과보고서() {
        var empty = get("/api/teams/" + teamId + "/result-report", tutor).body();
        assertThat(empty.get("rows")).isEmpty();
        assertThat(empty.get("periodStart").isNull()).isTrue();

        var s = endedSession(teamId);
        save(s);
        advance(Duration.ofDays(7));
        endedSession(teamId);
        var a = assignment(s, "과제");
        assignment(s, "과제2");
        grade(submit(a, 2), 8, "");
        grade(submit(a, 2), 6, "");
        submit(a, 3);
        var r = get("/api/teams/" + teamId + "/result-report", tutor).body();
        assertThat(r.get("totalSessions").asInt()).isEqualTo(2);
        assertThat(r.get("totalMinutes").asInt()).isEqualTo(200);
        assertThat(r.get("rows").get(0).get("place").asString()).isEqualTo("온라인 (Zoom)");
        assertThat(r.get("rows").get(0).get("learningMethod").asString()).isEqualTo("문제 풀이");
        assertThat(r.get("rows").get(1).get("topic").asString()).isEmpty();
        // 다시 낸 것은 최신만 센다
        assertThat(r.get("tutees").get(0).get("submissionRate").asDouble()).isEqualTo(0.5);
        assertThat(r.get("tutees").get(0).get("averageScoreRate").asDouble()).isEqualTo(0.6);
        assertThat(r.get("tutees").get(1).get("averageScoreRate").isNull()).isTrue();
        assertThat(r.get("assignments").get(0).get("submissionRate").asDouble()).isEqualTo(1);
        assertThat(r.get("assignments").get(0).get("sessionNumber").asInt()).isEqualTo(1);
        assertThat(r.get("assignments").get(1).get("submissionRate").asDouble()).isZero();
    }

    @Test
    void 문서를_내려받는다() throws Exception {
        var s = endedSession(teamId);
        photos(s);
        put(report(s), tutor, BODY.formatted("{{topic}} <b>", "줄1\\n줄2 😀", ""));
        var weekly = docx(report(s) + "/docx", tutor);
        assertThat(weekly.fileName()).isEqualTo("[고양이] 27-1 창의나눔튜터링(신입생SW역량) 1주차 주간학습보고서.docx");
        assertThat(weekly.text()).contains("고양이", "사용자3", "{{topic}} &lt;b>", "줄2 😀", "다음 계획");
        var result = docx("/api/teams/" + teamId + "/result-report/docx", tutor);
        assertThat(result.fileName()).isEqualTo("[고양이] 27-1 창의나눔튜터링(신입생SW역량) 결과보고서.docx");
        assertThat(result.text()).contains("20000002", "{{topic}}");
        var essay = docx("/api/teams/" + teamId + "/essay/docx", tutee);
        assertThat(essay.fileName()).isEqualTo("[고양이] 사용자2_27-1 창의나눔튜터링(신입생SW역량) 튜티 소감문.docx");
        assertThat(essay.text()).contains("20000002", "사용자2").doesNotContain("사용자1");
        assertThat(get("/api/teams/" + teamId + "/essay/docx", tutor).code()).isEqualTo("NOT_TUTEE");

        // 사진이 저장소에서 지워져도 보고서와 화면이 열린다
        storage.deleteQuietly(jdbc.queryForList("select object_key from evidences", String.class));
        var without = docx(report(s) + "/docx", tutor);
        assertThat(without.images()).isEqualTo(weekly.images() - 2);
        assertThat(get(report(s), tutor).body().get("evidences")).hasSize(2);
    }

    @Test
    void 재학생_양식과_헤더_주입() throws Exception {
        var student = post("/api/teams", tutor,
                "{\"name\":\"a\\\"; x=1\\r\\nSet-Cookie: b/한글\",\"subject\":\"C\",\"program\":\"STUDENT_LEARNING\",\"track\":\"CORE\"}");
        assertThat(student.status()).isEqualTo(201);
        var id = student.body().get("id").asLong();
        join(id, 2);
        var s = endedSession(id);
        assertThat(get(report(s), tutor).body().get("tuteeEvaluations")).isEmpty();
        // 재학생 주간보고서에는 활동평가가 없어 튜티도 받는다
        var weekly = docx(report(s) + "/docx", tutee);
        assertThat(weekly.disposition()).startsWith("attachment;").doesNotContain("Set-Cookie:", "\r", "\n");
        assertThat(weekly.fileName()).endsWith("한글]1회차.docx").doesNotContain("/", "\"");
        assertThat(docx("/api/teams/" + id + "/result-report/docx", tutor).fileName())
                .startsWith("[a").endsWith("한글]창의나눔튜터링_결과보고서(튜터용).docx");
        assertThat(get("/api/teams/" + id + "/essay/docx", tutee).code()).isEqualTo("ESSAY_NOT_SUPPORTED");
    }

    @Test
    void 대시보드와_체크리스트() {
        var url = "/api/teams/" + teamId + "/dashboard";
        var s = endedSession(teamId);
        var d = get(url, tutee).body();
        assertThat(d.get("sessionCount").asInt()).isEqualTo(1);
        assertThat(d.get("totalMinutes").asInt()).isEqualTo(100);
        assertThat(d.get("offlineCount").asInt()).isZero();
        assertThat(d.get("criteria").get("minSessions").asInt()).isEqualTo(7);
        assertThat(d.get("pendingWeeklyReports").get(0).asLong()).isEqualTo(s);
        assertThat(d.get("alerts").get(0)).isEqualTo(mapper.readTree(
                "{\"level\":\"WARNING\",\"message\":\"1회차 주간보고서를 아직 제출하지 않았습니다.\",\"link\":\"/teams/%d/sessions/%d/report\"}".formatted(teamId, s)));
        assertThat(d.get("alerts").get(1)).isEqualTo(mapper.readTree("{\"level\":\"INFO\",\"message\":\"활동 횟수: 6회 더 필요합니다.\"}"));

        delete("/api/sessions/" + s + "/attendances/" + user(2).getId(), tutor);
        assertThat(get(url, tutor).text()).contains("튜티 참여 인원이 기준보다 적은 회차가 1회");
        patch("/api/sessions/" + s + "/end-time", tutor, "{\"endedAt\":\"2027-03-10T02:00:00Z\"}");
        assertThat(get(url, tutor).text()).contains("회당 90분 미만 회차가 1회");

        var checked = put("/api/teams/" + teamId + "/checklist/OT", tutor, "{\"done\":true}").body().get("checklist");
        assertThat(checked.get(0)).isEqualTo(mapper.readTree("{\"key\":\"OT\",\"label\":\"OT 참석\",\"done\":true}"));
        assertThat(checked.get(1).get("done").asBoolean()).isFalse();
        assertThat(put("/api/teams/" + teamId + "/checklist/OT", tutor, "{\"done\":false}").body().get("checklist").get(0).get("done").asBoolean()).isFalse();
        assertThat(put("/api/teams/" + teamId + "/checklist/NOPE", tutor, "{\"done\":true}").code()).isEqualTo("VALIDATION_FAILED");
        assertThat(put("/api/teams/" + teamId + "/checklist/OT", tutor, "{}").code()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void 회차가_늘어도_쿼리_수가_같다() {
        for (var path : List.of("/dashboard", "/sessions", "/result-report")) {
            endedSession(teamId);
            var one = queries("/api/teams/" + teamId + path);
            for (var i = 0; i < 4; i++) endedSession(teamId);
            assertThat(queries("/api/teams/" + teamId + path)).as(path).isEqualTo(one);
        }
    }

    private long queries(String path) {
        var statistics = entityManagers.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        assertThat(get(path, tutor).status()).isEqualTo(200);
        var count = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        assertThat(count).isPositive();
        return count;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "GET  | /api/sessions/{s}/weekly-report         |    | 200",
        "PUT  | /api/sessions/{s}/weekly-report         | {} | 403",
        "POST | /api/sessions/{s}/weekly-report/submit  |    | 403",
        "POST | /api/sessions/{s}/weekly-report/reopen  |    | 403",
        "GET  | /api/sessions/{s}/weekly-report/docx    |    | 403",
        "GET  | /api/teams/{t}/dashboard                |    | 200",
        "PUT  | /api/teams/{t}/checklist/OT             | {\"done\":true} | 403",
        "GET  | /api/teams/{t}/result-report            |    | 403",
        "GET  | /api/teams/{t}/result-report/docx       |    | 403",
        "GET  | /api/teams/{t}/essay/docx               |    | 200",
    })
    void 권한(String method, String path, String body, int tuteeStatus) {
        var url = path.replace("{t}", "" + teamId).replace("{s}", "" + endedSession(teamId));
        assertThat(call(method, url, null, body).status()).isEqualTo(401);
        var outsider = call(method, url, userToken(9), body);
        assertThat(outsider.status()).isEqualTo(403);
        assertThat(outsider.code()).isEqualTo("FORBIDDEN");
        assertThat(call(method, url, tutee, body).status()).isEqualTo(tuteeStatus);
    }
}
