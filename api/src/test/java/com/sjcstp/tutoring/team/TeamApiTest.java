package com.sjcstp.tutoring.team;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;

class TeamApiTest extends IntegrationTest {
    private static final String CREATE = """
            {"name":" C언어 기초 ","subject":"C프로그래밍","program":"FRESHMAN_SW","track":"CORE"%s}""";

    @Autowired
    private TeamAccess access;

    private String tutor;
    private String tutee;
    private String stranger;

    @BeforeEach
    void setUp() {
        tutor = userToken(1);
        tutee = userToken(2);
        stranger = userToken(3);
    }

    private JsonNode createTeam() {
        return post("/api/teams", tutor, CREATE.formatted("")).body();
    }

    private Response join(JsonNode team, String token) {
        return post("/api/teams/join", token, "{\"inviteCode\":\"%s\"}".formatted(team.get("inviteCode").asString()));
    }

    private static String path(JsonNode team, String rest) {
        return "/api/teams/" + team.get("id").asLong() + rest;
    }

    /** 튜티를 참여시키고 멤버십 경로를 돌려준다. */
    private String requested(JsonNode team, String token) {
        assertThat(join(team, token).status()).isEqualTo(200);
        var members = get(path(team, ""), tutor).body().get("members");
        return path(team, "/members/" + members.get(members.size() - 1).get("membershipId").asLong());
    }

    @Test
    void 팀을_만들면_튜터가_된다() {
        clock.set(Instant.parse("2026-12-29T01:02:03.004Z"));
        var res = post("/api/teams", userToken(1), CREATE.formatted(",\"centerTeamNumber\":12"));
        assertThat(res.status()).isEqualTo(201);
        var team = res.body();
        assertThat(team.get("name").asString()).isEqualTo("C언어 기초");
        assertThat(team.get("inviteCode").asString()).matches("[A-HJ-NP-Z2-9]{6}");
        assertThat(team.get("centerTeamNumber").asInt()).isEqualTo(12);
        assertThat(team.get("myRole").asString()).isEqualTo("TUTOR");
        assertThat(team.get("myStatus").asString()).isEqualTo("APPROVED");
        assertThat(team.get("createdAt").asString()).isEqualTo("2026-12-29T01:02:03.004Z");
        assertThat(team.get("trackHistory")).isEqualTo(mapper.readTree(
                "[{\"from\":null,\"to\":\"CORE\",\"changedAt\":\"2026-12-29T01:02:03.004Z\"}]"));
        assertThat(team.get("members")).hasSize(1);
        assertThat(jdbc.queryForObject("select s.code from teams t join semesters s on s.id = t.semester_id", String.class)).isEqualTo("2027-1");
        clock.reset();
        assertThat(createTeam().get("centerTeamNumber").isNull()).isTrue();
    }

    /** 앞뒤 공백과 제어 문자를 떼고 남는 것이 없으면 받지 않는다. */
    @ParameterizedTest
    @ValueSource(strings = {"\\u0000", " \\u0001 ", "\\u3000", "\\u200b"})
    void 보이는_글자가_없는_팀명과_과목은_400(String blank) {
        var body = "{\"name\":\"%s\",\"subject\":\"%s\",\"program\":\"FRESHMAN_SW\",\"track\":\"CORE\"}";
        assertThat(post("/api/teams", userToken(1), body.formatted(blank, "C")).code()).isEqualTo("VALIDATION_FAILED");
        assertThat(post("/api/teams", userToken(1), body.formatted("팀", blank)).code()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void 멤버의_승인_시각을_보낸다() {
        var team = createTeam();
        assertThat(team.get("members").get(0).get("approvedAt")).isEqualTo(team.get("createdAt"));
        post("/api/teams/join", userToken(2), "{\"inviteCode\":\"%s\"}".formatted(team.get("inviteCode").asString()));
        var waiting = get("/api/teams/" + team.get("id").asLong(), userToken(1)).body().get("members").get(1);
        assertThat(waiting.has("approvedAt")).isTrue();
        assertThat(waiting.get("approvedAt").isNull()).isTrue();
    }

    @Test
    void 참여_요청과_승인() {
        var team = createTeam();
        var lower = post("/api/teams/join", tutee, "{\"inviteCode\":\" %s \"}".formatted(team.get("inviteCode").asString().toLowerCase()));
        assertThat(lower.status()).isEqualTo(200);
        assertThat(lower.body().get("myRole").asString()).isEqualTo("TUTEE");
        assertThat(lower.body().get("myStatus").asString()).isEqualTo("PENDING");
        // 대기 중인 멤버와 초대코드는 튜터에게만 보인다
        assertThat(lower.body().get("members")).hasSize(1);
        assertThat(lower.body().has("inviteCode")).isFalse();
        assertThat(get("/api/teams", tutee).body()).hasSize(1);
        assertThat(get(path(team, ""), tutee).status()).isEqualTo(200);

        var members = get(path(team, ""), tutor).body().get("members");
        assertThat(members).hasSize(2);
        var member = path(team, "/members/" + members.get(1).get("membershipId").asLong());
        var approvedAt = clock.instant();
        clock.set(approvedAt);
        var approved = post(member + "/approve", tutor, null);
        assertThat(approved.status()).isEqualTo(200);
        assertThat(approved.body().get("members").get(1).get("status").asString()).isEqualTo("APPROVED");

        // 다시 눌러도 처음 승인 시각을 지킨다
        clock.advance(Duration.ofMinutes(5));
        assertThat(post(member + "/approve", tutor, null).status()).isEqualTo(200);
        assertThat(dbInstant("select approved_at from memberships where role = 'TUTEE'")).isEqualTo(approvedAt);

        assertThat(get(path(team, ""), tutee).body().get("members")).hasSize(2);
        assertThat(get(path(team, ""), tutee).body().has("inviteCode")).isFalse();
    }

    @Test
    void 거절되면_목록과_상세에서_빠지고_다시_요청할_수_있다() {
        var team = createTeam();
        var member = requested(team, tutee);
        assertThat(post(member + "/reject", tutor, null).status()).isEqualTo(200);
        assertThat(get("/api/teams", tutee).body()).isEmpty();
        assertThat(get(path(team, ""), tutee).status()).isEqualTo(403);
        assertThat(join(team, tutee).body().get("myStatus").asString()).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select count(*) from memberships", Integer.class)).isEqualTo(2);
    }

    @Test
    void 승인_거절은_튜티의_대기_요청에만_한다() {
        var team = createTeam();
        var self = path(team, "/members/" + team.get("members").get(0).get("membershipId").asLong());
        assertThat(post(self + "/reject", tutor, null).status()).isEqualTo(404);
        assertThat(post(path(team, "/members/999999/approve"), tutor, null).code()).isEqualTo("NOT_FOUND");

        var member = requested(team, tutee);
        assertThat(post(member + "/ban", tutor, null).code()).isEqualTo("BAD_REQUEST");
        post(member + "/approve", tutor, null);
        assertThat(post(member + "/reject", tutor, null).code()).isEqualTo("ALREADY_APPROVED");

        // 다른 팀의 멤버십은 내 팀 주소로 바꿀 수 없다
        var other = post("/api/teams", stranger, CREATE.formatted("")).body();
        var membershipId = member.substring(member.lastIndexOf('/') + 1);
        assertThat(post(path(other, "/members/" + membershipId + "/reject"), stranger, null).status()).isEqualTo(404);
    }

    @Test
    void 잘못된_초대코드와_중복_요청() throws Exception {
        var team = createTeam();
        var wrong = post("/api/teams/join", tutee, "{\"inviteCode\":\"가나다\"}");
        assertThat(wrong.status()).isEqualTo(404);
        assertThat(wrong.code()).isEqualTo("INVALID_INVITE_CODE");
        assertThat(join(team, tutor).code()).isEqualTo("ALREADY_JOINED");

        var results = concurrently(5, () -> join(team, tutee).status());
        assertThat(results).containsOnlyOnce(200);
        assertThat(results.stream().filter(s -> s == 409)).hasSize(4);
        assertThat(jdbc.queryForObject("select count(*) from memberships", Integer.class)).isEqualTo(2);
    }

    @Test
    void 초대코드를_새로_만들면_옛_코드는_못_쓴다() {
        var team = createTeam();
        var renewed = post(path(team, "/invite-code"), tutor, null).body();
        assertThat(renewed.get("inviteCode")).isNotEqualTo(team.get("inviteCode"));
        assertThat(join(team, tutee).code()).isEqualTo("INVALID_INVITE_CODE");
        assertThat(join(renewed, tutee).status()).isEqualTo(200);
    }

    @Test
    void 목표_구간을_바꾸면_이력이_남는다() {
        var team = createTeam();
        assertThat(patch(path(team, "/track"), tutor, "{\"track\":\"CORE\"}").body().get("trackHistory")).hasSize(1);
        var history = patch(path(team, "/track"), tutor, "{\"track\":\"PLUS\"}").body().get("trackHistory");
        assertThat(history).hasSize(2);
        assertThat(history.get(1).get("from").asString()).isEqualTo("CORE");
        assertThat(history.get(1).get("to").asString()).isEqualTo("PLUS");
    }

    @ParameterizedTest
    @CsvSource({"0", "-1", "1.5", "99999999999"})
    void 팀_번호는_1_이상의_정수다(String number) {
        var team = createTeam();
        assertThat(patch(path(team, "/center-number"), tutor, "{\"centerTeamNumber\":" + number + "}").code()).isEqualTo("INVALID_TEAM_NUMBER");
        assertThat(post("/api/teams", tutor, CREATE.formatted(",\"centerTeamNumber\":" + number)).code()).isEqualTo("INVALID_TEAM_NUMBER");
    }

    @Test
    void 팀_번호를_저장하고_지운다() {
        var team = createTeam();
        assertThat(patch(path(team, "/center-number"), tutor, "{\"centerTeamNumber\":7}").body().get("centerTeamNumber").asInt()).isEqualTo(7);
        assertThat(patch(path(team, "/center-number"), tutor, "{\"centerTeamNumber\":null}").body().get("centerTeamNumber").isNull()).isTrue();
    }

    /** 튜터, 튜티, 다른 팀, 비로그인 */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "GET   |                 |                       | 200 | 200",
        "PATCH | /track          | {\"track\":\"CORE\"}  | 200 | 403",
        "PATCH | /center-number  | {}                    | 200 | 403",
        "POST  | /invite-code    |                       | 200 | 403",
        "POST  | /members/{m}/approve |                  | 200 | 403",
        "POST  | /members/{m}/reject  |                  | 200 | 403",
    })
    void 권한(String method, String rest, String body, int tutorStatus, int tuteeStatus) {
        var team = createTeam();
        post(requested(team, tutee) + "/approve", tutor, null);
        var pending = requested(team, userToken(4));
        var path = path(team, rest == null ? "" : rest.replace("{m}", pending.substring(pending.lastIndexOf('/') + 1)));

        assertThat(call(method, path, null, body).status()).isEqualTo(401);
        assertThat(call(method, path, stranger, body).code()).isEqualTo("FORBIDDEN");
        assertThat(call(method, path, tutee, body).status()).isEqualTo(tuteeStatus);
        assertThat(call(method, path, tutor, body).status()).isEqualTo(tutorStatus);
        assertThat(call(method, path.replaceFirst("teams/\\d+", "teams/999999"), tutor, body).status()).isEqualTo(404);
    }

    @Test
    void TeamAccess_는_승인된_멤버와_튜터만_통과시킨다() {
        var team = createTeam();
        var teamId = team.get("id").asLong();
        var member = requested(team, tutee);
        assertThatThrownBy(() -> access.requireMember(teamId, user(2).getId())).isInstanceOf(ApiException.class);
        post(member + "/approve", tutor, null);
        assertThat(access.requireMember(teamId, user(2).getId()).getRole()).isEqualTo(TeamRole.TUTEE);
        assertThatThrownBy(() -> access.requireTutor(teamId, user(2).getId())).isInstanceOf(ApiException.class);
        assertThat(access.requireTutor(teamId, user(1).getId()).isTutor()).isTrue();
        assertThatThrownBy(() -> access.requireMember(999999, user(1).getId())).isInstanceOf(ApiException.class);
    }

    @Test
    void 진행_중_회차는_DB_에서도_팀당_하나다() {
        var team = createTeam();
        var insert = "insert into sessions (team_id, number, status, mode, started_at, attendance_code) values (?, ?, ?, 'OFFLINE', now(6), '1234')";
        jdbc.update(insert, team.get("id").asLong(), 1, "ENDED");
        jdbc.update(insert, team.get("id").asLong(), 2, "ENDED");
        jdbc.update(insert, team.get("id").asLong(), 3, "IN_PROGRESS");
        assertThatThrownBy(() -> jdbc.update(insert, team.get("id").asLong(), 4, "IN_PROGRESS")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(insert, team.get("id").asLong(), 3, "ENDED")).isInstanceOf(DataIntegrityViolationException.class);
    }
}
