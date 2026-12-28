package com.sjcstp.tutoring.reporting;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 주간보고서에서 튜터가 쓰는 칸. 나머지 칸은 회차 기록에서 만든다. */
@Entity
@Table(name = "weekly_reports")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WeeklyReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;
    @Setter(AccessLevel.NONE)
    private Long sessionId;
    private String learningMethod = "";
    private String textbook = "";
    private String topic = "";
    @Column(columnDefinition = "text")
    private String content = "";
    @Column(columnDefinition = "text")
    private String achievements = "";
    @Column(columnDefinition = "text")
    private String suggestions = "";
    @Column(columnDefinition = "text")
    private String nextPlan = "";
    @Column(columnDefinition = "text")
    private String tutorEvaluation = "";
    @Enumerated(EnumType.STRING)
    private ReportStatus status = ReportStatus.DRAFT;
    private Instant submittedAt;
    /** 제출한 순간의 튜티별 활동평가(JSON) */
    @JdbcTypeCode(SqlTypes.JSON)
    private String submittedEvaluations;
    private Instant updatedAt;

    public WeeklyReport(long sessionId) {
        this.sessionId = sessionId;
    }

    public boolean isSubmitted() {
        return status == ReportStatus.SUBMITTED;
    }
}
