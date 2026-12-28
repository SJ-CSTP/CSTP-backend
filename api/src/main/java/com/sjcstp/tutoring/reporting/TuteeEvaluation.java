package com.sjcstp.tutoring.reporting;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 튜터가 고친 활동평가 문장. 행이 없으면 과제 결과로 만든 초안을 쓴다. */
@Entity
@Table(name = "tutee_evaluations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TuteeEvaluation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long sessionId;
    private Long userId;
    @Column(columnDefinition = "text")
    private String text;
    private Instant updatedAt;

    public TuteeEvaluation(long sessionId, long userId) {
        this.sessionId = sessionId;
        this.userId = userId;
    }

    public TuteeEvaluation write(String text, Instant now) {
        this.text = text;
        this.updatedAt = now;
        return this;
    }
}
