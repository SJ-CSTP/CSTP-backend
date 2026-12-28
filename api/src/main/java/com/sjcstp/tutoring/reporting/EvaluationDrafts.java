package com.sjcstp.tutoring.reporting;

import static com.sjcstp.tutoring.reporting.ReportDtos.MAX_EVALUATION;
import static java.util.stream.Collectors.toMap;

import com.sjcstp.tutoring.assignment.Assignment;
import com.sjcstp.tutoring.assignment.AssignmentRepository;
import com.sjcstp.tutoring.assignment.AssignmentType;
import com.sjcstp.tutoring.assignment.Submission;
import com.sjcstp.tutoring.assignment.SubmissionRepository;
import com.sjcstp.tutoring.assignment.SubmissionResultRepository;
import com.sjcstp.tutoring.assignment.SubmissionResultRepository.PassCount;
import com.sjcstp.tutoring.common.InputText;
import com.sjcstp.tutoring.reporting.ReportDtos.EvaluationSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 회차에 연결된 과제의 최신 제출로 튜티별 활동평가 초안을 만든다. */
@Component
@RequiredArgsConstructor
class EvaluationDrafts {
    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final SubmissionResultRepository results;

    /** 튜티 ID → 과제별 근거 */
    Map<Long, List<EvaluationSource>> sources(long sessionId, List<Long> userIds) {
        var linked = assignments.findBySessionIdOrderById(sessionId);
        var latest = linked.isEmpty() ? List.<Submission>of()
                : submissions.findAllWithUser(submissions.findLatestIds(linked.stream().map(Assignment::getId).toList(), null));
        var passed = results.countPassed(latest.stream().map(Submission::getId).toList()).stream()
                .collect(toMap(PassCount::getSubmissionId, c -> c));
        var found = latest.stream().collect(toMap(s -> new Key(s.getAssignmentId(), s.getUser().getId()), s -> s));
        var sources = new HashMap<Long, List<EvaluationSource>>();
        for (var userId : userIds) {
            sources.put(userId, linked.stream().map(a -> source(a, found.get(new Key(a.getId(), userId)), passed)).toList());
        }
        return sources;
    }

    private record Key(long assignmentId, long userId) {}

    private static EvaluationSource source(Assignment a, Submission s, Map<Long, PassCount> passed) {
        var count = s == null || a.getType() != AssignmentType.CODE ? null : passed.get(s.getId());
        return new EvaluationSource(a.getId(), a.getTitle(), a.getType(), s != null,
                s == null ? null : s.getScore(), a.getMaxScore(), s == null ? null : s.getComment(),
                count == null ? null : count.getPassed(), count == null ? null : count.getTotal());
    }

    /**
     * 예: 두 수의 합: 8/10점, 테스트 5개 중 4개 통과. 코멘트
     * 그대로 저장할 수 있게 길이를 맞추고, 저장할 때와 같은 방법으로 정리한다.
     */
    static String text(List<EvaluationSource> sources) {
        var text = sources.stream().map(EvaluationDrafts::line).collect(Collectors.joining("\n"));
        if (text.length() > MAX_EVALUATION) {
            var splitsEmoji = Character.isHighSurrogate(text.charAt(MAX_EVALUATION - 1));
            text = text.substring(0, splitsEmoji ? MAX_EVALUATION - 1 : MAX_EVALUATION);
        }
        return InputText.clean(text);
    }

    private static String line(EvaluationSource s) {
        if (!s.submitted()) return s.title() + ": 미제출";
        var parts = new ArrayList<String>();
        parts.add(s.score() == null ? "채점 전" : s.score() + "/" + s.maxScore() + "점");
        if (s.total() != null) parts.add("테스트 %d개 중 %d개 통과".formatted(s.total(), s.passed()));
        return s.title() + ": " + String.join(", ", parts) + (s.comment() == null || s.comment().isBlank() ? "" : ". " + s.comment());
    }
}
