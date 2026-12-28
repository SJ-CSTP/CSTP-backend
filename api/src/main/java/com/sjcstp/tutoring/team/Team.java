package com.sjcstp.tutoring.team;

import com.sjcstp.tutoring.program.ProgramType;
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
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "teams")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Team {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** 만들 때의 학기. 이수 기준은 (semesterId, program) 으로 찾는다 */
    private Long semesterId;
    @Enumerated(EnumType.STRING)
    private ProgramType program;
    private String name;
    private String subject;
    @Setter
    @Enumerated(EnumType.STRING)
    private TrackType track;
    @Setter
    @JdbcTypeCode(SqlTypes.CHAR)
    private String inviteCode;
    /** 센터 선발 결과의 순번. 모르면 null */
    @Setter
    private Integer centerTeamNumber;
    private Instant createdAt;

    public Team(long semesterId, ProgramType program, String name, String subject, TrackType track,
            String inviteCode, Integer centerTeamNumber, Instant createdAt) {
        this.semesterId = semesterId;
        this.program = program;
        this.name = name;
        this.subject = subject;
        this.track = track;
        this.inviteCode = inviteCode;
        this.centerTeamNumber = centerTeamNumber;
        this.createdAt = createdAt;
    }
}
