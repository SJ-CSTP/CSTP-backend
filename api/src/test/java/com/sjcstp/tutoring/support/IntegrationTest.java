package com.sjcstp.tutoring.support;

import com.sjcstp.tutoring.auth.AccessTokens;
import com.sjcstp.tutoring.user.User;
import com.sjcstp.tutoring.user.UserRepository;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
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
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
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

        private static final GenericContainer<?> STORAGE = new GenericContainer<>("chrislusf/seaweedfs:4.59")
                .withCommand("mini", "-dir=/data", "-bucket=test", "-webdav=false")
                .withEnv("AWS_ACCESS_KEY_ID", "test").withEnv("AWS_SECRET_ACCESS_KEY", "test-secret")
                .withExposedPorts(8333)
                .waitingFor(Wait.forLogMessage(".*Press Ctrl\\+C to stop.*", 1));

        @Bean
        DynamicPropertyRegistrar storageProperties() {
            STORAGE.start();
            return r -> r.add("STORAGE_ENDPOINT", () -> "http://%s:%d".formatted(STORAGE.getHost(), STORAGE.getMappedPort(8333)));
        }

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

    /** 1번 사용자가 튜터이고 나머지가 승인된 튜티인 팀 */
    protected long team(String program, int... tutees) {
        var team = post("/api/teams", userToken(1), "{\"name\":\"고양이\",\"subject\":\"C\",\"program\":\"%s\",\"track\":\"CORE\"}".formatted(program)).body();
        for (var n : tutees) join(team.get("id").asLong(), n);
        return team.get("id").asLong();
    }

    protected void join(long teamId, int n) {
        jdbc.update("insert into memberships (team_id, user_id, role, status, created_at, approved_at) values (?, ?, 'TUTEE', 'APPROVED', ?, ?)",
                teamId, user(n).getId(), utc(clock.instant()), utc(clock.instant()));
    }

    /** DATETIME 컬럼에 직접 넣을 UTC 시각 */
    protected static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** Redis 가 응답하지 않는 동안 할 일 */
    protected static void withRedisDown(Runnable task) {
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(Config.REDIS.getContainerId()).exec();
        try {
            task.run();
        } finally {
            docker.unpauseContainerCmd(Config.REDIS.getContainerId()).exec();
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

    protected Response delete(String path, String token) {
        return call("DELETE", path, token, null);
    }

    protected Response put(String path, String token, String json) {
        return call("PUT", path, token, json);
    }

    /** name=value 이거나 Part 인 multipart 요청 */
    protected Response upload(String path, String token, Object... parts) {
        var body = new ArrayList<byte[]>();
        for (var part : parts) {
            var head = switch (part) {
                case Part p -> "name=\"%s\"; filename=\"%s\"\r\nContent-Type: %s".formatted(p.name(), p.fileName(), p.contentType());
                default -> "name=\"%s\"".formatted(part.toString().split("=", 2)[0]);
            };
            body.add(("--b\r\nContent-Disposition: form-data; " + head + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.add(part instanceof Part p ? p.body() : part.toString().split("=", 2)[1].getBytes(StandardCharsets.UTF_8));
            body.add("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        body.add("--b--\r\n".getBytes(StandardCharsets.UTF_8));
        return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=b")
                .POST(HttpRequest.BodyPublishers.ofByteArrays(body)).build());
    }

    public record Part(String name, String fileName, String contentType, byte[] body) {}

    protected static HttpResponse<byte[]> download(String url) {
        try {
            return HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiDocs apiDocs;

    private synchronized ApiDocs apiDocs() throws IOException, InterruptedException {
        if (apiDocs == null) {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs")).build();
            apiDocs = new ApiDocs(mapper.readTree(HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body()));
        }
        return apiDocs;
    }

    protected Response send(HttpRequest request) {
        try {
            var res = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            var json = res.headers().firstValue("Content-Type").orElse("").contains("json");
            var body = json ? mapper.readTree(res.body()) : mapper.createObjectNode();
            if (json) apiDocs().check(request.method(), request.uri().getPath(), res.statusCode(), body);
            return new Response(res.statusCode(), res.body(), body);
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
