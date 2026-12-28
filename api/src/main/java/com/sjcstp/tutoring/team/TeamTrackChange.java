package com.sjcstp.tutoring.team;

import com.sjcstp.tutoring.program.TrackType;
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
@Table(name = "team_track_changes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeamTrackChange {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long teamId;
    /** 팀을 만들 때는 null */
    @Enumerated(EnumType.STRING)
    private TrackType fromTrack;
    @Enumerated(EnumType.STRING)
    private TrackType toTrack;
    private Instant changedAt;

    public TeamTrackChange(long teamId, TrackType fromTrack, TrackType toTrack, Instant changedAt) {
        this.teamId = teamId;
        this.fromTrack = fromTrack;
        this.toTrack = toTrack;
        this.changedAt = changedAt;
    }
}
