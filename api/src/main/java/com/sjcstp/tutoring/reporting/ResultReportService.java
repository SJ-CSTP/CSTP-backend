package com.sjcstp.tutoring.reporting;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import com.sjcstp.tutoring.assignment.Assignment;
import com.sjcstp.tutoring.assignment.AssignmentRepository;
import com.sjcstp.tutoring.assignment.Submission;
import com.sjcstp.tutoring.assignment.SubmissionRepository;
import com.sjcstp.tutoring.reporting.ReportDtos.AssignmentStat;
import com.sjcstp.tutoring.reporting.ReportDtos.ResultReportResponse;
import com.sjcstp.tutoring.reporting.ReportDtos.ResultRow;
import com.sjcstp.tutoring.reporting.ReportDtos.TuteeStat;
import com.sjcstp.tutoring.session.Attendance;
import com.sjcstp.tutoring.session.AttendanceRepository;
import com.sjcstp.tutoring.session.Participation;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.session.SessionRepository;
import com.sjcstp.tutoring.team.Membership;
import com.sjcstp.tutoring.team.MembershipRepository;
import com.sjcstp.tutoring.team.TeamAccess;
import com.sjcstp.tutoring.team.TeamRepository;
import com.sjcstp.tutoring.user.User;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.LongFunction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 끝난 회차와 과제를 모은다. 총 시간은 이수 판정과 달리 끝난 회차 전부의 합이다. */
@Service
@RequiredArgsConstructor
class ResultReportService {
    private final TeamAccess access;
    private final TeamRepository teams;
    private final MembershipRepository memberships;
    private final SessionRepository sessions;
    private final AttendanceRepository attendances;
    private final WeeklyReportRepository reports;
    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;

    record Loaded(ResultReportResponse view, User tutor, List<User> tutees, List<Session> sessions) {}

    @Transactional(readOnly = true)
    public Loaded load(long teamId, long userId) {
        access.requireTutor(teamId, userId);
        var team = teams.findById(teamId).orElseThrow();
        var members = memberships.findByTeamIdInOrderById(List.of(teamId));
        var tutor = members.stream().filter(Membership::isTutor).findFirst().orElseThrow().getUser();
        var tutees = members.stream().filter(m -> m.isApproved() && !m.isTutor()).toList();

        var all = sessions.findByTeamIdOrderByNumberDesc(teamId).reversed();
        var ended = all.stream().filter(Session::isEnded).toList();
        var ids = ended.stream().map(Session::getId).toList();
        var numbers = all.stream().collect(toMap(Session::getId, Session::getNumber));
        var attended = attendances.findBySessionIdInOrderById(ids).stream()
                .collect(groupingBy(Attendance::getSessionId, mapping(a -> a.getUser().getId(), toSet())));
        var participations = ended.stream().map(s -> Participation.of(s, members, attended.getOrDefault(s.getId(), Set.of()))).toList();
        var weekly = reports.findBySessionIdIn(ids).stream().collect(toMap(WeeklyReport::getSessionId, w -> w));

        var given = assignments.findByTeamIdOrderByCreatedAtDescIdDesc(teamId).reversed();
        var maxScores = given.stream().collect(toMap(Assignment::getId, Assignment::getMaxScore));
        var tuteeIds = tutees.stream().map(m -> m.getUser().getId()).collect(toSet());
        var latest = given.isEmpty() ? List.<Submission>of()
                : submissions.findAllWithUser(submissions.findLatestIds(maxScores.keySet(), null)).stream()
                        .filter(s -> tuteeIds.contains(s.getUser().getId())).toList();
        var byTutee = latest.stream().collect(groupingBy(s -> s.getUser().getId()));
        var byAssignment = latest.stream().collect(groupingBy(Submission::getAssignmentId));

        var rows = ended.stream().map(s -> {
            var w = weekly.get(s.getId());
            return new ResultRow(s.getNumber(), s.getStartedAt(), s.getStartedAt(), s.getEndedAt(), s.getDurationMinutes(), placeText(s), s.getMode(),
                    w == null ? "" : w.getLearningMethod(), w == null ? "" : w.getTopic());
        }).toList();
        var tuteeStats = tutees.stream().map(m -> {
            var u = m.getUser();
            var absences = (int) participations.stream().filter(p -> p.absent().contains(m)).count();
            var mine = byTutee.getOrDefault(u.getId(), List.of());
            return new TuteeStat(u.getId(), u.getName(), u.getStudentId(), absences, rate(mine.size(), given.size()), averageScoreRate(mine, maxScores::get));
        }).toList();
        var assignmentStats = given.stream().map(a -> {
            var subs = byAssignment.getOrDefault(a.getId(), List.of());
            return new AssignmentStat(a.getId(), a.getTitle(), a.getSessionId() == null ? null : numbers.get(a.getSessionId()),
                    rate(subs.size(), tutees.size()), averageScoreRate(subs, maxScores::get));
        }).toList();

        var view = new ResultReportResponse(teamId, team.getName(), team.getSubject(), team.getProgram(), team.getTrack(), tutor.getName(),
                ended.isEmpty() ? null : ended.getFirst().getStartedAt(), ended.isEmpty() ? null : ended.getLast().getStartedAt(),
                ended.size(), ended.stream().mapToInt(Session::getDurationMinutes).sum(), rows, tuteeStats, assignmentStats);
        return new Loaded(view, tutor, tutees.stream().map(Membership::getUser).toList(), ended);
    }

    static String placeText(Session s) {
        if (s.isOnline()) return s.getOnlineTool() == null ? "온라인" : "온라인 (" + s.getOnlineTool() + ")";
        return offlinePlace(s) == null ? "" : offlinePlace(s);
    }

    /** 건물과 상세 장소를 이은 값. 온라인이거나 정하지 않았으면 null */
    static String offlinePlace(Session s) {
        return s.place() == null ? null : (s.place().building() + " " + s.place().detail()).trim();
    }

    private static double rate(int count, int total) {
        return total == 0 ? 0 : (double) count / total;
    }

    private static Double averageScoreRate(Collection<Submission> submissions, LongFunction<Integer> maxScore) {
        var average = submissions.stream().filter(s -> s.getScore() != null)
                .mapToDouble(s -> (double) s.getScore() / maxScore.apply(s.getAssignmentId())).average();
        return average.isPresent() ? average.getAsDouble() : null;
    }
}
