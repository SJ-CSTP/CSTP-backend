package com.sjcstp.tutoring.session;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sjcstp.tutoring.common.InputText;
import com.sjcstp.tutoring.evidence.EvidenceResponse;
import com.sjcstp.tutoring.reporting.ReportStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

final class SessionDtos {
    /** 회차 시작과 장소 수정이 같은 모양이다. */
    record PlaceRequest(
            @NotNull(message = "진행 방식을 골라 주세요.") SessionMode mode,
            @Valid Place place,
            @Size(max = 50, message = "온라인 도구는 50자까지 입력할 수 있습니다.") String onlineTool) {
        PlaceRequest {
            onlineTool = InputText.clean(onlineTool);
            if (onlineTool != null && onlineTool.isEmpty()) onlineTool = null;
        }
    }

    record EndTimeRequest(Instant endedAt) {}

    record AttendRequest(String code) {}

    record AttendanceResponse(long userId, String name, Instant attendedAt) {}

    /** attendanceCode 는 튜터에게만, 진행 중일 때만 있다. */
    record SessionResponse(
            long id, long teamId, int number, SessionStatus status, SessionMode mode, @Nullable Place place, @Nullable String onlineTool,
            Instant startedAt, @Nullable Instant endedAt, @Nullable Integer durationMinutes,
            @JsonInclude(JsonInclude.Include.NON_NULL) String attendanceCode,
            List<AttendanceResponse> attendances, List<EvidenceResponse> evidences, ReportStatus weeklyReportStatus) {}

    private SessionDtos() {}
}
