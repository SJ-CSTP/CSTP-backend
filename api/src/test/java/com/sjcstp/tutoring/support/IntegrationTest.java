package com.sjcstp.tutoring.support;

import com.sjcstp.tutoring.auth.AccessTokens;
import com.sjcstp.tutoring.user.User;
import com.sjcstp.tutoring.user.UserRepository;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실제 서버를 띄우고 HTTP 로 부르는 테스트의 바탕. 컨테이너와 서버는 테스트 전체에서 한 번만 뜨고,
 * 테스트마다 DB(기준표 제외)와 Redis 를 비운다. 설정을 바꾸는 애너테이션을 더하면 서버가 하나 더 뜨니 피한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(IntegrationTest.Config.class)
public abstract class IntegrationTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class Config {
        // 배포 설정과 같은 시간대 옵션을 붙여, 그래도 UTC 로 저장되는지 확인한다
        private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
                .withUrlParam("serverTimezone", "Asia/Seoul")
                .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci")
                .withTmpFs(Map.of("/var/lib/mysql", "rw"));
        private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

        @Bean
        @ServiceConnection
        MySQLContainer mysql() {
            return MYSQL;
        }

        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> redisContainer() {
            return REDIS;
        }

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    public record Response(int status, String text, JsonNode body) {
        public String code() {
            return body.path("code").asString();
        }
    }

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final List<String> REFERENCE_TABLES = List.of(
            "semesters", "programs", "program_tracks", "program_checklist_items", "flyway_schema_history");

    @LocalServerPort
    protected int port;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected MutableClock clock;
    @Autowired
    protected JsonMapper mapper;
    @Autowired
    protected UserRepository users;
    @Autowired
    private AccessTokens accessTokens;
    @Autowired
    private RedisConnectionFactory redis;

    @BeforeEach
    void reset() {
        clock.reset();
        var tables = jdbc.queryForList("select table_name from information_schema.tables where table_schema = database()", String.class);
        tables.removeAll(REFERENCE_TABLES);
        jdbc.execute((ConnectionCallback<Void>) c -> {
            try (var s = c.createStatement()) {
                s.execute("set foreign_key_checks = 0");
                for (var t : tables) s.execute("delete from " + t);
                s.execute("set foreign_key_checks = 1");
            }
            return null;
        });
        try (var c = redis.getConnection()) {
            c.serverCommands().flushDb();
        }
    }

    /** 가입된 사용자를 만들고 액세스 토큰을 돌려준다. n 은 1~99 */
    protected String userToken(int n) {
        return tokenOf(user(n));
    }

    protected User user(int n) {
        return users.findByLoginId("user" + n).orElseGet(() -> users.save(new User(
                "user" + n, "x", "사용자" + n, String.valueOf(20000000 + n), "컴퓨터공학과", null, clock.instant())));
    }

    protected String tokenOf(User user) {
        return accessTokens.issue(user.getId());
    }

    protected Response get(String path, String token) {
        return call("GET", path, token, null);
    }

    protected Response post(String path, String token, String json) {
        return call("POST", path, token, json);
    }

    protected Response patch(String path, String token, String json) {
        return call("PATCH", path, token, json);
    }

    protected Response call(String method, String path, String token, String json, String... headers) {
        var body = json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json);
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).method(method, body);
        if (json != null) request.header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (headers.length > 0) request.headers(headers);
        return send(request.build());
    }

    protected Response send(HttpRequest request) {
        try {
            var res = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            var json = res.headers().firstValue("Content-Type").orElse("").contains("json");
            return new Response(res.statusCode(), res.body(), json ? mapper.readTree(res.body()) : mapper.createObjectNode());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** 같은 일을 동시에 n 번 한다. */
    protected static <T> List<T> concurrently(int n, Callable<T> task) throws Exception {
        try (var pool = Executors.newFixedThreadPool(n)) {
            var start = new CountDownLatch(1);
            var futures = IntStream.range(0, n).mapToObj(i -> pool.submit(() -> {
                start.await();
                return task.call();
            })).toList();
            start.countDown();
            var results = new ArrayList<T>();
            for (Future<T> f : futures) results.add(f.get());
            return results;
        }
    }

    protected Instant dbInstant(String sql, Object... args) {
        return jdbc.queryForObject(sql.replaceFirst("select (\\S+)", "select date_format($1, '%Y-%m-%dT%H:%i:%s.%fZ')"),
                (rs, i) -> Instant.parse(rs.getString(1)), args);
    }
}
