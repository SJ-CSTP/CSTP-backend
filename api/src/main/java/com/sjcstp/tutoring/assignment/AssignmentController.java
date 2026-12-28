package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.assignment.AssignmentDtos.AssignmentResponse;
import com.sjcstp.tutoring.assignment.AssignmentDtos.CodeRequest;
import com.sjcstp.tutoring.assignment.AssignmentDtos.CreateAssignmentRequest;
import com.sjcstp.tutoring.assignment.AssignmentDtos.GradeRequest;
import com.sjcstp.tutoring.assignment.AssignmentDtos.SubmissionResponse;
import com.sjcstp.tutoring.common.LoginUser;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class AssignmentController {
    private final AssignmentService assignments;
    private final SubmissionService submissions;

    @GetMapping("/teams/{teamId}/assignments")
    List<AssignmentResponse> listAssignments(@LoginUser long userId, @PathVariable long teamId) {
        return assignments.list(teamId, userId);
    }

    @PostMapping("/teams/{teamId}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    AssignmentResponse createAssignment(@LoginUser long userId, @PathVariable long teamId, @Valid @RequestBody CreateAssignmentRequest request) {
        return assignments.create(teamId, request, userId);
    }

    @GetMapping("/assignments/{assignmentId}")
    AssignmentResponse getAssignment(@LoginUser long userId, @PathVariable long assignmentId) {
        return assignments.get(assignmentId, userId);
    }

    @PostMapping(path = "/assignments/{assignmentId}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    SubmissionResponse submitFiles(@LoginUser long userId, @PathVariable long assignmentId,
            @RequestPart(required = false) List<MultipartFile> files) {
        return submissions.submitFiles(assignmentId, files, userId);
    }

    @PostMapping("/assignments/{assignmentId}/submissions/code")
    @ResponseStatus(HttpStatus.ACCEPTED)
    SubmissionResponse submitCode(@LoginUser long userId, @PathVariable long assignmentId, @Valid @RequestBody CodeRequest request) {
        return submissions.submitCode(assignmentId, request, userId);
    }

    @GetMapping("/assignments/{assignmentId}/submissions/me")
    List<SubmissionResponse> mySubmissions(@LoginUser long userId, @PathVariable long assignmentId) {
        return submissions.mine(assignmentId, userId);
    }

    @GetMapping("/assignments/{assignmentId}/submissions")
    List<SubmissionResponse> latestSubmissions(@LoginUser long userId, @PathVariable long assignmentId) {
        return submissions.latest(assignmentId, userId);
    }

    @GetMapping("/submissions/{submissionId}")
    SubmissionResponse getSubmission(@LoginUser long userId, @PathVariable long submissionId) {
        return submissions.get(submissionId, userId);
    }

    @PutMapping("/submissions/{submissionId}/grade")
    SubmissionResponse grade(@LoginUser long userId, @PathVariable long submissionId, @Valid @RequestBody GradeRequest request) {
        return submissions.grade(submissionId, request, userId);
    }

    @PostMapping("/submissions/{submissionId}/rejudge")
    @ResponseStatus(HttpStatus.ACCEPTED)
    SubmissionResponse rejudge(@LoginUser long userId, @PathVariable long submissionId) {
        return submissions.rejudge(submissionId, userId);
    }
}
