package com.sjcstp.tutoring.auth.portal;

import com.sjcstp.tutoring.config.AppProperties;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/**
 * 포털 로그인 → SSO → 고전독서 인증현황의 "사용자 정보" 표를 읽는다.
 * 순서와 화면 구조는 공개 라이브러리 github.com/Chuseok22/sejong-portal-login 을 참고했다.
 * 가짜 서버로만 시험했고 실제 포털에서는 확인하지 않았다.
 */
@Slf4j
@RequiredArgsConstructor
class SejongPortalClient implements PortalClient {
    private static final String INFO_ROWS =
            ".b-con-box:has(h4.b-h4-tit01:contains(사용자 정보)) table.b-board-table tbody tr";

    private final AppProperties.Portal portal;

    @Override
    public PortalStudent verify(String studentId, String password) {
        // 로그인 상태가 섞이지 않게 요청마다 쿠키 저장소를 새로 만든다
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        var noSecurityProgram = new HttpCookie("chknos", "false");
        noSecurityProgram.setVersion(0);
        noSecurityProgram.setPath("/");
        cookies.getCookieStore().add(portal.loginUrl(), noSecurityProgram);
        try (var client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .cookieHandler(cookies)
                .connectTimeout(portal.timeout())
                // https 에서 http 로 내려가는 이동은 따라가지 않는다
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build()) {
            send(client, HttpRequest.newBuilder(portal.loginUrl())
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Referer", portal.loginUrl().resolve("/").toString())
                    .POST(HttpRequest.BodyPublishers.ofString(form(Map.of(
                            "mainLogin", "N", "rtUrl", "library.sejong.ac.kr", "id", studentId, "password", password)))));
            send(client, get(portal.ssoUrl()));
            return parse(Jsoup.parse(new ByteArrayInputStream(send(client, get(portal.statusUrl()))), null, ""), studentId);
        } catch (IOException e) {
            log.warn("포털 연결 실패: {}", e.getClass().getSimpleName());
            throw PortalErrors.unavailable();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw PortalErrors.unavailable();
        }
    }

    private static PortalStudent parse(Document page, String studentId) {
        var rows = page.select(INFO_ROWS).stream().map(tr -> tr.select("td").text().trim()).toList();
        // 로그인하지 못하면 표가 없다. 화면이 바뀐 경우와 구분할 수 없어 로그를 남긴다
        if (rows.isEmpty()) {
            log.info("포털 응답에 사용자 정보 표가 없음(비밀번호 오류 또는 화면 변경)");
            throw PortalErrors.authFailed();
        }
        // 학과, 학번, 이름, 학년, 상태, 이수 학기 순서
        if (rows.size() < 5 || rows.get(0).isBlank() || rows.get(2).isBlank() || !rows.get(1).equals(studentId)) {
            log.warn("포털 사용자 정보 표의 형식이 예상과 다름(행 {}개)", rows.size());
            throw PortalErrors.unavailable();
        }
        if (!rows.get(4).equals("재학")) throw PortalErrors.notEnrolled();
        var grade = rows.get(3).matches("[1-6]") ? Integer.valueOf(rows.get(3)) : null;
        return new PortalStudent(rows.get(2), studentId, rows.get(0), grade);
    }

    private HttpRequest.Builder get(URI uri) {
        return HttpRequest.newBuilder(uri).GET();
    }

    private byte[] send(HttpClient client, HttpRequest.Builder request) throws IOException, InterruptedException {
        var response = client.send(request.timeout(portal.timeout()).build(), HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IOException("status " + response.statusCode());
        return response.body();
    }

    private static String form(Map<String, String> values) {
        return values.entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
