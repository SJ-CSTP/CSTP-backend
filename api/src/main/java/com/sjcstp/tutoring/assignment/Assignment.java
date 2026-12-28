package com.sjcstp.tutoring.assignment;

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

@Entity
@Table(name = "assignments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Assignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long teamId;
    /** 연결한 회차. 회차를 지우면 null 이 된다. */
    private Long sessionId;
    private String title;
    @Column(columnDefinition = "text")
    private String description;
    @Enumerated(EnumType.STRING)
    private AssignmentType type;
    private Instant dueAt;
    private int maxScore;
    private int timeLimitMs;
    private int memoryLimitMb;
    private Instant createdAt;

    public Assignment(long teamId, Long sessionId, String title, String description, AssignmentType type, Instant dueAt,
            int maxScore, int timeLimitMs, int memoryLimitMb, Instant createdAt) {
        this.teamId = teamId;
        this.sessionId = sessionId;
        this.title = title;
        this.description = description;
        this.type = type;
        this.dueAt = dueAt;
        this.maxScore = maxScore;
        this.timeLimitMs = timeLimitMs;
        this.memoryLimitMb = memoryLimitMb;
        this.createdAt = createdAt;
    }
}
