package com.sjcstp.tutoring.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.JsonNode;

class NotificationTest extends IntegrationTest {
    @Autowired DailyNotifier notifier;
    private long teamId;

    @BeforeEach
    void setUp() {
        clock.set(Instant.parse("2027-03-10T00:00:00Z"));
        teamId = team("STUDENT_LEARNING", 2);
    }

    private List<JsonNode> list(int n) {
        return StreamSupport.stream(get("/api/notifications", userToken(n)).body().spliterator(), false).toList();
    }

    private List<String> messages(int n) {
        return list(n).stream().map(m -> m.get("message").asString()).toList();
    }

    @Test
    void 매일_서울_아침_9시에_돈다() throws Exception {
        var scheduled = DailyNotifier.class.getDeclaredMethod("run").getAnnotation(Scheduled.class);
        assertThat(scheduled.cron()).isEqualTo("0 0 9 * * *");
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
    }

    @Test
    void 미제출_보고서를_하루에_한_번_튜터에게_알린다() {
        var s = post("/api/teams/" + teamId + "/sessions", userToken(1), "{\"mode\":\"OFFLINE\"}").body().get("id").asLong();
        clock.advance(Duration.ofMinutes(100));
        notifier.run();
        assertThat(messages(1)).isEmpty();
        post("/api/sessions/" + s + "/end", userToken(1), null);
        notifier.run();
        notifier.run();
        assertThat(messages(1)).containsExactly("[고양이] 1회차 주간보고서를 아직 제출하지 않았습니다.");
        assertThat(messages(2)).isEmpty();
        var first = list(1).getFirst();
        assertThat(first.propertyNames()).containsExactlyInAnyOrder("id", "message", "link", "read", "createdAt");
        assertThat(first.get("link").asString()).isEqualTo("/teams/%d/sessions/%d/report".formatted(teamId, s));
        assertThat(first.get("createdAt").asString()).isEqualTo("2027-03-10T01:40:00Z");

        // 남의 알림은 바뀌지 않는다
        var read = "/api/notifications/" + first.get("id").asLong() + "/read";
        assertThat(post(read, userToken(2), null).status()).isEqualTo(204);
        assertThat(list(1).getFirst().get("read").asBoolean()).isFalse();
        assertThat(post(read, userToken(1), null).status()).isEqualTo(204);
        assertThat(list(1).getFirst().get("read").asBoolean()).isTrue();

        clock.advance(Duration.ofDays(1));
        notifier.run();
        assertThat(messages(1)).hasSize(2);
    }

    @Test
    void 학기_말이면_미달을_알리고_학기_밖이면_알리지_않는다() {
        // 6월 21일까지 5주. 7회와 오프라인 6회가 모자란다
        clock.set(Instant.parse("2027-05-18T00:00:00Z"));
        notifier.run();
        assertThat(messages(1)).containsExactlyInAnyOrder(
                "[고양이] 남은 5주 동안 주 1회로는 활동 횟수 7회를 채우기 어렵습니다.", "[고양이] 남은 5주 동안 오프라인 6회를 채우기 어렵습니다.");
        jdbc.update("delete from notifications");
        clock.set(Instant.parse("2027-06-21T14:59:00Z"));
        notifier.run();
        assertThat(messages(1)).hasSize(2);
        jdbc.update("delete from notifications");
        clock.set(Instant.parse("2027-06-21T15:00:00Z"));
        notifier.run();
        assertThat(messages(1)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"2027-06-21, 1", "2027-06-15, 1", "2027-06-14, 2", "2027-03-02, 16"})
    void 남은_주(LocalDate today, int weeks) {
        assertThat(DailyNotifier.remainingWeeks(today, LocalDate.of(2027, 6, 21))).isEqualTo(weeks);
    }
}
