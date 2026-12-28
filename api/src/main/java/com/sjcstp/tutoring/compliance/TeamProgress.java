package com.sjcstp.tutoring.compliance;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toSet;

import com.sjcstp.tutoring.compliance.Compliance.EndedSession;
import com.sjcstp.tutoring.compliance.Compliance.Summary;
import com.sjcstp.tutoring.program.Program;
import com.sjcstp.tutoring.program.ProgramRepository;
import com.sjcstp.tutoring.program.ProgramResponse.Track;
import com.sjcstp.tutoring.reporting.ReportStatus;
import com.sjcstp.tutoring.reporting.WeeklyReportRepository;
import com.sjcstp.tutoring.reporting.WeeklyReportRepository.StatusOf;
import com.sjcstp.tutoring.session.Attendance;
import com.sjcstp.tutoring.session.AttendanceRepository;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.session.SessionRepository;
import com.sjcstp.tutoring.team.MembershipRepository;
import com.sjcstp.tutoring.team.Team;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 팀의 회차 기록으로 이수 현황을 계산한다. 회차 수와 상관없이 쿼리 수가 같다. */
@Component
@RequiredArgsConstructor
public class TeamProgress {
    private final SessionRepository sessions;
    private final AttendanceRepository attendances;
    private final MembershipRepository memberships;
    private final WeeklyReportRepository reports;
    private final ProgramRepository programs;

    /** pending: 끝났지만 주간보고서를 내지 않은 회차(번호순) */
    public record Progress(Program program, Summary summary, int endedCount, List<Session> pending) {}

    public Progress of(Team team) {
        var program = programs.findBySemesterIdAndProgram(team.getSemesterId(), team.getProgram()).orElseThrow();
        var criteria = program.getTracks().stream().filter(t -> t.getTrack() == team.getTrack()).findFirst().map(Track::from).orElseThrow();
        var ended = sessions.findByTeamIdOrderByNumberDesc(team.getId()).reversed().stream().filter(Session::isEnded).toList();
        var ids = ended.stream().map(Session::getId).toList();
        var tutees = memberships.findByTeamIdInOrderById(List.of(team.getId())).stream().filter(m -> m.isApproved() && !m.isTutor()).toList();
        var attended = attendances.findBySessionIdInOrderById(ids).stream()
                .collect(groupingBy(Attendance::getSessionId, mapping(a -> a.getUser().getId(), toSet())));
        var submitted = reports.findStatuses(ids).stream().filter(r -> r.getStatus() == ReportStatus.SUBMITTED)
                .map(StatusOf::getSessionId).collect(toSet());

        var summary = Compliance.summarize(ended.stream().map(s -> {
            var counted = tutees.stream().filter(m -> s.counts(m.getApprovedAt())).map(m -> m.getUser().getId()).toList();
            var present = attended.getOrDefault(s.getId(), Set.of());
            return new EndedSession(s.getDurationMinutes(), !s.isOnline(), counted.size(), (int) counted.stream().filter(present::contains).count());
        }).toList(), criteria);
        return new Progress(program, summary, ended.size(), ended.stream().filter(s -> !submitted.contains(s.getId())).toList());
    }
}
