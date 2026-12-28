package com.sjcstp.tutoring.reporting;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sjcstp.tutoring.assignment.AssignmentType;
import com.sjcstp.tutoring.common.InputText;
import com.sjcstp.tutoring.evidence.EvidenceResponse;
import com.sjcstp.tutoring.program.ProgramType;
import com.sjcstp.tutoring.program.TrackType;
import com.sjcstp.tutoring.session.Place;
import com.sjcstp.tutoring.session.SessionMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

final class ReportDtos {
    record Participant(String name, String department) {}

    /** passed, total 은 채점된 코드 과제에만 있다. */
    record EvaluationSource(
            long assignmentId, String title, AssignmentType type, boolean submitted, @Nullable Integer score, int maxScore, @Nullable String comment,
            @JsonInclude(JsonInclude.Include.NON_NULL) Integer passed, @JsonInclude(JsonInclude.Include.NON_NULL) Integer total) {}

    record EvaluationResponse(long userId, String name, List<EvaluationSource> sources, String text, boolean editedByTutor) {}

    record WeeklyReportResponse(
            long sessionId, long teamId, ProgramType program, int sessionNumber, @Nullable Integer teamNumber, String teamName, String author,
            Instant date, Instant startedAt, Instant endedAt, int durationMinutes, SessionMode mode, @Nullable Place place, @Nullable String onlineTool,
            List<String> attendees, List<Participant> participants, List<String> absentees, List<EvidenceResponse> evidences,
            String learningMethod, String textbook, String topic, String content, String achievements, String suggestions,
            String nextPlan, String tutorEvaluation, List<EvaluationResponse> tuteeEvaluations, ReportStatus status, Instant updatedAt) {}

    static final int MAX_EVALUATION = 1000;

    record EvaluationInput(@NotNull Long userId, @NotNull @Size(max = MAX_EVALUATION, message = "활동평가는 1000자까지입니다.") String text) {}

    /** nextPlan, tutorEvaluation 이 없으면(null) 저장된 값을 그대로 둔다. */
    record WeeklyReportRequest(
            @Size(max = 200, message = "학습 방식은 200자까지입니다.") String learningMethod,
            @Size(max = 200, message = "교재는 200자까지입니다.") String textbook,
            @Size(max = 200, message = "주제는 200자까지입니다.") String topic,
            @Size(max = 5000, message = "내용은 5000자까지입니다.") String content,
            @Size(max = 5000, message = "주요 성과는 5000자까지입니다.") String achievements,
            @Size(max = 5000, message = "개선점은 5000자까지입니다.") String suggestions,
            @Size(max = 1000, message = "다음 활동계획은 1000자까지입니다.") String nextPlan,
            @Size(max = 1000, message = "튜터 활동평가는 1000자까지입니다.") String tutorEvaluation,
            List<@NotNull @Valid EvaluationInput> tuteeEvaluations) {
        WeeklyReportRequest {
            learningMethod = InputText.clean(learningMethod);
            textbook = InputText.clean(textbook);
            topic = InputText.clean(topic);
        }
    }

    record ResultRow(
            int sessionNumber, Instant date, Instant startedAt, Instant endedAt, int durationMinutes, String place, SessionMode mode,
            String learningMethod, String topic) {}

    /** 비율은 0~1. 점수가 있는 제출이 없으면 averageScoreRate 는 null */
    record TuteeStat(long userId, String name, String studentId, int absences, double submissionRate, @Nullable Double averageScoreRate) {}

    record AssignmentStat(long assignmentId, String title, @Nullable Integer sessionNumber, double submissionRate, @Nullable Double averageScoreRate) {}

    record ResultReportResponse(
            long teamId, String teamName, String subject, ProgramType program, TrackType track, String tutorName,
            @Nullable Instant periodStart, @Nullable Instant periodEnd, int totalSessions, int totalMinutes,
            List<ResultRow> rows, List<TuteeStat> tutees, List<AssignmentStat> assignments) {}

    private ReportDtos() {}
}
