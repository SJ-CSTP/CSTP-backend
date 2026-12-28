package com.sjcstp.tutoring.reporting;

import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.common.InputText;
import com.sjcstp.tutoring.evidence.EvidenceKind;
import com.sjcstp.tutoring.evidence.EvidenceResponse;
import com.sjcstp.tutoring.evidence.EvidenceViews;
import com.sjcstp.tutoring.program.ProgramRepository;
import com.sjcstp.tutoring.reporting.ReportDtos.EvaluationInput;
import com.sjcstp.tutoring.reporting.ReportDtos.EvaluationResponse;
import com.sjcstp.tutoring.reporting.ReportDtos.Participant;
import com.sjcstp.tutoring.reporting.ReportDtos.WeeklyReportRequest;
import com.sjcstp.tutoring.reporting.ReportDtos.WeeklyReportResponse;
import com.sjcstp.tutoring.session.AttendanceRepository;
import com.sjcstp.tutoring.session.Participation;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.session.SessionAccess;
import com.sjcstp.tutoring.team.Membership;
import com.sjcstp.tutoring.team.MembershipRepository;
import com.sjcstp.tutoring.team.Team;
import com.sjcstp.tutoring.team.TeamRepository;
import com.sjcstp.tutoring.user.User;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class WeeklyReportService {
    private static final TypeReference<List<EvaluationResponse>> EVALUATIONS = new TypeReference<>() {};

    private final SessionAccess access;
    private final WeeklyReportRepository reports;
    private final TuteeEvaluationRepository evaluations;
    private final EvaluationDrafts drafts;
    private final AttendanceRepository attendances;
    private final EvidenceViews evidences;
    private final MembershipRepository memberships;
    private final TeamRepository teams;
    private final ProgramRepository programs;
    private final JsonMapper mapper;
    private final Clock clock;

    /**
     * 보고서와 문서에 필요한 사람 정보.
     *
     * @param participants 튜터를 맨 앞에 둔 참석자
     * @param absentees 참여 대상 중 출석하지 않은 튜티
     * @param evaluated 활동평가를 쓰는 튜티(위 두 목록의 튜티)
     */
    private record People(User tutor, List<User> participants, List<User> absentees, List<User> evaluated) {}

    record Loaded(WeeklyReportResponse view, List<User> participants) {}

    @Transactional(readOnly = true)
    public WeeklyReportResponse get(long sessionId, long userId) {
        var session = requireEnded(access.asMember(sessionId, userId));
        var people = people(session);
        var tutor = people.tutor().getId() == userId;
        // 활동평가의 문장, 점수, 코멘트는 튜터와 본인만 본다
        return view(session, people, e -> tutor || e.userId() == userId);
    }

    /** 문서에 넣을 전체 내용. 활동평가가 들어가는 양식은 튜터만 받는다. */
    @Transactional(readOnly = true)
    public Loaded loadForDocument(long sessionId, long userId) {
        var session = access.asMember(sessionId, userId);
        if (requiresEvaluation(team(session))) access.asTutor(sessionId, userId);
        requireEnded(session);
        var people = people(session);
        return new Loaded(view(session, people), people.participants());
    }

    @Transactional
    public WeeklyReportResponse save(long sessionId, WeeklyReportRequest request, long userId) {
        var session = requireEnded(access.lockEditable(sessionId, userId));
        var people = people(session);
        var report = reports.findBySessionId(sessionId).orElseGet(() -> new WeeklyReport(sessionId));
        report.setLearningMethod(orEmpty(request.learningMethod()));
        report.setTextbook(orEmpty(request.textbook()));
        report.setTopic(orEmpty(request.topic()));
        report.setContent(orEmpty(request.content()));
        report.setAchievements(orEmpty(request.achievements()));
        report.setSuggestions(orEmpty(request.suggestions()));
        if (request.nextPlan() != null) report.setNextPlan(request.nextPlan());
        if (request.tutorEvaluation() != null) report.setTutorEvaluation(request.tutorEvaluation());
        report.setUpdatedAt(clock.instant());
        reports.save(report);
        if (request.tuteeEvaluations() != null && requiresEvaluation(team(session))) saveEvaluations(session, people, request.tuteeEvaluations());
        return view(session, people);
    }

    /** 비었거나 초안과 같은 문장은 저장하지 않는다. 그래야 나중에 채점하면 초안도 따라 바뀐다. */
    private void saveEvaluations(Session session, People people, List<EvaluationInput> inputs) {
        var ids = people.evaluated().stream().map(User::getId).toList();
        var sources = drafts.sources(session.getId(), ids);
        var saved = evaluations.findBySessionId(session.getId()).stream().collect(toMap(TuteeEvaluation::getUserId, e -> e));
        // 같은 사람이 두 번 오면 뒤의 것을 쓴다
        for (var input : inputs.stream().collect(toMap(EvaluationInput::userId, i -> i, (first, last) -> last)).values()) {
            if (!ids.contains(input.userId())) throw ApiException.validation("이 회차의 튜티가 아닌 사람의 활동평가가 있습니다.");
            var text = InputText.clean(input.text());
            var existing = saved.get(input.userId());
            if (text.isEmpty() || text.equals(EvaluationDrafts.text(sources.get(input.userId())))) {
                if (existing != null) evaluations.delete(existing);
                saved.remove(input.userId());
            } else {
                var e = existing == null ? new TuteeEvaluation(session.getId(), input.userId()) : existing;
                saved.put(input.userId(), evaluations.save(e.write(text, clock.instant())));
            }
        }
        evaluations.flush();
    }

    /** 이미 제출했으면 그대로 돌려준다. 활동평가는 이때의 문장으로 굳는다. */
    @Transactional
    public WeeklyReportResponse submit(long sessionId, long userId) {
        var session = requireEnded(access.lockAsTutor(sessionId, userId));
        var people = people(session);
        var report = reports.findBySessionId(sessionId).orElse(null);
        if (report != null && report.isSubmitted()) return view(session, people);

        var kinds = photos(sessionId).stream().map(EvidenceResponse::kind).collect(toSet());
        if (!kinds.containsAll(Set.of(EvidenceKind.values()))) {
            throw ApiException.badRequest("EVIDENCE_REQUIRED", "단체사진과 학습 내용 사진이 모두 있어야 완료할 수 있습니다.");
        }
        if (report == null || report.getTopic().isEmpty() || InputText.clean(report.getContent()).isEmpty()) {
            throw ApiException.badRequest("REPORT_INCOMPLETE", "주제와 내용을 입력하고 저장해 주세요.");
        }
        if (requiresEvaluation(team(session))) report.setSubmittedEvaluations(mapper.writeValueAsString(currentEvaluations(session, people)));
        report.setStatus(ReportStatus.SUBMITTED);
        report.setSubmittedAt(clock.instant());
        report.setUpdatedAt(clock.instant());
        return view(session, people);
    }

    @Transactional
    public WeeklyReportResponse reopen(long sessionId, long userId) {
        var session = access.lockAsTutor(sessionId, userId);
        var report = reports.findBySessionId(sessionId).filter(WeeklyReport::isSubmitted)
                .orElseThrow(() -> ApiException.conflict("REPORT_NOT_SUBMITTED", "제출한 보고서만 다시 수정할 수 있습니다."));
        report.setStatus(ReportStatus.DRAFT);
        report.setSubmittedAt(null);
        report.setSubmittedEvaluations(null);
        report.setUpdatedAt(clock.instant());
        return view(session, people(session));
    }

    private WeeklyReportResponse view(Session s, People people) {
        return view(s, people, e -> true);
    }

    private WeeklyReportResponse view(Session s, People people, Predicate<EvaluationResponse> visible) {
        var team = team(s);
        var report = reports.findBySessionId(s.getId()).orElse(null);
        var w = report == null ? new WeeklyReport(s.getId()) : report;
        List<EvaluationResponse> evaluated = !requiresEvaluation(team) ? List.of()
                : w.getSubmittedEvaluations() != null ? mapper.readValue(w.getSubmittedEvaluations(), EVALUATIONS)
                : currentEvaluations(s, people);
        return new WeeklyReportResponse(
                s.getId(), team.getId(), team.getProgram(), s.getNumber(), team.getCenterTeamNumber(), team.getName(), people.tutor().getName(),
                s.getStartedAt(), s.getStartedAt(), s.getEndedAt(), s.getDurationMinutes(), s.getMode(), s.place(), s.getOnlineTool(),
                people.participants().stream().map(User::getName).toList(),
                people.participants().stream().map(u -> new Participant(u.getName(), u.getDepartment())).toList(),
                people.absentees().stream().map(User::getName).toList(), photos(s.getId()),
                w.getLearningMethod(), w.getTextbook(), w.getTopic(), w.getContent(), w.getAchievements(), w.getSuggestions(),
                w.getNextPlan(), w.getTutorEvaluation(), evaluated.stream().filter(visible).toList(), w.getStatus(),
                w.getUpdatedAt() == null ? s.getEndedAt() : w.getUpdatedAt());
    }

    private List<EvaluationResponse> currentEvaluations(Session session, People people) {
        var sources = drafts.sources(session.getId(), people.evaluated().stream().map(User::getId).toList());
        var edited = evaluations.findBySessionId(session.getId()).stream().collect(toMap(TuteeEvaluation::getUserId, TuteeEvaluation::getText));
        return people.evaluated().stream().map(u -> new EvaluationResponse(u.getId(), u.getName(), sources.get(u.getId()),
                edited.getOrDefault(u.getId(), EvaluationDrafts.text(sources.get(u.getId()))), edited.containsKey(u.getId()))).toList();
    }

    private People people(Session session) {
        var attended = attendances.findBySessionIdInOrderById(List.of(session.getId())).stream().map(a -> a.getUser().getId()).collect(toSet());
        var members = memberships.findByTeamIdInOrderById(List.of(session.getTeamId()));
        var tutor = members.stream().filter(Membership::isTutor).findFirst().orElseThrow().getUser();
        var p = Participation.of(session, members, attended);
        var present = p.present().stream().map(Membership::getUser).toList();
        var absent = p.absent().stream().map(Membership::getUser).toList();
        var targets = members.stream().map(Membership::getUser).filter(u -> present.contains(u) || absent.contains(u)).toList();
        return new People(tutor, Stream.concat(Stream.of(tutor), present.stream()).toList(), absent, targets);
    }

    private List<EvidenceResponse> photos(long sessionId) {
        return evidences.bySession(List.of(sessionId)).getOrDefault(sessionId, List.of());
    }

    private Team team(Session session) {
        return teams.findById(session.getTeamId()).orElseThrow();
    }

    private boolean requiresEvaluation(Team team) {
        return programs.findBySemesterIdAndProgram(team.getSemesterId(), team.getProgram()).orElseThrow().isRequiresTuteeEvaluation();
    }

    private static Session requireEnded(Session session) {
        if (!session.isEnded()) throw ApiException.conflict("SESSION_NOT_ENDED", "회차가 끝난 뒤 보고서가 만들어집니다.");
        return session;
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }
}
