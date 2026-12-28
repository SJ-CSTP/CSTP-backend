package com.sjcstp.tutoring.session;

import com.sjcstp.tutoring.common.LoginUser;
import com.sjcstp.tutoring.session.SessionDtos.AttendRequest;
import com.sjcstp.tutoring.session.SessionDtos.EndTimeRequest;
import com.sjcstp.tutoring.session.SessionDtos.PlaceRequest;
import com.sjcstp.tutoring.session.SessionDtos.SessionResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class SessionController {
    private final SessionService sessions;
    private final SessionDeleter deleter;

    @GetMapping("/teams/{teamId}/sessions")
    List<SessionResponse> list(@LoginUser long userId, @PathVariable long teamId) {
        return sessions.list(teamId, userId);
    }

    @PostMapping("/teams/{teamId}/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    SessionResponse start(@LoginUser long userId, @PathVariable long teamId, @Valid @RequestBody PlaceRequest request) {
        return sessions.start(teamId, request, userId);
    }

    @GetMapping("/sessions/{sessionId}")
    SessionResponse get(@LoginUser long userId, @PathVariable long sessionId) {
        return sessions.get(sessionId, userId);
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@LoginUser long userId, @PathVariable long sessionId) {
        deleter.delete(sessionId, userId);
    }

    @PostMapping("/sessions/{sessionId}/end")
    SessionResponse end(@LoginUser long userId, @PathVariable long sessionId) {
        return sessions.end(sessionId, userId);
    }

    @PatchMapping("/sessions/{sessionId}/place")
    SessionResponse changePlace(@LoginUser long userId, @PathVariable long sessionId, @Valid @RequestBody PlaceRequest request) {
        return sessions.changePlace(sessionId, request, userId);
    }

    @PatchMapping("/sessions/{sessionId}/end-time")
    SessionResponse changeEndTime(@LoginUser long userId, @PathVariable long sessionId, @RequestBody EndTimeRequest request) {
        return sessions.changeEndTime(sessionId, request.endedAt(), userId);
    }

    @PostMapping("/sessions/{sessionId}/attendance")
    SessionResponse attend(@LoginUser long userId, @PathVariable long sessionId, @RequestBody AttendRequest request) {
        return sessions.attend(sessionId, request.code(), userId);
    }

    @PutMapping("/sessions/{sessionId}/attendances/{targetId}")
    SessionResponse addAttendance(@LoginUser long userId, @PathVariable long sessionId, @PathVariable long targetId) {
        return sessions.addAttendance(sessionId, targetId, userId);
    }

    @DeleteMapping("/sessions/{sessionId}/attendances/{targetId}")
    SessionResponse removeAttendance(@LoginUser long userId, @PathVariable long sessionId, @PathVariable long targetId) {
        return sessions.removeAttendance(sessionId, targetId, userId);
    }
}
