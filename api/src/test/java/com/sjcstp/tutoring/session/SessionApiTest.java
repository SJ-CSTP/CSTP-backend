package com.sjcstp.tutoring.session;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.evidence.TestImages;
import com.sjcstp.tutoring.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

class SessionApiTest extends IntegrationTest {
    private static final String OFFLINE = "{\"mode\":\"OFFLINE\",\"place\":{\"building\":\"대양AI센터\",\"detail\":\"5층\"}}";

    private String tutor;
    private String tutee;
    private long teamId;

    @BeforeEach
    void setUp() {
        clock.set(Instant.parse("2027-03-10T01:00:30Z"));
        teamId = team("FRESHMAN_SW", 2, 3);
        tutor = userToken(1);
        tutee = userToken(2);
    }

    /** 토큰은 30분이면 만료되므로 시간을 보낸 뒤 새로 받는다. */
    private void advance(Duration duration) {
        clock.advance(duration);
        tutor = userToken(1);
        tutee = userToken(2);
    }

    private JsonNode start() {
        var res = post("/api/teams/" + teamId + "/sessions", tutor, OFFLINE);
        assertThat(res.status()).isEqualTo(201);
        return res.body();
    }

    private String path(JsonNode session, String rest) {
        return "/api/sessions/" + session.get("id").asLong() + rest;
    }

    private JsonNode ended(int minutes) {
        var s = start();
        advance(Duration.ofMinutes(minutes));
        assertThat(post(path(s, "/end"), tutor, null).status()).isEqualTo(200);
        return s;
    }

    private void submitReport(JsonNode session) {
        jdbc.update("""
                insert into weekly_reports (session_id, learning_method, textbook, topic, content, achievements, suggestions, next_plan, tutor_evaluation, status, updated_at)
                values (?, '', '', '주제', '내용', '', '', '', '', 'SUBMITTED', now(6))""", session.get("id").asLong());
    }

    private Response attend(JsonNode session, String token, String code) {
        return post(path(session, "/attendance"), token, "{\"code\":\"%s\"}".formatted(code));
    }

    private Response photo(JsonNode session, String kind, String source) {
        return upload(path(session, "/evidences"), tutor, "kind=" + kind, "source=" + source,
                new Part("image", "a.jpg", "image/jpeg", TestImages.jpeg()));
    }

    private List<String> corrections() {
        return jdbc.queryForList("select type from session_corrections order by id", String.class);
    }

    @Test
    void 시작부터_종료까지() {
        var s = start();
        assertThat(s.get("number").asInt()).isEqualTo(1);
        assertThat(s.get("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(s.get("place")).isEqualTo(mapper.readTree("{\"building\":\"대양AI센터\",\"detail\":\"5층\"}"));
        assertThat(s.get("onlineTool").isNull()).isTrue();
        assertThat(s.get("endedAt").isNull()).isTrue();
        assertThat(s.get("attendanceCode").asString()).matches("[1-9]\\d{3}");
        assertThat(s.get("weeklyReportStatus").asString()).isEqualTo("NONE");
        // 출석 코드는 튜터에게만 보인다
        assertThat(get(path(s, ""), tutee).body().has("attendanceCode")).isFalse();
        assertThat(get("/api/teams/" + teamId + "/sessions", tutee).text()).doesNotContain("attendanceCode");

        advance(Duration.ofSeconds(90 * 60 + 59));
        var end = post(path(s, "/end"), tutor, null);
        assertThat(end.body().get("durationMinutes").asInt()).isEqualTo(90);
        assertThat(end.body().get("endedAt").asString()).isEqualTo("2027-03-10T02:31:29Z");
        assertThat(end.body().has("attendanceCode")).isFalse();
        assertThat(post(path(s, "/end"), tutor, null).code()).isEqualTo("ALREADY_ENDED");

        assertThat(start().get("number").asInt()).isEqualTo(2);
        var list = get("/api/teams/" + teamId + "/sessions", tutor).body();
        assertThat(list.get(0).get("number").asInt()).isEqualTo(2);
        assertThat(list.get(1).get("number").asInt()).isEqualTo(1);
    }

    @Test
    void 동시에_시작해도_하나만_생긴다() throws Exception {
        var results = concurrently(5, () -> post("/api/teams/" + teamId + "/sessions", tutor, OFFLINE));
        assertThat(results.stream().map(Response::status)).containsOnlyOnce(201);
        assertThat(results.stream().filter(r -> r.status() != 201)).allMatch(r -> r.code().equals("SESSION_IN_PROGRESS"));
    }

    @Test
    void 온라인_도구는_온라인일_때만_남는다() {
        var s = start();
        var online = patch(path(s, "/place"), tutor, "{\"mode\":\"ONLINE\",\"place\":{\"building\":\"x\",\"detail\":\"\"},\"onlineTool\":\" Zoom \"}").body();
        assertThat(online.get("onlineTool").asString()).isEqualTo("Zoom");
        assertThat(online.get("place").isNull()).isTrue();
        var offline = patch(path(s, "/place"), tutor, "{\"mode\":\"OFFLINE\",\"place\":{\"building\":\"도서관\",\"detail\":\"\"},\"onlineTool\":\"Zoom\"}").body();
        assertThat(offline.get("onlineTool").isNull()).isTrue();
        assertThat(patch(path(s, "/place"), tutor, "{\"mode\":\"ONLINE\",\"onlineTool\":\"%s\"}".formatted("가".repeat(51))).code()).isEqualTo("VALIDATION_FAILED");
        var blankTool = patch(path(s, "/place"), tutor, "{\"mode\":\"ONLINE\",\"onlineTool\":\"\\u0000\"}").body();
        assertThat(blankTool.get("onlineTool").isNull()).isTrue();
        for (var place : List.of("{\"building\":\"%s\"}", "{\"building\":\"a\",\"detail\":\"%s\"}")) {
            var tooLong = "{\"mode\":\"OFFLINE\",\"place\":%s}".formatted(place.formatted("가".repeat(101)));
            assertThat(patch(path(s, "/place"), tutor, tooLong).code()).isEqualTo("VALIDATION_FAILED");
            assertThat(post("/api/teams/" + teamId + "/sessions", tutor, tooLong).code()).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(patch(path(s, "/place"), tutor, "{}").code()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void 출석() throws Exception {
        var s = start();
        var code = s.get("attendanceCode").asString();
        assertThat(attend(s, tutor, code).code()).isEqualTo("NOT_TUTEE");
        assertThat(attend(s, userToken(9), code).status()).isEqualTo(403);
        var results = concurrently(5, () -> attend(s, tutee, code));
        assertThat(results).allMatch(r -> r.status() == 200);
        assertThat(results.getFirst().body().has("attendanceCode")).isFalse();
        var view = get(path(s, ""), tutor).body().get("attendances");
        assertThat(view).hasSize(1);
        assertThat(view.get(0).propertyNames()).containsExactlyInAnyOrder("userId", "name", "attendedAt");
        post(path(s, "/end"), tutor, null);
        assertThat(attend(s, userToken(3), code).code()).isEqualTo("SESSION_NOT_IN_PROGRESS");
    }

    @Test
    void 코드를_5번_틀리면_1분_막는다() throws Exception {
        var s = start();
        // 한꺼번에 보내도 5번까지만 확인해 준다
        var results = concurrently(10, () -> attend(s, tutee, "0000").code());
        assertThat(results.stream().filter("INVALID_ATTENDANCE_CODE"::equals)).hasSize(5);
        assertThat(results.stream().filter("TOO_MANY_ATTEMPTS"::equals)).hasSize(5);
        var code = s.get("attendanceCode").asString();
        assertThat(attend(s, tutee, code).status()).isEqualTo(429);
        assertThat(attend(s, userToken(3), code).status()).isEqualTo(200);
    }

    @Test
    void 종료_시각은_앞당기기만_한다() {
        var running = start();
        assertThat(patch(path(running, "/end-time"), tutor, "{\"endedAt\":\"2027-03-10T01:30:30Z\"}").code()).isEqualTo("SESSION_NOT_ENDED");
        advance(Duration.ofMinutes(120));
        post(path(running, "/end"), tutor, null);
        for (var bad : List.of("2027-03-10T01:00:30Z", "2027-03-10T03:00:30Z", "2027-03-10T04:00:00Z")) {
            assertThat(patch(path(running, "/end-time"), tutor, "{\"endedAt\":\"%s\"}".formatted(bad)).code()).isEqualTo("INVALID_END_TIME");
        }
        assertThat(patch(path(running, "/end-time"), tutor, "{\"endedAt\":\"nope\"}").code()).isEqualTo("VALIDATION_FAILED");
        assertThat(patch(path(running, "/end-time"), tutor, "{}").code()).isEqualTo("INVALID_END_TIME");
        var ok = patch(path(running, "/end-time"), tutor, "{\"endedAt\":\"2027-03-10T02:30:30Z\"}").body();
        assertThat(ok.get("durationMinutes").asInt()).isEqualTo(90);
        assertThat(corrections()).containsExactly("END_TIME");
    }

    @Test
    void 종료_시각을_앞당기면_늦은_출석도_맞춘다() {
        var s = start();
        var code = s.get("attendanceCode").asString();
        attend(s, tutee, code);
        advance(Duration.ofMinutes(100));
        attend(s, userToken(3), code);
        post(path(s, "/end"), tutor, null);
        var attendances = patch(path(s, "/end-time"), tutor, "{\"endedAt\":\"2027-03-10T02:30:30Z\"}").body().get("attendances");
        assertThat(attendances.get(0).get("attendedAt").asString()).isEqualTo("2027-03-10T01:00:30Z");
        assertThat(attendances.get(1).get("attendedAt").asString()).isEqualTo("2027-03-10T02:30:30Z");
        assertThat(get(path(s, ""), tutor).body().get("attendances")).isEqualTo(attendances);
        assertThat(get(path(s, ""), tutor).body().get("durationMinutes").asInt()).isEqualTo(90);
    }

    @Test
    void 회차를_지우면_그_회차의_알림도_지운다() {
        var first = ended(100);
        var second = ended(100);
        for (var link : List.of("/teams/%d/sessions/%d/report".formatted(teamId, first.get("id").asLong()),
                "/teams/%d/sessions/%d/report".formatted(teamId, second.get("id").asLong()),
                "/teams/%d/sessions/%d0/report".formatted(teamId, first.get("id").asLong()), "/teams/" + teamId)) {
            jdbc.update("insert into notifications (user_id, message, link, is_read, dedupe_key, created_at) values (?, 'm', ?, false, ?, now(6))",
                    user(1).getId(), link, link);
        }
        delete(path(first, ""), tutor);
        assertThat(jdbc.queryForList("select link from notifications", String.class)).hasSize(3)
                .noneMatch(l -> l.contains("/sessions/" + first.get("id").asLong() + "/"));
    }

    @Test
    void 출석을_직접_넣고_뺀다() {
        var s = ended(100);
        var target = user(2).getId();
        advance(Duration.ofHours(3));
        var added = put(path(s, "/attendances/" + target), tutor, null).body();
        // 끝난 회차면 종료 시각으로 적는다
        assertThat(added.get("attendances").get(0).get("attendedAt")).isEqualTo(added.get("endedAt"));
        assertThat(put(path(s, "/attendances/" + target), tutor, null).body().get("attendances")).hasSize(1);
        assertThat(put(path(s, "/attendances/" + user(1).getId()), tutor, null).code()).isEqualTo("NOT_TUTEE");
        assertThat(put(path(s, "/attendances/" + user(9).getId()), tutor, null).code()).isEqualTo("NOT_TUTEE");
        assertThat(delete(path(s, "/attendances/" + target), tutor).body().get("attendances")).isEmpty();
        assertThat(delete(path(s, "/attendances/" + target), tutor).status()).isEqualTo(200);
        assertThat(corrections()).containsExactly("ATTENDANCE_ADD", "ATTENDANCE_REMOVE");
    }

    @Test
    void 회차를_지우면_번호를_당기고_과제는_연결만_푼다() {
        var first = ended(100);
        var second = ended(100);
        var third = start();
        put(path(first, "/attendances/" + user(2).getId()), tutor, null);
        var url = photo(first, "GROUP", "CAMERA").body().get("imageUrl").asString();
        jdbc.update("""
                insert into assignments (team_id, session_id, title, description, type, due_at, max_score, time_limit_ms, memory_limit_mb, created_at)
                values (?, ?, 't', 'd', 'MANUAL', now(6), 10, 1000, 128, now(6))""", teamId, first.get("id").asLong());

        assertThat(delete(path(first, ""), tutor).status()).isEqualTo(204);

        assertThat(get(path(first, ""), tutor).status()).isEqualTo(404);
        assertThat(get(path(second, ""), tutor).body().get("number").asInt()).isEqualTo(1);
        assertThat(get(path(third, ""), tutor).body().get("number").asInt()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from assignments where session_id is null", Integer.class)).isEqualTo(1);
        assertThat(corrections()).contains("DELETE");
        assertThat(download(url).statusCode()).isEqualTo(404);
        // 진행 중인 회차도 지울 수 있다
        assertThat(delete(path(third, ""), tutor).status()).isEqualTo(204);
        assertThat(start().get("number").asInt()).isEqualTo(2);
    }

    @Test
    void 뒤_회차_보고서를_냈으면_지울_수_없다() {
        var first = ended(100);
        submitReport(ended(100));
        assertThat(delete(path(first, ""), tutor).code()).isEqualTo("LATER_REPORT_SUBMITTED");
    }

    @Test
    void 보고서를_내면_기록을_바꿀_수_없다() {
        var s = ended(100);
        var evidenceId = photo(s, "GROUP", "CAMERA").body().get("id").asLong();
        submitReport(s);
        assertThat(List.of(
                delete(path(s, ""), tutor), patch(path(s, "/place"), tutor, OFFLINE),
                patch(path(s, "/end-time"), tutor, "{\"endedAt\":\"2027-03-10T01:30:00Z\"}"),
                put(path(s, "/attendances/" + user(2).getId()), tutor, null), delete(path(s, "/attendances/" + user(2).getId()), tutor),
                photo(s, "GROUP", "CAMERA"), delete(path(s, "/evidences/" + evidenceId), tutor)))
                .allMatch(r -> r.status() == 409 && r.code().equals("REPORT_SUBMITTED"));
        assertThat(get(path(s, ""), tutee).body().get("weeklyReportStatus").asString()).isEqualTo("SUBMITTED");
    }

    @Test
    void 동시에_지워도_번호가_어긋나지_않는다() throws Exception {
        var sessions = new ConcurrentLinkedQueue<>(List.of(ended(100), ended(100), ended(100), ended(100)));
        ended(100);
        concurrently(4, () -> delete(path(sessions.poll(), ""), tutor).status()).forEach(s -> assertThat(s).isEqualTo(204));
        var list = get("/api/teams/" + teamId + "/sessions", tutor).body();
        assertThat(StreamSupport.stream(list.spliterator(), false).map(s -> s.get("number").asInt())).containsExactly(1);
    }

    @Test
    void 증빙을_올리고_바꾸고_지운다() {
        var s = start();
        var first = photo(s, "GROUP", "CAMERA");
        assertThat(first.status()).isEqualTo(201);
        assertThat(first.body().propertyNames()).containsExactlyInAnyOrder("id", "kind", "source", "imageUrl", "capturedAt");
        assertThat(first.body().get("capturedAt").asString()).isEqualTo("2027-03-10T01:00:30Z");
        var firstUrl = first.body().get("imageUrl").asString();
        var file = download(firstUrl);
        assertThat(file.statusCode()).isEqualTo(200);
        assertThat(file.headers().firstValue("Content-Type")).contains("image/jpeg");
        assertThat(TestImages.read(file.body()).getWidth()).isEqualTo(640);
        assertThat(download(firstUrl.replaceFirst("\\?.*", "")).statusCode()).isEqualTo(403);

        var second = photo(s, "GROUP", "CAMERA").body();
        photo(s, "CONTENT", "CAMERA");
        assertThat(get(path(s, ""), tutee).body().get("evidences")).hasSize(2);
        assertThat(download(firstUrl).statusCode()).isEqualTo(404);
        assertThat(delete(path(s, "/evidences/" + second.get("id").asLong()), tutor).status()).isEqualTo(204);
        assertThat(delete(path(s, "/evidences/" + second.get("id").asLong()), tutor).status()).isEqualTo(204);
        assertThat(get(path(s, ""), tutor).body().get("evidences")).hasSize(1);
    }

    /** 앞 회차를 지우면 번호가 당겨지므로 사진에는 번호를 새기지 않는다. */
    @Test
    void 워터마크에_회차_번호가_없다() {
        var first = start();
        post(path(first, "/end"), tutor, null);
        var one = download(photo(first, "GROUP", "CAMERA").body().get("imageUrl").asString()).body();
        var two = download(photo(start(), "GROUP", "CAMERA").body().get("imageUrl").asString()).body();
        assertThat(two).isEqualTo(one);
    }

    @Test
    void 화면_캡처가_있으면_대면으로_바꿀_수_없다() {
        var s = start();
        patch(path(s, "/place"), tutor, "{\"mode\":\"ONLINE\",\"onlineTool\":\"Zoom\"}");
        photo(s, "GROUP", "SCREEN");
        photo(s, "CONTENT", "CAMERA");
        assertThat(patch(path(s, "/place"), tutor, OFFLINE).code()).isEqualTo("SCREEN_ONLY_ONLINE");
        assertThat(get(path(s, ""), tutor).body().get("mode").asString()).isEqualTo("ONLINE");
        assertThat(patch(path(s, "/place"), tutor, "{\"mode\":\"ONLINE\"}").status()).isEqualTo(200);
        photo(s, "GROUP", "CAMERA");
        assertThat(patch(path(s, "/place"), tutor, OFFLINE).status()).isEqualTo(200);
    }

    @Test
    void 파일_수가_너무_많으면_400() {
        var parts = new ArrayList<Object>(List.of("kind=GROUP", "source=CAMERA"));
        for (var i = 0; i < 60; i++) parts.add(new Part("image", i + ".jpg", "image/jpeg", new byte[] {1}));
        var res = upload(path(start(), "/evidences"), tutor, parts.toArray());
        assertThat(res.status()).isEqualTo(400);
        assertThat(res.code()).isEqualTo("VALIDATION_FAILED");
        assertThat(res.text()).contains("개수");
    }

    @Test
    void 증빙_입력을_확인한다() {
        var s = start();
        var url = path(s, "/evidences");
        assertThat(upload(url, tutor, "kind=GROUP", "source=CAMERA").code()).isEqualTo("NO_IMAGE");
        assertThat(photo(s, "GROUP", "SCREEN").code()).isEqualTo("SCREEN_ONLY_ONLINE");
        assertThat(photo(s, "NOPE", "CAMERA").code()).isEqualTo("VALIDATION_FAILED");
        assertThat(upload(url, tutor, "kind=GROUP", "source=CAMERA", new Part("image", "a.jpg", "image/jpeg", "<script>".getBytes())).code())
                .isEqualTo("VALIDATION_FAILED");
        patch(path(s, "/place"), tutor, "{\"mode\":\"ONLINE\"}");
        assertThat(photo(s, "GROUP", "SCREEN").status()).isEqualTo(201);
    }

    @Test
    void 같은_종류를_동시에_올려도_하나만_남는다() throws Exception {
        var s = start();
        var results = concurrently(4, () -> photo(s, "GROUP", "CAMERA").status());
        assertThat(results).containsOnly(201);
        assertThat(get(path(s, ""), tutor).body().get("evidences")).hasSize(1);
    }

    @Test
    void 장소_즐겨찾기는_본인_것만() {
        var url = "/api/places/favorites";
        var added = post(url, tutor, "{\"building\":\" 도서관 \",\"detail\":\"3층\"}");
        assertThat(added.status()).isEqualTo(201);
        assertThat(added.body().get("building").asString()).isEqualTo("도서관");
        assertThat(get(url, tutee).body()).isEmpty();
        assertThat(delete(url + "/" + added.body().get("id").asLong(), tutee).status()).isEqualTo(204);
        assertThat(get(url, tutor).body()).hasSize(1);
        assertThat(delete(url + "/" + added.body().get("id").asLong(), tutor).status()).isEqualTo(204);
        assertThat(get(url, tutor).body()).isEmpty();
        for (var bad : List.of("{\"building\":\"\"}", "{\"building\":\"\\u0000\"}", "{\"building\":\"%s\"}".formatted("가".repeat(101)),
                "{\"building\":\"a\",\"detail\":\"%s\"}".formatted("가".repeat(101)))) {
            assertThat(post(url, tutor, bad).code()).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(get(url, null).status()).isEqualTo(401);
    }

    /** 튜티는 보기와 출석만 할 수 있다. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "GET    | /api/teams/{t}/sessions          |            | 200",
        "GET    | /api/sessions/{s}                |            | 200",
        "POST   | /api/teams/{t}/sessions          | {\"mode\":\"OFFLINE\"} | 403",
        "POST   | /api/sessions/{s}/end            |            | 403",
        "DELETE | /api/sessions/{s}                |            | 403",
        "PATCH  | /api/sessions/{s}/place          | {\"mode\":\"OFFLINE\"} | 403",
        "PATCH  | /api/sessions/{s}/end-time       | {}         | 403",
        "PUT    | /api/sessions/{s}/attendances/1  |            | 403",
        "DELETE | /api/sessions/{s}/attendances/1  |            | 403",
        "DELETE | /api/sessions/{s}/evidences/1    |            | 403",
    })
    void 권한(String method, String path, String body, int tuteeStatus) {
        var url = path.replace("{t}", "" + teamId).replace("{s}", "" + start().get("id").asLong());
        assertThat(call(method, url, null, body).status()).isEqualTo(401);
        assertThat(call(method, url, userToken(9), body).status()).isEqualTo(403);
        assertThat(call(method, url, tutee, body).status()).isEqualTo(tuteeStatus);
        assertThat(call(method, path.replace("{t}", "" + teamId).replace("{s}", "999999"), tutor, body).status())
                .isEqualTo(path.contains("{s}") ? 404 : method.equals("GET") ? 200 : 409);
    }
}
