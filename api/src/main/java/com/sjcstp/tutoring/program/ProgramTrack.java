package com.sjcstp.tutoring.program;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "program_tracks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProgramTrack {
    @Id
    private Long id;
    @Enumerated(EnumType.STRING)
    private TrackType track;
    private int minSessions;
    private int minMinutesPerSession;
    private int minTotalMinutes;
    private int minOfflineSessions;
}
