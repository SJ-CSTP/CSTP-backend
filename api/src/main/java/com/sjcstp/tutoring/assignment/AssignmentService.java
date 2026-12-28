package com.sjcstp.tutoring.assignment;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;

import com.sjcstp.tutoring.assignment.AssignmentDtos.AssignmentResponse;
import com.sjcstp.tutoring.assignment.AssignmentDtos.CreateAssignmentRequest;
import com.sjcstp.tutoring.assignment.AssignmentDtos.SubmissionSummary;
import com.sjcstp.tutoring.assignment.AssignmentDtos.TestCaseResponse;
import com.sjcstp.tutoring.assignment.SubmissionRepository.SubmitterCount;
import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.session.Session;
import com.sjcstp.tutoring.session.SessionRepository;
import com.sjcstp.tutoring.team.TeamAccess;
import com.sjcstp.tutoring.team.TeamRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AssignmentService {
    /** 채점 요청 하나가 큐와 워커의 메모리를 너무 쓰지 않게 막는다. */
    private static final int MAX_CASE_BYTES = 64 * 1024;
    private static final int MAX_TOTAL_BYTES = 1024 * 1024;
    private static final int DEFAULT_TIME_LIMIT_MS = 1000;
    private static final int DEFAULT_MEMORY_LIMIT_MB = 128;

    private final AssignmentRepository assignments;
    private final TestCaseRepository testCases;
    private final SubmissionRepository submissions;
    private final SessionRepository sessions;
    private final TeamRepository teams;
    private final TeamAccess teamAccess;
    private final AssignmentAccess access;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AssignmentResponse> list(long teamId, long userId) {
        var tutor = teamAccess.requireMember(teamId, userId).isTutor();
        return views(assignments.findByTeamIdOrderByCreatedAtDescIdDesc(teamId), tutor, userId);
    }

    @Transactional(readOnly = true)
    public AssignmentResponse get(long assignmentId, long userId) {
        var viewed = access.asMember(assignmentId, userId);
        return views(List.of(viewed.assignment()), viewed.tutor(), userId).getFirst();
    }

    @Transactional
    public AssignmentResponse create(long teamId, CreateAssignmentRequest request, long userId) {
        teamAccess.requireTutor(teamId, userId);
        // 연결할 회차가 그 사이에 지워지지 않게
        teams.findByIdForUpdate(teamId);
        if (request.sessionId() != null) {
            sessions.findById(request.sessionId()).filter(s -> s.getTeamId() == teamId)
                    .orElseThrow(() -> ApiException.validation("이 팀의 회차가 아닙니다."));
        }
        var isCode = request.type() == AssignmentType.CODE;
        if (isCode) requireLimits(request);
        var a = assignments.save(new Assignment(teamId, request.sessionId(), request.title(), request.description(),
                request.type(), request.dueAt(), request.maxScore(),
                isCode ? request.timeLimitMs() : DEFAULT_TIME_LIMIT_MS,
                isCode ? request.memoryLimitMb() : DEFAULT_MEMORY_LIMIT_MB, clock.instant()));
        if (isCode) {
            var cases = request.testCases();
            testCases.saveAll(IntStream.range(0, cases.size()).mapToObj(i -> new TestCase(
                    a.getId(), i, cases.get(i).input(), cases.get(i).expectedOutput(), cases.get(i).hidden())).toList());
        }
        return views(List.of(a), true, userId).getFirst();
    }

    private static void requireLimits(CreateAssignmentRequest r) {
        var ok = r.testCases() != null && between(r.testCases().size(), 1, 20)
                && between(r.timeLimitMs(), 100, 10_000) && between(r.memoryLimitMb(), 16, 512);
        if (!ok) throw ApiException.validation("테스트케이스는 1~20개, 시간 제한은 100~10000ms, 메모리 제한은 16~512MB 여야 합니다.");
        var sizes = r.testCases().stream().flatMap(t -> Stream.of(t.input(), t.expectedOutput()))
                .mapToInt(s -> s.getBytes(StandardCharsets.UTF_8).length).toArray();
        if (IntStream.of(sizes).anyMatch(n -> n > MAX_CASE_BYTES)) throw ApiException.validation("테스트케이스의 입력과 기대 출력은 각각 64KB 까지입니다.");
        if (IntStream.of(sizes).sum() > MAX_TOTAL_BYTES) throw ApiException.validation("한 과제의 테스트케이스는 모두 더해 1MB 까지입니다.");
    }

    private static boolean between(Integer n, int min, int max) {
        return n != null && n >= min && n <= max;
    }

    private List<AssignmentResponse> views(List<Assignment> list, boolean tutor, long userId) {
        if (list.isEmpty()) return List.of();
        var ids = list.stream().map(Assignment::getId).toList();
        var cases = testCases.findByAssignmentIdInOrderByPosition(ids).stream()
                .filter(t -> tutor || !t.isHidden()).collect(groupingBy(TestCase::getAssignmentId));
        var numbers = sessions.findAllById(list.stream().map(Assignment::getSessionId).filter(Objects::nonNull).toList()).stream()
                .collect(toMap(Session::getId, Session::getNumber));
        Map<Long, Submission> mine = tutor ? Map.of() : submissions.findAllById(submissions.findLatestIds(ids, userId)).stream()
                .collect(toMap(Submission::getAssignmentId, s -> s));
        Map<Long, Integer> counts = !tutor ? Map.of() : submissions.countSubmitters(ids).stream()
                .collect(toMap(SubmitterCount::getAssignmentId, SubmitterCount::getCount));
        return list.stream().map(a -> new AssignmentResponse(
                a.getId(), a.getTeamId(), a.getSessionId(), a.getSessionId() == null ? null : numbers.get(a.getSessionId()),
                a.getTitle(), a.getDescription(), a.getType(), a.getDueAt(), a.getMaxScore(), a.getTimeLimitMs(), a.getMemoryLimitMb(),
                cases.getOrDefault(a.getId(), List.of()).stream().map(TestCaseResponse::from).toList(), a.getCreatedAt(),
                mine.containsKey(a.getId()) ? SubmissionSummary.from(mine.get(a.getId())) : null,
                tutor ? counts.getOrDefault(a.getId(), 0) : null)).toList();
    }
}
