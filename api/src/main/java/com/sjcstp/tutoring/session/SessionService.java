package com.sjcstp.tutoring.session;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.evidence.EvidenceRepository;
import com.sjcstp.tutoring.evidence.EvidenceSource;
import com.sjcstp.tutoring.evidence.EvidenceViews;
import com.sjcstp.tutoring.reporting.ReportStatus;
import com.sjcstp.tutoring.reporting.WeeklyReportRepository;
import com.sjcstp.tutoring.reporting.WeeklyReportRepository.StatusOf;
import com.sjcstp.tutoring.session.SessionCorrection.Type;
import com.sjcstp.tutoring.session.SessionDtos.AttendanceResponse;
import com.sjcstp.tutoring.session.SessionDtos.PlaceRequest;
import com.sjcstp.tutoring.session.SessionDtos.SessionResponse;
import com.sjcstp.tutoring.team.MembershipRepository;
import com.sjcstp.tutoring.team.TeamAccess;
import com.sjcstp.tutoring.team.TeamRepository;
import com.sjcstp.tutoring.user.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Transactional
class SessionService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SessionRepository sessions;
    private final AttendanceRepository attendances;
    private final SessionCorrectionRepository corrections;
    private final WeeklyReportRepository reports;
    private final EvidenceViews evidences;
    private final EvidenceRepository evidenceRows;
    private final MembershipRepository memberships;
    private final TeamRepository teams;
    private final UserRepository users;
    private final TeamAccess access;
    private final SessionAccess sessionAccess;
    private final AttendanceCodeGuard codeGuard;
    private final TransactionTemplate tx;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<SessionResponse> list(long teamId, long userId) {
        var tutor = access.requireMember(teamId, userId).isTutor();
        return views(sessions.findByTeamIdOrderByNumberDesc(teamId), tutor);
    }

    @Transactional(readOnly = true)
    public SessionResponse get(long sessionId, long userId) {
        var session = sessionAccess.asMember(sessionId, userId);
        return view(session, access.requireMember(session.getTeamId(), userId).isTutor());
    }

    public SessionResponse start(long teamId, PlaceRequest request, long userId) {
        access.requireTutor(teamId, userId);
        teams.findByIdForUpdate(teamId);
        if (sessions.existsByTeamIdAndStatus(teamId, SessionStatus.IN_PROGRESS)) {
            throw ApiException.conflict("SESSION_IN_PROGRESS", "이미 진행 중인 회차가 있습니다.");
        }
        var code = String.valueOf(RANDOM.nextInt(1000, 10000));
        var session = new Session(teamId, sessions.findLastNumber(teamId) + 1, code, clock.instant());
        session.changePlace(request.mode(), request.place(), request.onlineTool());
        return view(sessions.save(session), true);
    }

    public SessionResponse end(long sessionId, long userId) {
        var session = sessionAccess.lockAsTutor(sessionId, userId);
        if (session.isEnded()) throw ApiException.conflict("ALREADY_ENDED", "이미 종료된 회차입니다.");
        session.endAt(clock.instant());
        return view(session, true);
    }

    public SessionResponse changePlace(long sessionId, PlaceRequest request, long userId) {
        var session = sessionAccess.lockEditable(sessionId, userId);
        if (request.mode() == SessionMode.OFFLINE && evidenceRows.existsBySessionIdAndSource(sessionId, EvidenceSource.SCREEN)) {
            throw ApiException.badRequest("SCREEN_ONLY_ONLINE", "화면 캡처 사진이 있어 대면으로 바꿀 수 없습니다. 사진을 다시 찍은 뒤 바꿔 주세요.");
        }
        session.changePlace(request.mode(), request.place(), request.onlineTool());
        return view(session, true);
    }

    public SessionResponse changeEndTime(long sessionId, Instant endedAt, long userId) {
        var session = sessionAccess.lockAsTutor(sessionId, userId);
        if (!session.isEnded()) throw ApiException.conflict("SESSION_NOT_ENDED", "종료한 회차만 종료 시각을 바꿀 수 있습니다.");
        sessionAccess.requireNotSubmitted(sessionId);
        var before = session.getEndedAt();
        if (endedAt == null || !endedAt.isAfter(session.getStartedAt()) || !endedAt.isBefore(before)) {
            throw ApiException.badRequest("INVALID_END_TIME", "종료 시각은 시작보다 뒤이고 지금 종료 시각보다 앞이어야 합니다.");
        }
        session.endAt(endedAt);
        attendances.moveLateTo(sessionId, endedAt);
        record(session, userId, Type.END_TIME, Map.of("from", before.toString(), "to", endedAt.toString()));
        return view(session, true);
    }

    /** 코드를 먼저 확인하고 나서 팀을 잠근다. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public SessionResponse attend(long sessionId, String code, long userId) {
        var before = requireInProgress(sessionAccess.asTutee(sessionId, userId));
        codeGuard.check(sessionId, userId, before.getAttendanceCode().equals(code));
        return tx.execute(status -> {
            var session = requireInProgress(sessionAccess.lockAsTutee(sessionId, userId));
            addAttendance(session, userId, clock.instant());
            return view(session, false);
        });
    }

    private static Session requireInProgress(Session session) {
        if (session.isEnded()) throw ApiException.conflict("SESSION_NOT_IN_PROGRESS", "진행 중인 회차가 아닙니다.");
        return session;
    }

    public SessionResponse addAttendance(long sessionId, long targetId, long userId) {
        var session = sessionAccess.lockEditable(sessionId, userId);
        memberships.findByTeamIdAndUserId(session.getTeamId(), targetId)
                .filter(m -> m.isApproved() && !m.isTutor())
                .orElseThrow(() -> ApiException.badRequest("NOT_TUTEE", "승인된 튜티만 출석 처리할 수 있습니다."));
        // 끝난 회차에 나중 시각이 남지 않게 종료 시각을 넘기지 않는다
        var at = session.isEnded() ? session.getEndedAt() : clock.instant();
        if (addAttendance(session, targetId, at)) record(session, userId, Type.ATTENDANCE_ADD, Map.of("userId", targetId));
        return view(session, true);
    }

    public SessionResponse removeAttendance(long sessionId, long targetId, long userId) {
        var session = sessionAccess.lockEditable(sessionId, userId);
        attendances.findBySessionIdAndUserId(sessionId, targetId).ifPresent(a -> {
            attendances.delete(a);
            record(session, userId, Type.ATTENDANCE_REMOVE, Map.of("userId", targetId, "attendedAt", a.getAttendedAt().toString()));
        });
        return view(session, true);
    }

    private boolean addAttendance(Session session, long targetId, Instant at) {
        if (attendances.findBySessionIdAndUserId(session.getId(), targetId).isPresent()) return false;
        attendances.save(new Attendance(session.getId(), users.getReferenceById(targetId), at));
        return true;
    }

    private void record(Session session, long userId, Type type, Map<String, Object> detail) {
        corrections.save(new SessionCorrection(session, userId, type, detail, clock.instant()));
    }

    private SessionResponse view(Session session, boolean tutor) {
        return views(List.of(session), tutor).getFirst();
    }

    private List<SessionResponse> views(List<Session> list, boolean tutor) {
        var ids = list.stream().map(Session::getId).toList();
        var attended = attendances.findBySessionIdInOrderById(ids).stream().collect(groupingBy(Attendance::getSessionId, mapping(
                a -> new AttendanceResponse(a.getUser().getId(), a.getUser().getName(), a.getAttendedAt()), toList())));
        var photos = evidences.bySession(ids);
        var statuses = reports.findStatuses(ids).stream().collect(toMap(StatusOf::getSessionId, StatusOf::getStatus));
        return list.stream().map(s -> new SessionResponse(
                s.getId(), s.getTeamId(), s.getNumber(), s.getStatus(), s.getMode(), s.place(), s.getOnlineTool(),
                s.getStartedAt(), s.getEndedAt(), s.getDurationMinutes(),
                tutor && !s.isEnded() ? s.getAttendanceCode() : null,
                attended.getOrDefault(s.getId(), List.of()), photos.getOrDefault(s.getId(), List.of()),
                statuses.getOrDefault(s.getId(), ReportStatus.NONE))).toList();
    }
}
