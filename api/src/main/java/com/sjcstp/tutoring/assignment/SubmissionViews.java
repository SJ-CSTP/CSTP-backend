package com.sjcstp.tutoring.assignment;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;

import com.sjcstp.tutoring.assignment.AssignmentDtos.FileResponse;
import com.sjcstp.tutoring.assignment.AssignmentDtos.ResultResponse;
import com.sjcstp.tutoring.assignment.AssignmentDtos.SubmissionResponse;
import com.sjcstp.tutoring.storage.StorageService;
import java.util.List;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SubmissionViews {
    private final SubmissionFileRepository files;
    private final SubmissionResultRepository results;
    private final TestCaseRepository testCases;
    private final StorageService storage;

    SubmissionResponse one(Submission submission) {
        return all(submission.getAssignmentId(), List.of(submission)).getFirst();
    }

    /** 같은 과제의 제출들 */
    List<SubmissionResponse> all(long assignmentId, List<Submission> submissions) {
        return all(assignmentId, submissions, submissions);
    }

    /** @param detailed 케이스별 입출력까지 넣을 제출 */
    List<SubmissionResponse> all(long assignmentId, List<Submission> submissions, List<Submission> detailed) {
        var ids = submissions.stream().map(Submission::getId).toList();
        var fileMap = files.findBySubmissionIdInOrderByPosition(ids).stream().collect(groupingBy(SubmissionFile::getSubmissionId));
        var resultMap = results.findBySubmissionIdInOrderById(ids).stream().collect(groupingBy(SubmissionResult::getSubmissionId));
        var cases = testCases.findByAssignmentIdOrderByPosition(assignmentId).stream().collect(toMap(TestCase::getId, Function.identity()));
        return submissions.stream().map(s -> new SubmissionResponse(
                s.getId(), s.getAssignmentId(), s.getUser().getId(), s.getUser().getName(), s.getSubmittedAt(), s.isLate(),
                s.getVerdict(), s.getScore(), s.isGraded(),
                fileMap.getOrDefault(s.getId(), List.of()).stream().map(f -> new FileResponse(
                        f.getId(), f.getName(), f.getContentType(), storage.downloadUrl(f.getObjectKey(), f.getName()))).toList(),
                s.getCode(), s.getCompileMessage(),
                resultMap.getOrDefault(s.getId(), List.of()).stream().map(r -> result(r, cases.get(r.getTestCaseId()), detailed.contains(s))).toList(),
                s.getComment())).toList();
    }

    private static ResultResponse result(SubmissionResult r, TestCase t, boolean detailed) {
        var show = detailed && !t.isHidden();
        return new ResultResponse(t.getId(), t.isHidden(), r.getVerdict(), r.getTimeMs(), r.getMemoryKb(),
                show ? t.getInput() : null, show ? t.getExpectedOutput() : null, show ? r.getActualOutput() : null);
    }
}
