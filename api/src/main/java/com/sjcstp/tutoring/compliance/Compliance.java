package com.sjcstp.tutoring.compliance;

import com.sjcstp.tutoring.program.ProgramResponse.Track;
import java.util.ArrayList;
import java.util.List;

/** 이수 판정. CSTP-frontend 의 lib/compliance.ts 와 같은 입력에 같은 결과를 내야 한다. */
public final class Compliance {
    /** 종료된 회차 하나. tuteeCount 는 참여 대상(Participation) 수, attended 는 그중 출석한 수 */
    public record EndedSession(int durationMinutes, boolean offline, int tuteeCount, int attended) {}

    public enum Metric {
        SESSIONS("활동 횟수", "회"), MINUTES("총 활동 시간", "분"), OFFLINE("오프라인 횟수", "회");

        final String label;
        final String unit;

        Metric(String label, String unit) {
            this.label = label;
            this.unit = unit;
        }
    }

    /** 활동 횟수, 총 시간, 오프라인 횟수는 인정된 회차만 센다. */
    public record Summary(int sessions, int minutes, int offline, int shortSessions, int lowAttendanceSessions, Track criteria) {
        /** 기준까지 모자란 만큼. 채웠으면 0 */
        public int need(Metric metric) {
            return Math.max(0, switch (metric) {
                case SESSIONS -> criteria.minSessions() - sessions;
                case MINUTES -> criteria.minTotalMinutes() - minutes;
                case OFFLINE -> criteria.minOfflineSessions() - offline;
            });
        }
    }

    public record Shortfall(Metric metric, String message) {}

    /** 센터 공지: 튜티 4명이면 3명, 3명이면 2명, 2명이면 1명 이상. 5명부터는 과반수로 본다. */
    public static int minTuteeAttendance(int tuteeCount) {
        if (tuteeCount <= 0) return 0;
        if (tuteeCount <= 2) return 1;
        if (tuteeCount == 3) return 2;
        if (tuteeCount == 4) return 3;
        return tuteeCount / 2 + 1;
    }

    public static Summary summarize(List<EndedSession> ended, Track criteria) {
        var longEnough = ended.stream().filter(s -> s.durationMinutes() >= criteria.minMinutesPerSession()).toList();
        var valid = longEnough.stream().filter(s -> s.attended() >= minTuteeAttendance(s.tuteeCount())).toList();
        return new Summary(valid.size(), valid.stream().mapToInt(EndedSession::durationMinutes).sum(),
                (int) valid.stream().filter(EndedSession::offline).count(),
                ended.size() - longEnough.size(), longEnough.size() - valid.size(), criteria);
    }

    /** 주 1회 활동을 가정하고, 남은 주보다 남은 횟수가 많으면 미달 위험으로 본다. */
    public static List<Shortfall> predictShortfall(Summary summary, int remainingWeeks) {
        var warnings = new ArrayList<Shortfall>();
        var sessions = summary.need(Metric.SESSIONS);
        var offline = summary.need(Metric.OFFLINE);
        if (sessions > remainingWeeks) {
            warnings.add(new Shortfall(Metric.SESSIONS,
                    "남은 %d주 동안 주 1회로는 활동 횟수 %d회를 채우기 어렵습니다.".formatted(remainingWeeks, sessions)));
        }
        if (offline > remainingWeeks) {
            warnings.add(new Shortfall(Metric.OFFLINE, "남은 %d주 동안 오프라인 %d회를 채우기 어렵습니다.".formatted(remainingWeeks, offline)));
        }
        return warnings;
    }

    private Compliance() {}
}
