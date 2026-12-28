package com.sjcstp.tutoring.compliance;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sjcstp.tutoring.program.ChecklistKey;
import com.sjcstp.tutoring.program.ProgramResponse.Track;
import com.sjcstp.tutoring.program.ProgramType;
import com.sjcstp.tutoring.program.TrackType;
import java.util.List;

/** sessionCount 는 끝난 회차 전부, 나머지 숫자는 인정된 회차만 센다. */
public record DashboardResponse(
        long teamId, ProgramType program, TrackType track, Track criteria,
        int sessionCount, int validSessionCount, int totalMinutes, int offlineCount,
        List<ChecklistItem> checklist, List<Alert> alerts, List<Long> pendingWeeklyReports) {

    public record ChecklistItem(ChecklistKey key, String label, boolean done) {}

    public enum Level { INFO, WARNING, DANGER }

    public record Alert(Level level, String message, @JsonInclude(JsonInclude.Include.NON_NULL) String link) {}
}
