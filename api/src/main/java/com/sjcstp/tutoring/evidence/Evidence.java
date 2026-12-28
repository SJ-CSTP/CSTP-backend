package com.sjcstp.tutoring.evidence;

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
@Table(name = "evidences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Evidence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long sessionId;
    @Enumerated(EnumType.STRING)
    private EvidenceKind kind;
    @Enumerated(EnumType.STRING)
    private EvidenceSource source;
    private String objectKey;
    private String contentType;
    /** 서버가 받은 시각 */
    private Instant capturedAt;

    public Evidence(long sessionId, EvidenceKind kind, EvidenceSource source, String objectKey, String contentType, Instant capturedAt) {
        this.sessionId = sessionId;
        this.kind = kind;
        this.source = source;
        this.objectKey = objectKey;
        this.contentType = contentType;
        this.capturedAt = capturedAt;
    }
}
