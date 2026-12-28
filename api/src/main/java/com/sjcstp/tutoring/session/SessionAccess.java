package com.sjcstp.tutoring.session;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.reporting.ReportStatus;
import com.sjcstp.tutoring.reporting.WeeklyReportRepository;
import com.sjcstp.tutoring.team.TeamAccess;
import com.sjcstp.tutoring.team.TeamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 회차 하나에 대한 권한과 잠금. */
@Component
@RequiredArgsConstructor
public class SessionAccess {
    private final SessionRepository sessions;
    private final WeeklyReportRepository reports;
    private final TeamRepository teams;
    private final TeamAccess access;

    public Session asMember(long sessionId, long userId) {
        var session = sessions.findById(sessionId).orElseThrow(SessionAccess::notFound);
        access.requireMember(session.getTeamId(), userId);
        return session;
    }

    public Session asTutor(long sessionId, long userId) {
        var session = sessions.findById(sessionId).orElseThrow(SessionAccess::notFound);
        access.requireTutor(session.getTeamId(), userId);
        return session;
    }

    /** 회차를 바꾸는 일은 모두 팀을 잠그고 한다. 삭제, 보고서 제출, 출석이 동시에 와도 하나씩 처리된다. */
    public Session lockAsTutor(long sessionId, long userId) {
        var teamId = teamId(sessionId);
        access.requireTutor(teamId, userId);
        return lock(teamId, sessionId);
    }

    /** 튜터가 고칠 수 있는 회차. 보고서를 제출했으면 409. */
    public Session lockEditable(long sessionId, long userId) {
        var session = lockAsTutor(sessionId, userId);
        requireNotSubmitted(sessionId);
        return session;
    }

    Session asTutee(long sessionId, long userId) {
        var session = sessions.findById(sessionId).orElseThrow(SessionAccess::notFound);
        requireTutee(session.getTeamId(), userId);
        return session;
    }

    Session lockAsTutee(long sessionId, long userId) {
        var teamId = teamId(sessionId);
        requireTutee(teamId, userId);
        return lock(teamId, sessionId);
    }

    private void requireTutee(long teamId, long userId) {
        if (access.requireMember(teamId, userId).isTutor()) throw ApiException.badRequest("NOT_TUTEE", "튜티만 출석할 수 있습니다.");
    }

    public void requireNotSubmitted(long sessionId) {
        if (reports.existsBySessionIdAndStatus(sessionId, ReportStatus.SUBMITTED)) {
            throw ApiException.conflict("REPORT_SUBMITTED",
                    "주간보고서를 제출한 회차는 바꿀 수 없습니다. 보고서에서 \"다시 수정\"을 누른 뒤 고쳐 주세요.");
        }
    }

    private long teamId(long sessionId) {
        return sessions.findTeamId(sessionId).orElseThrow(SessionAccess::notFound);
    }

    private Session lock(long teamId, long sessionId) {
        teams.findByIdForUpdate(teamId);
        return sessions.findById(sessionId).orElseThrow(SessionAccess::notFound);
    }

    private static ApiException notFound() {
        return ApiException.notFound("회차를 찾을 수 없습니다.");
    }
}
