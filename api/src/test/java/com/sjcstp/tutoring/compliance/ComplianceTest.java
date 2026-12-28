package com.sjcstp.tutoring.compliance;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.compliance.Compliance.EndedSession;
import com.sjcstp.tutoring.compliance.Compliance.Shortfall;
import com.sjcstp.tutoring.program.ProgramResponse.Track;
import com.sjcstp.tutoring.program.TrackType;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ComplianceTest {
    /** compliance/cases.json 의 expected 는 CSTP-frontend 의 lib/compliance.ts 를 실제로 돌려 얻은 값이다. */
    static Stream<Arguments> cases() {
        var cases = new JsonMapper().readTree(ComplianceTest.class.getResourceAsStream("/compliance/cases.json"));
        return StreamSupport.stream(cases.spliterator(), false).map(c -> Arguments.of(c.get("name").asString(), c));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void 화면의_계산과_같다(String name, JsonNode c) {
        var t = c.get("criteria");
        var criteria = new Track(TrackType.valueOf(t.get("track").asString()), t.get("minSessions").asInt(), t.get("minMinutesPerSession").asInt(),
                t.get("minTotalMinutes").asInt(), t.get("minOfflineSessions").asInt());
        var sessions = StreamSupport.stream(c.get("sessions").spliterator(), false).map(s -> new EndedSession(
                s.get("durationMinutes").asInt(), s.get("mode").asString().equals("OFFLINE"),
                s.get("tuteeCount").asInt(), s.get("attendedTuteeCount").asInt())).toList();
        var expected = c.get("expected");

        var summary = Compliance.summarize(sessions, criteria);

        assertThat(List.of(summary.sessions(), summary.minutes(), summary.offline(), summary.shortSessions(), summary.lowAttendanceSessions()))
                .isEqualTo(Stream.of("sessions", "minutes", "offline", "shortSessions", "lowAttendanceSessions").map(k -> expected.get(k).asInt()).toList());
        assertThat(Compliance.predictShortfall(summary, c.get("remainingWeeks").asInt()).stream().map(Shortfall::message))
                .isEqualTo(StreamSupport.stream(expected.get("shortfall").spliterator(), false).map(JsonNode::asString).toList());
    }

    @Test
    void 튜티_수별_최소_참여_인원() {
        assertThat(IntStream.rangeClosed(0, 7).map(Compliance::minTuteeAttendance)).containsExactly(0, 1, 1, 2, 3, 3, 4, 4);
    }
}
