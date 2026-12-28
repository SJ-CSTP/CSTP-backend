package com.sjcstp.tutoring.compliance;

import static java.util.stream.Collectors.toSet;

import com.sjcstp.tutoring.compliance.Compliance.Metric;
import com.sjcstp.tutoring.compliance.DashboardResponse.Alert;
import com.sjcstp.tutoring.compliance.DashboardResponse.ChecklistItem;
import com.sjcstp.tutoring.compliance.DashboardResponse.Level;
import com.sjcstp.tutoring.compliance.TeamProgress.Progress;
import com.sjcstp.tutoring.program.ChecklistKey;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.team.Team;
import com.sjcstp.tutoring.team.TeamAccess;
import com.sjcstp.tutoring.team.TeamRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class DashboardService {
    private final TeamProgress progress;
    private final TeamChecklistRepository checklist;
    private final TeamRepository teams;
    private final TeamAccess access;
    private final Clock clock;

    @Transactional(readOnly = true)
    public DashboardResponse get(long teamId, long userId) {
        access.requireMember(teamId, userId);
        return view(teams.findById(teamId).orElseThrow());
    }

    @Transactional
    public DashboardResponse check(long teamId, ChecklistKey key, boolean done, long userId) {
        access.requireTutor(teamId, userId);
        var team = teams.findByIdForUpdate(teamId).orElseThrow();
        var item = checklist.findByTeamIdAndItemKey(teamId, key).orElseGet(() -> new TeamChecklistItem(teamId, key));
        checklist.save(item.mark(done, clock.instant()));
        return view(team);
    }

    private DashboardResponse view(Team team) {
        var p = progress.of(team);
        var s = p.summary();
        var done = checklist.findByTeamId(team.getId()).stream().filter(TeamChecklistItem::isDone).map(TeamChecklistItem::getItemKey).collect(toSet());
        return new DashboardResponse(team.getId(), team.getProgram(), team.getTrack(), s.criteria(),
                p.endedCount(), s.sessions(), s.minutes(), s.offline(),
                p.program().getChecklist().stream().map(c -> new ChecklistItem(c.getItemKey(), c.getLabel(), done.contains(c.getItemKey()))).toList(),
                alerts(team, p), p.pending().stream().map(Session::getId).toList());
    }

    private static List<Alert> alerts(Team team, Progress p) {
        var s = p.summary();
        var alerts = new ArrayList<Alert>();
        for (var session : p.pending()) {
            alerts.add(new Alert(Level.WARNING, "%d회차 주간보고서를 아직 제출하지 않았습니다.".formatted(session.getNumber()),
                    "/teams/%d/sessions/%d/report".formatted(team.getId(), session.getId())));
        }
        if (s.shortSessions() > 0) {
            alerts.add(new Alert(Level.DANGER, "회당 %d분 미만 회차가 %d회 있어 횟수에 포함되지 않습니다."
                    .formatted(s.criteria().minMinutesPerSession(), s.shortSessions()), null));
        }
        if (s.lowAttendanceSessions() > 0) {
            alerts.add(new Alert(Level.DANGER, "튜티 참여 인원이 기준보다 적은 회차가 %d회 있어 횟수에 포함되지 않습니다."
                    .formatted(s.lowAttendanceSessions()), null));
        }
        for (var metric : Metric.values()) {
            if (s.need(metric) > 0) alerts.add(new Alert(Level.INFO, "%s: %d%s 더 필요합니다.".formatted(metric.label, s.need(metric), metric.unit), null));
        }
        return alerts;
    }
}
