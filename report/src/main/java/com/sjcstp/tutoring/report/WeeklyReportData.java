package com.sjcstp.tutoring.report;

import java.time.Instant;
import java.util.List;

/**
 * 주간보고서 양식에 채울 값. 시각은 UTC 로 받아 문서에는 Asia/Seoul 로 쓴다.
 *
 * @param place 오프라인 장소. 온라인이면 null
 * @param onlineTool 온라인 도구(예: Zoom). 오프라인이거나 모르면 null
 * @param attendees 작성자(튜터)를 맨 앞에 포함한 참석자
 * @param suggestions STUDENT_LEARNING 양식에만 쓴다
 * @param tutorEvaluation FRESHMAN_SW 양식에만 쓴다
 * @param tuteeEvaluations FRESHMAN_SW 양식에만 쓴다
 * @param nextPlan FRESHMAN_SW 양식에만 쓴다
 * @param groupPhoto 단체사진 JPEG/PNG, 없으면 null
 * @param contentPhoto 학습 내용 사진, 없으면 null
 */
public record WeeklyReportData(
        ReportProgram program,
        String teamName,
        Person author,
        List<Person> attendees,
        int sessionNumber,
        Instant startedAt,
        Instant endedAt,
        int durationMinutes,
        boolean online,
        String place,
        String onlineTool,
        String learningMethod,
        String textbook,
        String topic,
        String content,
        String achievements,
        String suggestions,
        String tutorEvaluation,
        List<TuteeEvaluation> tuteeEvaluations,
        String nextPlan,
        byte[] groupPhoto,
        byte[] contentPhoto) {

    public record TuteeEvaluation(String name, String text) {}
}
