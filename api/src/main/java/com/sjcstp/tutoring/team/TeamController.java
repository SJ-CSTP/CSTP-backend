package com.sjcstp.tutoring.team;

import com.sjcstp.tutoring.common.LoginUser;
import com.sjcstp.tutoring.team.TeamDtos.CenterNumberRequest;
import com.sjcstp.tutoring.team.TeamDtos.CreateTeamRequest;
import com.sjcstp.tutoring.team.TeamDtos.JoinRequest;
import com.sjcstp.tutoring.team.TeamDtos.TeamResponse;
import com.sjcstp.tutoring.team.TeamDtos.TrackRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teams")
@RequiredArgsConstructor
class TeamController {
    private final TeamService teams;

    @GetMapping
    List<TeamResponse> list(@LoginUser long userId) {
        return teams.list(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TeamResponse create(@LoginUser long userId, @Valid @RequestBody CreateTeamRequest request) {
        return teams.create(request, userId);
    }

    @PostMapping("/join")
    TeamResponse join(@LoginUser long userId, @Valid @RequestBody JoinRequest request) {
        return teams.join(request.inviteCode(), userId);
    }

    @GetMapping("/{teamId}")
    TeamResponse get(@LoginUser long userId, @PathVariable long teamId) {
        return teams.get(teamId, userId);
    }

    /** action: approve, reject */
    @PostMapping("/{teamId}/members/{membershipId}/{action}")
    TeamResponse decide(@LoginUser long userId, @PathVariable long teamId, @PathVariable long membershipId, @PathVariable String action) {
        return teams.decide(teamId, membershipId, action, userId);
    }

    @PatchMapping("/{teamId}/track")
    TeamResponse changeTrack(@LoginUser long userId, @PathVariable long teamId, @Valid @RequestBody TrackRequest request) {
        return teams.changeTrack(teamId, request.track(), userId);
    }

    @PatchMapping("/{teamId}/center-number")
    TeamResponse changeCenterNumber(@LoginUser long userId, @PathVariable long teamId, @RequestBody CenterNumberRequest request) {
        return teams.changeCenterNumber(teamId, request.centerTeamNumber(), userId);
    }

    @PostMapping("/{teamId}/invite-code")
    TeamResponse renewInviteCode(@LoginUser long userId, @PathVariable long teamId) {
        return teams.renewInviteCode(teamId, userId);
    }
}
