package com.sjcstp.tutoring.session;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Session {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long teamId;
    private int number;
    @Enumerated(EnumType.STRING)
    private SessionStatus status;
    @Enumerated(EnumType.STRING)
    private SessionMode mode;
    /** 온라인이거나 정하지 않았으면 null */
    private String placeBuilding;
    private String placeDetail;
    /** 온라인일 때만 */
    private String onlineTool;
    private Instant startedAt;
    private Instant endedAt;
    private Integer durationMinutes;
    @JdbcTypeCode(SqlTypes.CHAR)
    private String attendanceCode;

    public Session(long teamId, int number, String attendanceCode, Instant startedAt) {
        this.teamId = teamId;
        this.number = number;
        this.status = SessionStatus.IN_PROGRESS;
        this.attendanceCode = attendanceCode;
        this.startedAt = startedAt;
    }

    public void changePlace(SessionMode mode, Place place, String onlineTool) {
        var online = mode == SessionMode.ONLINE;
        this.mode = mode;
        this.placeBuilding = online || place == null ? null : place.building();
        this.placeDetail = online || place == null ? null : place.detail();
        this.onlineTool = online ? onlineTool : null;
    }

    /** 활동 시간은 분 아래를 버린다. */
    public void endAt(Instant endedAt) {
        this.status = SessionStatus.ENDED;
        this.endedAt = endedAt;
        this.durationMinutes = (int) Duration.between(startedAt, endedAt).toMinutes();
    }

    public Place place() {
        return placeBuilding == null ? null : new Place(placeBuilding, placeDetail);
    }

    public boolean isEnded() {
        return status == SessionStatus.ENDED;
    }

    public boolean isOnline() {
        return mode == SessionMode.ONLINE;
    }

    /** 참여 인원과 결석은 이 회차가 끝나기 전에 승인된 튜티만 센다. */
    public boolean counts(Instant approvedAt) {
        return approvedAt != null && (endedAt == null || approvedAt.isBefore(endedAt));
    }
}
