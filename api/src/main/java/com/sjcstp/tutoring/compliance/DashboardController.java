package com.sjcstp.tutoring.compliance;

import com.sjcstp.tutoring.common.LoginUser;
import com.sjcstp.tutoring.program.ChecklistKey;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teams/{teamId}")
@RequiredArgsConstructor
class DashboardController {
    record ChecklistRequest(@NotNull(message = "완료 여부를 보내 주세요.") Boolean done) {}

    private final DashboardService dashboards;

    @GetMapping("/dashboard")
    DashboardResponse get(@LoginUser long userId, @PathVariable long teamId) {
        return dashboards.get(teamId, userId);
    }

    @PutMapping("/checklist/{key}")
    DashboardResponse check(@LoginUser long userId, @PathVariable long teamId, @PathVariable ChecklistKey key,
            @Valid @RequestBody ChecklistRequest request) {
        return dashboards.check(teamId, key, request.done(), userId);
    }
}
