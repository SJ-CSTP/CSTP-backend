package com.sjcstp.tutoring.team;

import com.sjcstp.tutoring.common.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 팀 단위 권한. 팀에 딸린 모든 API 는 먼저 이것으로 확인한다. */
@Component
@RequiredArgsConstructor
public class TeamAccess {
    private final MembershipRepository memberships;

    /** 승인된 멤버가 아니면 403. 없는 팀도 403 이다. */
    public Membership requireMember(long teamId, long userId) {
        return memberships.findByTeamIdAndUserId(teamId, userId)
                .filter(Membership::isApproved)
                .orElseThrow(TeamAccess::notMember);
    }

    public Membership requireTutor(long teamId, long userId) {
        var m = requireMember(teamId, userId);
        if (!m.isTutor()) throw ApiException.forbidden("튜터만 할 수 있습니다.");
        return m;
    }

    /** 팀 상세만 승인 대기자에게도 보여준다. 거절된 사람은 403. */
    Membership requireMemberOrPending(long teamId, long userId) {
        return memberships.findByTeamIdAndUserId(teamId, userId)
                .filter(m -> m.getStatus() != MembershipStatus.REJECTED)
                .orElseThrow(TeamAccess::notMember);
    }

    private static ApiException notMember() {
        return ApiException.forbidden("이 팀의 멤버가 아닙니다.");
    }
}
