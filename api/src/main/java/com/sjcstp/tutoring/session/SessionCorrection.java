package com.sjcstp.tutoring.session;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 튜터가 회차를 고친 기록. 회차를 지워도 남는다. */
@Entity
@Table(name = "session_corrections")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SessionCorrection {
    public enum Type { DELETE, END_TIME, ATTENDANCE_ADD, ATTENDANCE_REMOVE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long teamId;
    private Long sessionId;
    private int sessionNumber;
    private Long actorId;
    @Enumerated(EnumType.STRING)
    private Type type;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detail;
    private Instant createdAt;

    public SessionCorrection(Session session, long actorId, Type type, Map<String, Object> detail, Instant createdAt) {
        this.teamId = session.getTeamId();
        this.sessionId = session.getId();
        this.sessionNumber = session.getNumber();
        this.actorId = actorId;
        this.type = type;
        this.detail = detail;
        this.createdAt = createdAt;
    }
}
