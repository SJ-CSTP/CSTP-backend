package com.sjcstp.tutoring.team;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sjcstp.tutoring.common.InputText;
import com.sjcstp.tutoring.program.ProgramType;
import com.sjcstp.tutoring.program.TrackType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

final class TeamDtos {
    /** centerTeamNumber 는 1.5 같은 값도 받아서 INVALID_TEAM_NUMBER 로 답하려고 BigDecimal 이다. */
    record CreateTeamRequest(
            @NotBlank(message = "팀명을 입력해 주세요.") @Size(max = 40, message = "팀명은 40자까지입니다.") String name,
            @NotBlank(message = "과목을 입력해 주세요.") @Size(max = 40, message = "과목은 40자까지입니다.") String subject,
            @NotNull(message = "프로그램을 골라 주세요.") ProgramType program,
            @NotNull(message = "목표 구간을 골라 주세요.") TrackType track,
            BigDecimal centerTeamNumber) {
        CreateTeamRequest {
            name = InputText.clean(name);
            subject = InputText.clean(subject);
        }
    }

    record JoinRequest(@NotBlank(message = "초대코드를 입력해 주세요.") String inviteCode) {}

    record TrackRequest(@NotNull(message = "목표 구간을 골라 주세요.") TrackType track) {}

    record CenterNumberRequest(BigDecimal centerTeamNumber) {}

    /** inviteCode 는 튜터에게만 있고, 아니면 필드 자체가 없다. */
    record TeamResponse(
            long id, String name, String subject, ProgramType program, TrackType track,
            @JsonInclude(JsonInclude.Include.NON_NULL) String inviteCode,
            @Nullable Integer centerTeamNumber, TeamRole myRole, MembershipStatus myStatus,
            List<Member> members, List<TrackChange> trackHistory, Instant createdAt) {}

    /** approvedAt 은 승인된 적이 없으면 null */
    record Member(long membershipId, long userId, String name, String studentId, TeamRole role, MembershipStatus status, @Nullable Instant approvedAt) {
        static Member from(Membership m) {
            var u = m.getUser();
            return new Member(m.getId(), u.getId(), u.getName(), u.getStudentId(), m.getRole(), m.getStatus(), m.getApprovedAt());
        }
    }

    record TrackChange(@Nullable TrackType from, TrackType to, Instant changedAt) {
        static TrackChange from(TeamTrackChange c) {
            return new TrackChange(c.getFromTrack(), c.getToTrack(), c.getChangedAt());
        }
    }

    private TeamDtos() {}
}
