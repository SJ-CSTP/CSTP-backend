package com.sjcstp.tutoring.team;

import com.sjcstp.tutoring.user.User;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "memberships")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Membership {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long teamId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;
    @Enumerated(EnumType.STRING)
    private TeamRole role;
    @Enumerated(EnumType.STRING)
    private MembershipStatus status;
    private Instant createdAt;
    /** 참여 인원과 결석은 회차가 끝나기 전에 승인된 튜티만 센다. 승인된 적이 없으면 null */
    private Instant approvedAt;

    public static Membership tutor(long teamId, User user, Instant now) {
        var m = new Membership(teamId, user, TeamRole.TUTOR, now);
        m.approve(now);
        return m;
    }

    public static Membership request(long teamId, User user, Instant now) {
        return new Membership(teamId, user, TeamRole.TUTEE, now);
    }

    private Membership(long teamId, User user, TeamRole role, Instant now) {
        this.teamId = teamId;
        this.user = user;
        this.role = role;
        this.status = MembershipStatus.PENDING;
        this.createdAt = now;
    }

    /** 이미 승인됐으면 처음 승인 시각을 지킨다. */
    public void approve(Instant now) {
        if (status == MembershipStatus.APPROVED) return;
        status = MembershipStatus.APPROVED;
        approvedAt = now;
    }

    public void reject() {
        status = MembershipStatus.REJECTED;
    }

    public void requestAgain() {
        status = MembershipStatus.PENDING;
    }

    public boolean isApproved() {
        return status == MembershipStatus.APPROVED;
    }

    public boolean isTutor() {
        return role == TeamRole.TUTOR;
    }
}
