package com.sjcstp.tutoring.reporting;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.evidence.EvidenceKind;
import com.sjcstp.tutoring.evidence.EvidenceRepository;
import com.sjcstp.tutoring.program.ProgramType;
import com.sjcstp.tutoring.report.DocxReportGenerator;
import com.sjcstp.tutoring.report.EssayData;
import com.sjcstp.tutoring.report.Person;
import com.sjcstp.tutoring.report.ReportGenerator;
import com.sjcstp.tutoring.report.ReportProgram;
import com.sjcstp.tutoring.report.ResultReportData;
import com.sjcstp.tutoring.report.WeeklyReportData;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.session.SessionMode;
import com.sjcstp.tutoring.session.SessionRepository;
import com.sjcstp.tutoring.storage.StorageService;
import com.sjcstp.tutoring.team.TeamAccess;
import com.sjcstp.tutoring.team.TeamRepository;
import com.sjcstp.tutoring.user.User;
import com.sjcstp.tutoring.user.UserRepository;
import java.time.Clock;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 화면에 보이는 것과 같은 데이터로 센터 양식(docx)을 만든다. */
@Service
@RequiredArgsConstructor
class ReportDocxService {
    record Document(String fileName, byte[] body) {}

    private final WeeklyReportService weekly;
    private final ResultReportService results;
    private final EvidenceRepository evidences;
    private final SessionRepository sessions;
    private final TeamAccess access;
    private final TeamRepository teams;
    private final UserRepository users;
    private final StorageService storage;
    private final Clock clock;
    private final ReportGenerator generator = new DocxReportGenerator();

    Document weekly(long sessionId, long userId) {
        var loaded = weekly.loadForDocument(sessionId, userId);
        var r = loaded.view();
        var people = loaded.participants().stream().map(ReportDocxService::person).toList();
        var body = generator.weekly(new WeeklyReportData(
                program(r.program()), r.teamName(), people.getFirst(), people, r.sessionNumber(), r.startedAt(), r.endedAt(), r.durationMinutes(),
                r.mode() == SessionMode.ONLINE,
                r.place() == null ? null : (r.place().building() + " " + r.place().detail()).trim(), r.onlineTool(),
                r.learningMethod(), r.textbook(), r.topic(), r.content(), r.achievements(), r.suggestions(), r.tutorEvaluation(),
                r.tuteeEvaluations().stream().map(e -> new WeeklyReportData.TuteeEvaluation(e.name(), e.text())).toList(), r.nextPlan(),
                photo(sessionId, EvidenceKind.GROUP), photo(sessionId, EvidenceKind.CONTENT)));
        return new Document(ReportFileName.weekly(r.program(), r.teamNumber(), r.teamName(), r.sessionNumber(), r.date()), body);
    }

    Document result(long teamId, long userId) {
        var loaded = results.load(teamId, userId);
        var r = loaded.view();
        var body = generator.result(new ResultReportData(
                program(r.program()), r.teamName(), r.subject(), person(loaded.tutor()),
                IntStream.range(0, r.tutees().size()).mapToObj(i -> new ResultReportData.Tutee(
                        person(loaded.tutees().get(i)), r.tutees().get(i).absences())).toList(),
                r.periodStart(), r.periodEnd(), r.totalSessions(), r.totalMinutes(),
                IntStream.range(0, r.rows().size()).mapToObj(i -> {
                    var row = r.rows().get(i);
                    var s = loaded.sessions().get(i);
                    return new ResultReportData.Row(row.sessionNumber(), row.startedAt(), row.endedAt(), s.isOnline(),
                            ResultReportService.offlinePlace(s), s.getOnlineTool(), row.learningMethod(), row.topic());
                }).toList()));
        return new Document(ReportFileName.result(r.program(), r.teamName(), r.periodEnd() == null ? clock.instant() : r.periodEnd()), body);
    }

    Document essay(long teamId, long userId) {
        var member = access.requireMember(teamId, userId);
        var team = teams.findById(teamId).orElseThrow();
        if (team.getProgram() != ProgramType.FRESHMAN_SW) {
            throw ApiException.badRequest("ESSAY_NOT_SUPPORTED", "소감문은 신입생SW역량 팀에만 있습니다.");
        }
        if (member.isTutor()) throw ApiException.badRequest("NOT_TUTEE", "소감문은 튜티 본인만 받을 수 있습니다.");
        var user = users.findById(userId).orElseThrow();
        // 목록은 최근 회차부터다
        var date = sessions.findByTeamIdOrderByNumberDesc(teamId).stream().filter(Session::isEnded).findFirst()
                .map(Session::getStartedAt).orElseGet(clock::instant);
        var body = generator.essay(new EssayData(ReportFileName.semester(date), team.getName(), person(user)));
        return new Document(ReportFileName.essay(team.getName(), user.getName(), date), body);
    }

    /** 사진이 저장소에서 지워졌어도 나머지로 보고서를 만든다. */
    private byte[] photo(long sessionId, EvidenceKind kind) {
        return evidences.findBySessionIdAndKind(sessionId, kind).flatMap(e -> storage.find(e.getObjectKey())).orElse(null);
    }

    private static Person person(User u) {
        return new Person(u.getName(), u.getStudentId(), u.getDepartment(), u.getGrade());
    }

    private static ReportProgram program(ProgramType program) {
        return ReportProgram.valueOf(program.name());
    }
}
