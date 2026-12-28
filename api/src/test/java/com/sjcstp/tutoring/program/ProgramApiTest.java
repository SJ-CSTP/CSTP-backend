package com.sjcstp.tutoring.program;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.support.IntegrationTest;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

class ProgramApiTest extends IntegrationTest {
    @Autowired
    private ProgramService programs;

    @Test
    void 이수_기준은_화면의_기본값과_같다() {
        var tracks = """
                [{"track":"CORE","minSessions":7,"minMinutesPerSession":90,"minTotalMinutes":630,"minOfflineSessions":6},
                 {"track":"PLUS","minSessions":10,"minMinutesPerSession":90,"minTotalMinutes":900,"minOfflineSessions":8}]""";
        var checklist = """
                [{"key":"OT","label":"OT 참석"},{"key":"MID_SURVEY","label":"중간 설문 응답"},
                 {"key":"SHOWCASE","label":"성과공유회 참석"},{"key":"RESULT_REPORT","label":"결과보고서 제출"}]""";
        var program = "{\"program\":\"%s\",\"label\":\"%s\",\"tracks\":%s,\"checklist\":%s,\"requiresTuteeEvaluation\":%s}";
        var expected = "[" + program.formatted("STUDENT_LEARNING", "재학생학습역량", tracks, checklist, false)
                + "," + program.formatted("FRESHMAN_SW", "신입생SW역량", tracks, checklist, true) + "]";
        var res = get("/api/programs", null);
        assertThat(res.status()).isEqualTo(200);
        assertThat(res.body()).isEqualTo(mapper.readTree(expected));
    }

    /** 학기 경계는 Asia/Seoul 날짜로 본다. */
    @ParameterizedTest
    @CsvSource({
        "2026-07-01T00:00:00Z, 2026-2",
        "2026-12-21T14:59:59Z, 2026-2",
        "2026-12-21T15:00:00Z, 2027-1",
        "2027-03-10T00:00:00Z, 2027-1",
        "2027-08-01T00:00:00Z, 2027-1",
    })
    void 학기를_고른다(Instant now, String code) {
        clock.set(now);
        assertThat(programs.currentSemester().getCode()).isEqualTo(code);
    }
}
