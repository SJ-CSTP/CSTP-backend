package com.sjcstp.tutoring.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

class AuthApiTest extends IntegrationTest {
    private static final String STUDENT = "26111111";

    private Response verify(String portalId, String password) {
        return post("/api/auth/portal-verify", null, "{\"portalId\":\"%s\",\"portalPassword\":\"%s\"}".formatted(portalId, password));
    }

    private String verificationToken(String studentId) {
        return verify(studentId, "pass").body().get("verificationToken").asString();
    }

    private Response signup(String verificationToken, String loginId, String extra) {
        return post("/api/auth/signup", null, "{\"verificationToken\":\"%s\",\"loginId\":\"%s\",\"password\":\"password\"%s}"
                .formatted(verificationToken, loginId, extra));
    }

    private Response login(String loginId, String password, String... headers) {
        return call("POST", "/api/auth/login", null, "{\"loginId\":\"%s\",\"password\":\"%s\"}".formatted(loginId, password), headers);
    }

    private Response refresh(String token) {
        return post("/api/auth/refresh", null, "{\"refreshToken\":\"%s\"}".formatted(token));
    }

    private JsonNode signedUp() {
        return signup(verificationToken(STUDENT), "newbie", "").body();
    }

    @Test
    void 재학생_인증_가입_로그인_내_정보() {
        var verified = verify(STUDENT, "pass");
        assertThat(verified.status()).isEqualTo(200);
        assertThat(verified.body().get("studentId").asString()).isEqualTo(STUDENT);
        assertThat(verified.body().get("name").asString()).isEqualTo("신규학생");
        assertThat(verified.body().get("grade").isNull()).isTrue();

        var signup = signup(verified.body().get("verificationToken").asString(), "newbie", ",\"grade\":2");
        assertThat(signup.status()).isEqualTo(200);
        assertThat(signup.body().get("user").get("grade").asInt()).isEqualTo(2);

        var login = login("newbie", "password");
        assertThat(login.status()).isEqualTo(200);
        assertThat(login.body().propertyNames()).containsExactlyInAnyOrder("accessToken", "refreshToken", "user");
        var me = get("/api/users/me", login.body().get("accessToken").asString());
        assertThat(me.body()).isEqualTo(signup.body().get("user"));
        assertThat(me.body().propertyNames()).containsExactlyInAnyOrder("id", "loginId", "name", "studentId", "department", "grade");
        assertThat(jdbc.queryForObject("select password_hash from users", String.class)).startsWith("$2");
    }

    @Test
    void 포털_인증_실패와_이미_가입한_학번() {
        assertThat(verify("1234", "pass").code()).isEqualTo("PORTAL_AUTH_FAILED");
        assertThat(verify(STUDENT, "abc").code()).isEqualTo("PORTAL_AUTH_FAILED");
        signedUp();
        var again = verify(STUDENT, "pass");
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.code()).isEqualTo("ALREADY_REGISTERED");
    }

    @Test
    void 인증_토큰은_한_번만_10분_안에_쓴다() {
        var token = verificationToken(STUDENT);
        assertThat(signup(token, "newbie", "").status()).isEqualTo(200);
        assertThat(signup(token, "other", "").code()).isEqualTo("INVALID_VERIFICATION");
        assertThat(signup("made-up", "other", "").code()).isEqualTo("INVALID_VERIFICATION");

        var late = verificationToken("26222222");
        clock.advance(Duration.ofMinutes(10));
        assertThat(signup(late, "other", "").code()).isEqualTo("INVALID_VERIFICATION");
    }

    @Test
    void 아이디가_겹치면_같은_인증으로_다시_시도할_수_있다() {
        signedUp();
        var token = verificationToken("26222222");
        var duplicate = signup(token, "newbie", "");
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.code()).isEqualTo("DUPLICATE_LOGIN_ID");
        assertThat(signup(token, "newbie2", "").status()).isEqualTo(200);
    }

    @Test
    void 동시에_가입해도_한_명만_만들어진다() throws Exception {
        var token = verificationToken(STUDENT);
        var sameToken = concurrently(5, () -> signup(token, "newbie", "").status());
        assertThat(sameToken).containsOnlyOnce(200).doesNotContain(500);

        var tokens = List.of(verificationToken("26222222"), verificationToken("26333333"));
        var i = new AtomicInteger();
        var sameId = concurrently(2, () -> signup(tokens.get(i.getAndIncrement()), "racer", "").status());
        assertThat(sameId).containsExactlyInAnyOrder(200, 409);
        assertThat(users.count()).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"AB, password, 1", "Newbie, password, 1", "newbie, short, 1", "newbie, password, 7"})
    void 가입_입력을_확인한다(String loginId, String password, int grade) {
        var res = post("/api/auth/signup", null, "{\"verificationToken\":\"%s\",\"loginId\":\"%s\",\"password\":\"%s\",\"grade\":%d}"
                .formatted(verificationToken(STUDENT), loginId, password, grade));
        assertThat(res.status()).isEqualTo(400);
        assertThat(res.code()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void bcrypt_가_못_쓰는_긴_비밀번호는_거절한다() {
        var res = post("/api/auth/signup", null, "{\"verificationToken\":\"%s\",\"loginId\":\"newbie\",\"password\":\"%s\"}"
                .formatted(verificationToken(STUDENT), "가".repeat(25)));
        assertThat(res.code()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void 로그인_실패는_아이디가_있든_없든_같다() {
        signedUp();
        var wrong = login("newbie", "wrong-password");
        assertThat(wrong.status()).isEqualTo(401);
        assertThat(wrong.code()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(login("nobody", "password").body()).isEqualTo(wrong.body());
        assertThat(login("NEWBIE", "password").status()).isEqualTo(401);
        assertThat(login("한글😀", "password").status()).isEqualTo(401);
    }

    @Test
    void 만료된_토큰을_붙여도_로그인할_수_있다() {
        signedUp();
        assertThat(login("newbie", "password", "Authorization", "Bearer broken").status()).isEqualTo(200);
        assertThat(get("/api/programs", "broken").status()).isEqualTo(200);
    }

    @Test
    void 액세스_토큰은_30분_뒤_만료된다() {
        var token = signedUp().get("accessToken").asString();
        clock.advance(Duration.ofMinutes(29));
        assertThat(get("/api/users/me", token).status()).isEqualTo(200);
        clock.advance(Duration.ofMinutes(1));
        var expired = get("/api/users/me", token);
        assertThat(expired.status()).isEqualTo(401);
        assertThat(expired.code()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void 재발급하면_토큰이_바뀌고_해시만_저장된다() {
        var first = signedUp().get("refreshToken").asString();
        var res = refresh(first);
        assertThat(res.status()).isEqualTo(200);
        var second = res.body().get("refreshToken").asString();
        assertThat(second).isNotEqualTo(first);
        assertThat(get("/api/users/me", res.body().get("accessToken").asString()).status()).isEqualTo(200);
        assertThat(jdbc.queryForList("select token_hash from refresh_tokens", String.class)).hasSize(2).doesNotContain(first, second);
    }

    @Test
    void 여러_탭이_동시에_재발급해도_모두_이어서_쓸_수_있다() throws Exception {
        var first = signedUp().get("refreshToken").asString();
        var results = concurrently(5, () -> refresh(first));
        assertThat(results).allMatch(r -> r.status() == 200);
        clock.advance(Duration.ofMinutes(5));
        assertThat(results).allMatch(r -> refresh(r.body().get("refreshToken").asString()).status() == 200);
    }

    @Test
    void 쓴_토큰이_유예_뒤에_다시_오면_그_사용자_토큰을_모두_폐기한다() {
        var first = signedUp().get("refreshToken").asString();
        var otherDevice = login("newbie", "password").body().get("refreshToken").asString();
        var second = refresh(first).body().get("refreshToken").asString();
        clock.advance(Duration.ofSeconds(31));

        var reused = refresh(first);
        assertThat(reused.status()).isEqualTo(401);
        assertThat(reused.code()).isEqualTo("INVALID_REFRESH_TOKEN");
        assertThat(refresh(second).status()).isEqualTo(401);
        assertThat(refresh(otherDevice).status()).isEqualTo(401);

        // 다시 로그인한 뒤에는 옛 토큰이 또 와도 새 로그인을 끊지 못한다
        var fresh = login("newbie", "password").body().get("refreshToken").asString();
        refresh(first);
        assertThat(refresh(fresh).status()).isEqualTo(200);
    }

    @Test
    void 재발급_토큰은_14일_뒤_만료된다() {
        var token = signedUp().get("refreshToken").asString();
        clock.advance(Duration.ofDays(14));
        assertThat(refresh(token).status()).isEqualTo(401);
        assertThat(refresh("made-up").code()).isEqualTo("INVALID_REFRESH_TOKEN");
        assertThat(post("/api/auth/refresh", null, "{}").code()).isEqualTo("INVALID_REFRESH_TOKEN");
    }

    @Test
    void 로그인과_포털_인증은_아이디별로_횟수를_제한한다() {
        for (var i = 0; i < 10; i++) assertThat(login("nobody", "password").status()).isEqualTo(401);
        var blocked = login("nobody", "password");
        assertThat(blocked.status()).isEqualTo(429);
        assertThat(blocked.code()).isEqualTo("TOO_MANY_ATTEMPTS");
        assertThat(login("someone", "password").status()).isEqualTo(401);

        for (var i = 0; i < 5; i++) assertThat(verify(STUDENT, "x").status()).isEqualTo(400);
        assertThat(verify(STUDENT, "pass").status()).isEqualTo(429);
    }

    @Test
    void 아이디를_바꿔도_IP_별로_막는다() {
        for (var i = 0; i < 30; i++) assertThat(verify("bad" + i, "pass").status()).isEqualTo(400);
        assertThat(verify("26999999", "pass").status()).isEqualTo(429);
    }

    @Test
    void 학년을_고친다() {
        var token = signedUp().get("accessToken").asString();
        assertThat(patch("/api/users/me", token, "{\"grade\":3}").body().get("grade").asInt()).isEqualTo(3);
        assertThat(patch("/api/users/me", token, "{}").body().get("grade").asInt()).as("안 보낸 칸은 그대로").isEqualTo(3);
        assertThat(patch("/api/users/me", token, "{\"grade\":2.7}").code()).isEqualTo("VALIDATION_FAILED");
        assertThat(get("/api/users/me", token).body().get("grade").asInt()).isEqualTo(3);
        assertThat(patch("/api/users/me", token, "{\"grade\":0}").code()).isEqualTo("VALIDATION_FAILED");
        assertThat(patch("/api/users/me", token, "{\"grade\":null}").body().get("grade").isNull()).isTrue();
        assertThat(get("/api/users/me", token).body().get("grade").isNull()).isTrue();
        assertThat(patch("/api/users/me", null, "{\"grade\":3}").status()).isEqualTo(401);
    }

    @Test
    void 시각은_UTC_로_저장된다() {
        clock.set(Instant.parse("2027-03-10T15:30:00.123Z"));
        user(1);
        assertThat(dbInstant("select created_at from users")).isEqualTo("2027-03-10T15:30:00.123Z");
    }
}
