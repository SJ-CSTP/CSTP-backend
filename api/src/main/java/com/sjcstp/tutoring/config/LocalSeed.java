package com.sjcstp.tutoring.config;

import com.sjcstp.tutoring.assignment.Assignment;
import com.sjcstp.tutoring.assignment.AssignmentRepository;
import com.sjcstp.tutoring.assignment.AssignmentType;
import com.sjcstp.tutoring.assignment.Submission;
import com.sjcstp.tutoring.assignment.SubmissionRepository;
import com.sjcstp.tutoring.assignment.TestCase;
import com.sjcstp.tutoring.assignment.TestCaseRepository;
import com.sjcstp.tutoring.assignment.Verdict;
import com.sjcstp.tutoring.compliance.TeamChecklistItem;
import com.sjcstp.tutoring.compliance.TeamChecklistRepository;
import com.sjcstp.tutoring.place.FavoritePlace;
import com.sjcstp.tutoring.place.FavoritePlaceRepository;
import com.sjcstp.tutoring.program.ChecklistKey;
import com.sjcstp.tutoring.program.ProgramService;
import com.sjcstp.tutoring.program.ProgramType;
import com.sjcstp.tutoring.program.TrackType;
import com.sjcstp.tutoring.reporting.ReportStatus;
import com.sjcstp.tutoring.reporting.WeeklyReport;
import com.sjcstp.tutoring.reporting.WeeklyReportRepository;
import com.sjcstp.tutoring.session.Attendance;
import com.sjcstp.tutoring.session.AttendanceRepository;
import com.sjcstp.tutoring.session.Place;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.session.SessionMode;
import com.sjcstp.tutoring.session.SessionRepository;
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
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 화면의 목 데이터(mocks/db.ts)와 같은 계정, 팀, 회차, 과제. 비어 있는 로컬 DB 에만 넣는다. */
@Component
@Profile("local")
@RequiredArgsConstructor
public class LocalSeed implements ApplicationRunner {
    private static final List<String> TOPICS = List.of("변수와 자료형", "조건문과 반복문", "배열과 문자열", "함수와 재귀");

    private final UserRepository users;
    private final TeamRepository teams;
    private final MembershipRepository memberships;
    private final TeamTrackChangeRepository trackChanges;
    private final TeamChecklistRepository checklist;
    private final SessionRepository sessions;
    private final AttendanceRepository attendances;
    private final WeeklyReportRepository reports;
    private final AssignmentRepository assignments;
    private final TestCaseRepository testCases;
    private final SubmissionRepository submissions;
    private final FavoritePlaceRepository places;
    private final ProgramService programs;
    private final PasswordEncoder passwords;
    private final Clock clock;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        var now = clock.instant();
        var created = daysAgo(now, 30);
        var hash = passwords.encode("password");
        var tutor = users.save(new User("tutor", hash, "김튜터", "23000001", "컴퓨터공학과", 4, created));
        var tutee1 = users.save(new User("tutee1", hash, "박튜티", "26000001", "컴퓨터공학과", 1, created));
        var tutee2 = users.save(new User("tutee2", hash, "최튜티", "26000002", "소프트웨어학과", 1, created));
        var tutee3 = users.save(new User("tutee3", hash, "정튜티", "26000003", "정보보호학과", null, created));
        places.save(new FavoritePlace(tutor.getId(), "대양AI센터", "5층 스터디룸", created));
        places.save(new FavoritePlace(tutor.getId(), "학술정보원", "3층 그룹스터디실", created));

        var c = team(ProgramType.FRESHMAN_SW, "C언어 기초 튜터링", "C프로그래밍", TrackType.CORE, "C0DE24", 12, created, tutor, tutee1, tutee2);
        memberships.save(Membership.request(c.getId(), tutee3, created));
        var data = team(ProgramType.STUDENT_LEARNING, "자료구조 스터디", "자료구조", TrackType.PLUS, "DATA27", 3, created, tutor, tutee1, tutee2);

        // 2회차는 온라인, 3회차는 90분 미만, 4회차는 한 명 결석에 보고서 작성 전
        var first = session(c, 1, daysAgo(now, 28), 100, new Place("대양AI센터", "5층 스터디룸"), tutee1, tutee2);
        var second = session(c, 2, daysAgo(now, 21), 100, null, tutee1, tutee2);
        var third = session(c, 3, daysAgo(now, 14), 80, new Place("대양AI센터", "7층 스터디룸"), tutee1, tutee2);
        session(c, 4, daysAgo(now, 7), 100, new Place("대양AI센터", "8층 스터디룸"), tutee1);
        for (var s : List.of(first, second, third)) {
            var topic = TOPICS.get(s.getNumber() - 1);
            var w = report(s, "개념 설명 후 문제 풀이", "튜터 자체 교안", topic, topic + " 개념을 정리하고 예제 문제를 함께 풀었다.",
                    "튜티 전원이 예제 문제를 스스로 해결했다.");
            w.setNextPlan(TOPICS.get(s.getNumber()) + " 예제를 풀어 온 뒤 함께 풀이를 비교한다.");
            w.setTutorEvaluation("튜티별로 막히는 지점이 달라 문제 난이도를 나누어 준비했다.");
        }
        var library = new Place("학술정보원", "3층 그룹스터디실");
        report(session(data, 1, daysAgo(now, 10), 120, library, tutee1, tutee2), "연습문제 풀이 공유와 보충 설명", "자료구조 교안 2장", "연결 리스트",
                "삽입과 삭제 과정을 그림으로 그려 보고 코드로 옮겼다.", "포인터 연결 순서를 스스로 설명할 수 있게 되었다.")
                .setSuggestions("스터디룸 예약이 어려워 시간을 늦춰 진행했다.");
        session(data, 2, daysAgo(now, 3), 120, library, tutee1, tutee2);

        var manual = assignments.save(new Assignment(c.getId(), second.getId(), "반복문 손풀이", "교안 3쪽 연습문제 1~3번을 손으로 풀어 사진으로 제출하세요.",
                AssignmentType.MANUAL, daysAgo(now, 18), 10, 1000, 128, daysAgo(now, 21)));
        submissions.save(Submission.ofFiles(manual, tutee1, daysAgo(now, 19))).grade(9, "풀이 과정이 깔끔합니다.");
        submissions.save(Submission.ofFiles(manual, tutee2, daysAgo(now, 17))).grade(7, "2번 조건식을 다시 확인해 보세요.");

        var code = assignments.save(new Assignment(c.getId(), third.getId(), "두 수의 합",
                "정수 A, B 를 입력받아 A+B 를 출력하는 프로그램을 작성하세요.\n\n입력: 첫째 줄에 A 와 B (0 ≤ A, B ≤ 10)\n출력: A+B",
                AssignmentType.CODE, daysAgo(now, -5), 10, 1000, 128, daysAgo(now, 14)));
        testCases.saveAll(List.of(new TestCase(code.getId(), 0, "1 2\n", "3\n", false), new TestCase(code.getId(), 1, "5 5\n", "10\n", false),
                new TestCase(code.getId(), 2, "0 0\n", "0\n", true)));
        // 채점 환경 문제 예시. 채점 서버를 띄우고 "다시 채점"을 누르면 결과가 나온다
        submissions.save(Submission.ofCode(code, tutee2, "C", """
                #include <stdio.h>

                int main(void) {
                    int a, b;
                    scanf("%d %d", &a, &b);
                    printf("%d\\n", a + b);
                    return 0;
                }
                """, daysAgo(now, 1))).finishJudge(Verdict.SYSTEM_ERROR, null, null, daysAgo(now, 1));
    }

    private Team team(ProgramType program, String name, String subject, TrackType track, String code, int number, Instant created,
            User tutor, User... tutees) {
        var team = teams.save(new Team(programs.currentSemester().getId(), program, name, subject, track, code, number, created));
        trackChanges.save(new TeamTrackChange(team.getId(), null, track, created));
        checklist.save(new TeamChecklistItem(team.getId(), ChecklistKey.OT).mark(true, created));
        memberships.save(Membership.tutor(team.getId(), tutor, created));
        for (var tutee : tutees) {
            var m = Membership.request(team.getId(), tutee, created);
            m.approve(created);
            memberships.save(m);
        }
        return team;
    }

    /** 장소가 없으면 온라인(Zoom) 회차 */
    private Session session(Team team, int number, Instant start, int minutes, Place place, User... attendees) {
        var s = new Session(team.getId(), number, "0000", start);
        s.changePlace(place == null ? SessionMode.ONLINE : SessionMode.OFFLINE, place, "Zoom");
        s.endAt(start.plus(Duration.ofMinutes(minutes)));
        sessions.save(s);
        for (var user : attendees) attendances.save(new Attendance(s.getId(), user, start.plus(Duration.ofMinutes(3))));
        return s;
    }

    private WeeklyReport report(Session session, String method, String textbook, String topic, String content, String achievements) {
        var w = new WeeklyReport(session.getId());
        w.setLearningMethod(method);
        w.setTextbook(textbook);
        w.setTopic(topic);
        w.setContent(content);
        w.setAchievements(achievements);
        w.setStatus(ReportStatus.SUBMITTED);
        w.setSubmittedAt(session.getEndedAt());
        w.setUpdatedAt(session.getEndedAt());
        return reports.save(w);
    }

    private static Instant daysAgo(Instant now, int days) {
        return now.minus(Duration.ofDays(days));
    }
}
