package com.sjcstp.tutoring.report;

import java.time.Instant;
import java.util.List;

/**
 * 결과보고서 양식에 채울 값. 성과, 소감, 참여도 점수, 추천, 날짜, 서명 칸은 비워 둔다.
 *
 * @param subject STUDENT_LEARNING 양식에만 쓴다
 * @param periodStart 종료된 회차가 없으면 null
 */
public record ResultReportData(
        ReportProgram program,
        String teamName,
        String subject,
        Person tutor,
        List<Tutee> tutees,
        Instant periodStart,
        Instant periodEnd,
        int totalSessions,
        int totalMinutes,
        List<Row> rows) {

    public record Tutee(Person person, int absences) {}

    /** place 는 오프라인 장소, 온라인이면 "온라인" 과 도구 이름을 쓴다. */
    public record Row(
            int sessionNumber, Instant startedAt, Instant endedAt, boolean online, String place,
            String onlineTool, String learningMethod, String topic) {}
}
