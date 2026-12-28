package com.sjcstp.tutoring.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.support.IntegrationTest;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 어떤 오류든 {status, code, message} 로 온다. */
class ErrorResponseTest extends IntegrationTest {
    private void assertError(Response res, int status, String code) {
        assertThat(res.status()).isEqualTo(status);
        assertThat(res.body().propertyNames()).containsExactlyInAnyOrder("status", "code", "message");
        assertThat(res.body().get("status").asInt()).isEqualTo(status);
        assertThat(res.code()).isEqualTo(code);
    }

    @Test
    void 인증과_주소_오류() {
        assertError(get("/api/teams", null), 401, "UNAUTHORIZED");
        assertError(get("/api/teams", "broken"), 401, "UNAUTHORIZED");
        assertError(get("/api/none", null), 401, "UNAUTHORIZED");
        assertError(get("/api/none", userToken(1)), 404, "NOT_FOUND");
        assertError(call("DELETE", "/api/teams", userToken(1), null), 405, "METHOD_NOT_ALLOWED");
    }

    @Test
    void 입력_형식_오류() {
        var token = userToken(1);
        assertError(post("/api/teams", token, "{"), 400, "VALIDATION_FAILED");
        assertError(post("/api/teams", token, "{\"program\":\"NOPE\"}"), 400, "VALIDATION_FAILED");
        assertError(post("/api/teams", token, "{}"), 400, "VALIDATION_FAILED");
        assertError(get("/api/teams/abc", token), 400, "VALIDATION_FAILED");
        assertError(call("POST", "/api/teams", token, null, "Content-Type", "text/plain"), 415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void 컨트롤러에_닿기_전의_오류() {
        assertError(get("/api//teams", userToken(1)), 400, "VALIDATION_FAILED");
    }

    @Test
    void 업로드_크기_초과는_연결을_끊지_않고_413_으로_답한다() {
        var file = new byte[21 * 1024 * 1024];
        var head = "--b\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n";
        var body = List.of(head.getBytes(StandardCharsets.UTF_8), file, "\r\n--b--\r\n".getBytes(StandardCharsets.UTF_8));
        // multipart 는 주소와 상관없이 먼저 읽으므로 아무 POST 주소로나 확인할 수 있다
        var res = send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/teams"))
                .header("Authorization", "Bearer " + userToken(1))
                .header("Content-Type", "multipart/form-data; boundary=b")
                .POST(HttpRequest.BodyPublishers.ofByteArrays(body)).build());
        assertError(res, 413, "FILE_TOO_LARGE");
    }
}
