package com.sjcstp.tutoring.notification;

import com.sjcstp.tutoring.compliance.Compliance;
import com.sjcstp.tutoring.compliance.TeamProgress;
import com.sjcstp.tutoring.config.TimeConfig;
import com.sjcstp.tutoring.program.Semester;
import com.sjcstp.tutoring.program.SemesterRepository;
import com.sjcstp.tutoring.team.Membership;
import com.sjcstp.tutoring.team.MembershipRepository;
import com.sjcstp.tutoring.team.Team;
import com.sjcstp.tutoring.team.TeamRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 학기 중 매일 아침 튜터에게 미제출 주간보고서와 기준 미달 예상을 알린다. 여러 번 돌아도 하루에 한 번만 만든다. */
@Slf4j
@Component
@RequiredArgsConstructor
class DailyNotifier {
    private final SemesterRepository semesters;
    private final TeamRepository teams;
    private final MembershipRepository memberships;
    private final TeamProgress progress;
    private final NotificationRepository notifications;
    private final TransactionTemplate tx;
    private final Clock clock;

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul")
    void run() {
        var today = LocalDate.now(clock.withZone(TimeConfig.SEOUL));
        for (var semester : semesters.findAll()) {
            if (today.isBefore(semester.getStartsOn()) || today.isAfter(semester.getEndsOn())) continue;
            for (var team : teams.findBySemesterId(semester.getId())) {
                try {
                    tx.executeWithoutResult(status -> notify(team, semester, today));
                } catch (RuntimeException e) {
                    // 한 팀의 문제로 나머지 팀이 알림을 못 받지 않게 한다
                    log.error("알림을 만들지 못함: teamId={}", team.getId(), e);
                }
            }
        }
    }

    private void notify(Team team, Semester semester, LocalDate today) {
        var tutors = memberships.findByTeamIdInOrderById(List.of(team.getId())).stream()
                .filter(Membership::isTutor).map(m -> m.getUser().getId()).toList();
        var p = progress.of(team);
        for (var tutorId : tutors) {
            for (var s : p.pending()) {
                add(tutorId, "[%s] %d회차 주간보고서를 아직 제출하지 않았습니다.".formatted(team.getName(), s.getNumber()),
                        "/teams/%d/sessions/%d/report".formatted(team.getId(), s.getId()), today + ":report:" + s.getId());
            }
            for (var w : Compliance.predictShortfall(p.summary(), remainingWeeks(today, semester.getEndsOn()))) {
                add(tutorId, "[%s] %s".formatted(team.getName(), w.message()), "/teams/" + team.getId(),
                        today + ":shortfall:" + w.metric() + ":" + team.getId());
            }
        }
    }

    private void add(long userId, String message, String link, String dedupeKey) {
        notifications.addOnce(userId, message, link, dedupeKey, clock.instant());
    }

    /** 오늘을 포함해 종료일까지 남은 주. 하루라도 남은 주는 활동할 수 있는 주로 센다. */
    static int remainingWeeks(LocalDate today, LocalDate endsOn) {
        return (int) Math.ceilDiv(ChronoUnit.DAYS.between(today, endsOn) + 1, 7L);
    }
}
