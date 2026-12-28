package com.sjcstp.tutoring.auth.portal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.config.AppProperties.Portal;
import com.sjcstp.tutoring.config.AppProperties.PortalType;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 공개 라이브러리에서 읽은 흐름을 흉내 낸 가짜 서버로만 확인한다. 실제 포털에는 요청하지 않는다. */
class SejongPortalClientTest {
    private static final String ID = "26111111";
    private static final String PASSWORD = "p&ss=워드";

    private HttpServer server;
    private String grade = "2";
    private String status = "재학";
    private int loginStatus = 200;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/login", e -> {
            var form = URLDecoder.decode(new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), StandardCharsets.UTF_8);
            var ok = form.contains("id=" + ID) && form.contains("password=" + PASSWORD) && form.contains("mainLogin=N")
                    && cookie(e).contains("chknos=false");
            if (ok) e.getResponseHeaders().add("Set-Cookie", "SSO=ok; Path=/");
            respond(e, loginStatus, "<html>결과</html>");
        });
        server.createContext("/sso", e -> {
            if (cookie(e).contains("SSO=ok")) e.getResponseHeaders().add("Set-Cookie", "CLASSIC=ok; Path=/");
            e.getResponseHeaders().add("Location", "/home");
            respond(e, 302, "");
        });
        server.createContext("/home", e -> respond(e, 200, "<html>첫 화면</html>"));
        server.createContext("/status", e -> respond(e, 200, cookie(e).contains("CLASSIC=ok") ? infoPage() : "<html>로그인</html>"));
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void 로그인하고_학생_정보를_읽는다() {
        assertThat(client().verify(ID, PASSWORD)).isEqualTo(new PortalStudent("홍길동", ID, "컴퓨터공학과", 2));
    }

    @Test
    void 학년을_읽을_수_없으면_비운다() {
        grade = "-";
        assertThat(client().verify(ID, PASSWORD).grade()).isNull();
    }

    @Test
    void 비밀번호가_틀리면_인증_실패다() {
        assertCode("wrong", "PORTAL_AUTH_FAILED");
    }

    @Test
    void 재학생이_아니면_거절한다() {
        status = "졸업";
        assertCode(PASSWORD, "NOT_ENROLLED");
    }

    @Test
    void 포털이_응답하지_않으면_인증_실패와_구분한다() {
        loginStatus = 500;
        assertCode(PASSWORD, "PORTAL_UNAVAILABLE");
        var client = client();
        server.stop(0);
        assertThatThrownBy(() -> client.verify(ID, PASSWORD))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(502));
    }

    private void assertCode(String password, String code) {
        assertThatThrownBy(() -> client().verify(ID, password))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo(code));
    }

    private SejongPortalClient client() {
        var base = "http://127.0.0.1:" + server.getAddress().getPort();
        return new SejongPortalClient(new Portal(PortalType.SEJONG,
                URI.create(base + "/login"), URI.create(base + "/sso"), URI.create(base + "/status"), Duration.ofSeconds(2)));
    }

    private String infoPage() {
        return """
                <html><head><meta charset="utf-8"></head><body>
                <div class="b-con-box"><h4 class="b-h4-tit01">사용자 정보</h4>
                <table class="b-board-table"><tbody>
                <tr><th>학과명</th><td>컴퓨터공학과</td></tr><tr><th>학번</th><td>%s</td></tr><tr><th>이름</th><td>홍길동</td></tr>
                <tr><th>학년</th><td>%s</td></tr><tr><th>사용자 상태</th><td>%s</td></tr><tr><th>이수 학기</th><td>4 학기</td></tr>
                </tbody></table></div>
                <div class="b-con-box"><h4 class="b-h4-tit01">인증 현황</h4>
                <table class="b-board-table"><tbody><tr><td>0 권</td></tr></tbody></table></div>
                </body></html>""".formatted(ID, grade, status);
    }

    private static String cookie(HttpExchange e) {
        return String.join("; ", e.getRequestHeaders().getOrDefault("Cookie", java.util.List.of()));
    }

    private static void respond(HttpExchange e, int status, String body) throws IOException {
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        e.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        e.getResponseBody().write(bytes);
        e.close();
    }
}
