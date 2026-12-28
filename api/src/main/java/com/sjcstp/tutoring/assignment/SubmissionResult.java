package com.sjcstp.tutoring.assignment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "submission_results")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubmissionResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long submissionId;
    private Long testCaseId;
    @Enumerated(EnumType.STRING)
    private Verdict verdict;
    private Integer timeMs;
    private Integer memoryKb;
    /** 숨김 케이스면 저장하지 않는다. */
    @Column(columnDefinition = "text")
    private String actualOutput;

    public SubmissionResult(long submissionId, long testCaseId, Verdict verdict, Integer timeMs, Integer memoryKb, String actualOutput) {
        this.submissionId = submissionId;
        this.testCaseId = testCaseId;
        this.verdict = verdict;
        this.timeMs = timeMs;
        this.memoryKb = memoryKb;
        this.actualOutput = actualOutput;
    }
}
