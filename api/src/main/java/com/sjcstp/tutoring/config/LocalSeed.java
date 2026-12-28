package com.sjcstp.tutoring.config;

import com.sjcstp.tutoring.program.ProgramService;
import com.sjcstp.tutoring.program.ProgramType;
import com.sjcstp.tutoring.program.TrackType;
import com.sjcstp.tutoring.team.Membership;
import com.sjcstp.tutoring.team.MembershipRepository;
import com.sjcstp.tutoring.team.Team;
import com.sjcstp.tutoring.team.TeamRepository;
import com.sjcstp.tutoring.team.TeamTrackChange;
import com.sjcstp.tutoring.team.TeamTrackChangeRepository;
import com.sjcstp.tutoring.user.User;
import com.sjcstp.tutoring.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 화면의 목 데이터(mocks/db.ts)와 같은 계정과 팀. 비어 있는 로컬 DB 에만 넣는다. */
@Component
@Profile("local")
@RequiredArgsConstructor
public class LocalSeed implements ApplicationRunner {
    private final UserRepository users;
    private final TeamRepository teams;
    private final MembershipRepository memberships;
    private final TeamTrackChangeRepository trackChanges;
    private final ProgramService programs;
    private final PasswordEncoder passwords;
    private final Clock clock;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        var created = clock.instant().minus(Duration.ofDays(30));
        var hash = passwords.encode("password");
        var seeded = users.saveAll(List.of(
                new User("tutor", hash, "김튜터", "23000001", "컴퓨터공학과", 4, created),
                new User("tutee1", hash, "박튜티", "26000001", "컴퓨터공학과", 1, created),
                new User("tutee2", hash, "최튜티", "26000002", "소프트웨어학과", 1, created),
                new User("tutee3", hash, "정튜티", "26000003", "정보보호학과", null, created)));
        var team = teams.save(new Team(programs.currentSemester().getId(), ProgramType.FRESHMAN_SW,
                "C언어 기초 튜터링", "C프로그래밍", TrackType.CORE, "C0DE24", 12, created));
        trackChanges.save(new TeamTrackChange(team.getId(), null, TrackType.CORE, created));
        memberships.save(Membership.tutor(team.getId(), seeded.get(0), created));
        for (var tutee : seeded.subList(1, 3)) {
            var m = Membership.request(team.getId(), tutee, created);
            m.approve(created);
            memberships.save(m);
        }
        memberships.save(Membership.request(team.getId(), seeded.get(3), created));
    }
}
