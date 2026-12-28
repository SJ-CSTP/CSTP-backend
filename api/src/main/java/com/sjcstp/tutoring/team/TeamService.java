package com.sjcstp.tutoring.team;

import static java.util.stream.Collectors.groupingBy;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.program.ProgramService;
import com.sjcstp.tutoring.program.TrackType;
import com.sjcstp.tutoring.team.TeamDtos.CreateTeamRequest;
import com.sjcstp.tutoring.team.TeamDtos.Member;
import com.sjcstp.tutoring.team.TeamDtos.TeamResponse;
import com.sjcstp.tutoring.team.TeamDtos.TrackChange;
import com.sjcstp.tutoring.user.User;
import com.sjcstp.tutoring.user.UserRepository;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
class TeamService {
    // 헷갈리는 I, O, 0, 1 은 뺀다
    private static final String INVITE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int INVITE_LENGTH = 6;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TeamRepository teams;
    private final MembershipRepository memberships;
    private final TeamTrackChangeRepository trackChanges;
    private final UserRepository users;
    private final ProgramService programs;
    private final TeamAccess access;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<TeamResponse> list(long userId) {
        var ids = memberships.findByUserIdAndStatusNot(userId, MembershipStatus.REJECTED).stream().map(Membership::getTeamId).toList();
        return views(teams.findAllById(ids), userId);
    }

    @Transactional(readOnly = true)
    public TeamResponse get(long teamId, long userId) {
        var team = teams.findById(teamId).orElseThrow(TeamService::teamNotFound);
        access.requireMemberOrPending(teamId, userId);
        return view(team, userId);
    }

    public TeamResponse create(CreateTeamRequest request, long userId) {
        var user = findUser(userId);
        var now = clock.instant();
        var team = teams.save(new Team(
                programs.currentSemester().getId(), request.program(), request.name().trim(), request.subject().trim(),
                request.track(), newInviteCode(), teamNumber(request.centerTeamNumber()), now));
        trackChanges.save(new TeamTrackChange(team.getId(), null, request.track(), now));
        memberships.save(Membership.tutor(team.getId(), user, now));
        return view(team, userId);
    }

    /** 팀을 잠그므로 버튼을 두 번 눌러도 두 번째 요청은 ALREADY_JOINED 가 된다. */
    public TeamResponse join(String inviteCode, long userId) {
        var team = teams.findByInviteCodeForUpdate(inviteCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "INVALID_INVITE_CODE", "초대코드를 다시 확인해 주세요."));
        var existing = memberships.findByTeamIdAndUserId(team.getId(), userId);
        if (existing.isPresent()) {
            if (existing.get().getStatus() != MembershipStatus.REJECTED) throw alreadyJoined();
            existing.get().requestAgain();
        } else {
            memberships.save(Membership.request(team.getId(), findUser(userId), clock.instant()));
        }
        return view(team, userId);
    }

    public TeamResponse decide(long teamId, long membershipId, String action, long userId) {
        var team = lockAsTutor(teamId, userId);
        // 튜터 자신은 승인, 거절 대상이 아니다
        var target = memberships.findByIdAndTeamId(membershipId, teamId)
                .filter(m -> !m.isTutor())
                .orElseThrow(() -> ApiException.notFound("참여 요청을 찾을 수 없습니다."));
        switch (action) {
            case "approve" -> target.approve(clock.instant());
            case "reject" -> {
                // 화면은 대기 중인 요청만 거절한다. 승인된 튜티를 빼면 지난 출석과 제출 기록이 어긋난다
                if (target.isApproved()) throw ApiException.conflict("ALREADY_APPROVED", "이미 승인한 팀원은 거절할 수 없습니다.");
                target.reject();
            }
            default -> throw ApiException.badRequest("BAD_REQUEST", "알 수 없는 동작입니다.");
        }
        return view(team, userId);
    }

    public TeamResponse changeTrack(long teamId, TrackType track, long userId) {
        var team = lockAsTutor(teamId, userId);
        if (track != team.getTrack()) {
            trackChanges.save(new TeamTrackChange(teamId, team.getTrack(), track, clock.instant()));
            team.setTrack(track);
        }
        return view(team, userId);
    }

    public TeamResponse changeCenterNumber(long teamId, BigDecimal number, long userId) {
        var team = lockAsTutor(teamId, userId);
        team.setCenterTeamNumber(teamNumber(number));
        return view(team, userId);
    }

    public TeamResponse renewInviteCode(long teamId, long userId) {
        var team = lockAsTutor(teamId, userId);
        team.setInviteCode(newInviteCode());
        return view(team, userId);
    }

    /** 팀을 바꾸는 요청끼리 줄을 세워 승인과 이력이 엇갈리지 않게 한다. */
    private Team lockAsTutor(long teamId, long userId) {
        var team = teams.findByIdForUpdate(teamId).orElseThrow(TeamService::teamNotFound);
        access.requireTutor(teamId, userId);
        return team;
    }

    private TeamResponse view(Team team, long userId) {
        return views(List.of(team), userId).getFirst();
    }

    private List<TeamResponse> views(List<Team> list, long userId) {
        var ids = list.stream().map(Team::getId).toList();
        var members = memberships.findByTeamIdInOrderById(ids).stream().collect(groupingBy(Membership::getTeamId));
        var changes = trackChanges.findByTeamIdInOrderById(ids).stream()
                .collect(groupingBy(TeamTrackChange::getTeamId, Collectors.mapping(TrackChange::from, Collectors.toList())));
        return list.stream().map(team -> {
            var all = members.get(team.getId());
            var mine = all.stream().filter(m -> m.getUser().getId() == userId).findFirst().orElseThrow();
            // 승인되지 않은 멤버와 초대코드는 튜터에게만 보인다
            var visible = all.stream().filter(m -> mine.isTutor() || m.isApproved()).map(Member::from).toList();
            return new TeamResponse(
                    team.getId(), team.getName(), team.getSubject(), team.getProgram(), team.getTrack(),
                    mine.isTutor() ? team.getInviteCode() : null, team.getCenterTeamNumber(),
                    mine.getRole(), mine.getStatus(), visible, changes.get(team.getId()), team.getCreatedAt());
        }).toList();
    }

    private User findUser(long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "로그인이 필요합니다."));
    }

    private String newInviteCode() {
        while (true) {
            var code = RANDOM.ints(INVITE_LENGTH, 0, INVITE_CHARS.length())
                    .mapToObj(i -> String.valueOf(INVITE_CHARS.charAt(i))).collect(Collectors.joining());
            if (!teams.existsByInviteCode(code)) return code;
        }
    }

    private static Integer teamNumber(BigDecimal number) {
        if (number == null) return null;
        try {
            var value = number.intValueExact();
            if (value >= 1) return value;
        } catch (ArithmeticException e) {
            // 정수가 아니거나 너무 큰 값
        }
        throw ApiException.badRequest("INVALID_TEAM_NUMBER", "팀 번호는 1 이상의 정수입니다.");
    }

    private static ApiException teamNotFound() {
        return ApiException.notFound("팀을 찾을 수 없습니다.");
    }

    private static ApiException alreadyJoined() {
        return ApiException.conflict("ALREADY_JOINED", "이미 참여 요청했거나 참여 중인 팀입니다.");
    }
}
