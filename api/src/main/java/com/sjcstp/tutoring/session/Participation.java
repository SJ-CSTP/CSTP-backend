package com.sjcstp.tutoring.session;

import com.sjcstp.tutoring.team.Membership;
import java.util.List;
import java.util.Set;

/**
 * 회차의 참여 대상: 회차가 끝나기 전에 승인된 튜티와, 나중에 승인됐어도 출석 기록이 있는 튜티.
 * 이수 판정, 대시보드, 주간보고서, 결과보고서가 모두 이 계산을 쓴다. 순서는 팀에 들어온 순서다.
 *
 * @param present 대상 중 출석한 튜티
 * @param absent 대상 중 출석 기록이 없는 튜티(결석)
 */
public record Participation(List<Membership> present, List<Membership> absent) {
    public static Participation of(Session session, List<Membership> members, Set<Long> attendedUserIds) {
        var tutees = members.stream().filter(m -> !m.isTutor() && m.isApproved()).toList();
        return new Participation(
                tutees.stream().filter(m -> attended(m, attendedUserIds)).toList(),
                tutees.stream().filter(m -> !attended(m, attendedUserIds) && approvedBeforeEnd(m, session)).toList());
    }

    public int targetCount() {
        return present.size() + absent.size();
    }

    private static boolean attended(Membership m, Set<Long> attendedUserIds) {
        return attendedUserIds.contains(m.getUser().getId());
    }

    private static boolean approvedBeforeEnd(Membership m, Session s) {
        return s.getEndedAt() == null || m.getApprovedAt().isBefore(s.getEndedAt());
    }
}
