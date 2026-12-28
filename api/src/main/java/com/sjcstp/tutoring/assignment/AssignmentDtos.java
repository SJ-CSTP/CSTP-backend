package com.sjcstp.tutoring.assignment;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sjcstp.tutoring.common.InputText;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

final class AssignmentDtos {
    record TestCaseRequest(
            @NotNull(message = "입력을 보내 주세요.") String input,
            @NotNull(message = "기대 출력을 입력해 주세요.") String expectedOutput,
            boolean hidden) {}

    /** 제한과 테스트케이스는 코드 과제에서만 확인한다. */
    record CreateAssignmentRequest(
            Long sessionId,
            @NotBlank(message = "제목을 입력해 주세요.") @Size(max = 100, message = "제목은 100자까지입니다.") String title,
            @NotBlank(message = "설명을 입력해 주세요.") @Size(max = 5000, message = "설명은 5000자까지입니다.") String description,
            @NotNull(message = "과제 유형을 골라 주세요.") AssignmentType type,
            @NotNull(message = "마감 기한을 정해 주세요.") Instant dueAt,
            @NotNull(message = "만점을 정해 주세요.") @Min(value = 1, message = "만점은 1점 이상이어야 합니다.")
            @Max(value = 100, message = "만점은 100점 이하여야 합니다.") Integer maxScore,
            Integer timeLimitMs, Integer memoryLimitMb,
            List<@NotNull @Valid TestCaseRequest> testCases) {
        CreateAssignmentRequest {
            title = InputText.clean(title);
            description = InputText.clean(description);
        }
    }

    record TestCaseResponse(long id, String input, String expectedOutput, boolean hidden) {
        static TestCaseResponse from(TestCase t) {
            return new TestCaseResponse(t.getId(), t.getInput(), t.getExpectedOutput(), t.isHidden());
        }
    }

    record SubmissionSummary(long id, Instant submittedAt, boolean late, @Nullable Verdict verdict, @Nullable Integer score, boolean graded) {
        static SubmissionSummary from(Submission s) {
            return new SubmissionSummary(s.getId(), s.getSubmittedAt(), s.isLate(), s.getVerdict(), s.getScore(), s.isGraded());
        }
    }

    /** submissionCount 는 튜터에게만 있다. 튜티의 testCases 에는 숨김 케이스가 없다. */
    record AssignmentResponse(
            long id, long teamId, @Nullable Long sessionId, @Nullable Integer sessionNumber, String title, String description, AssignmentType type,
            Instant dueAt, int maxScore, int timeLimitMs, int memoryLimitMb, List<TestCaseResponse> testCases, Instant createdAt,
            @Nullable SubmissionSummary mySubmission, @JsonInclude(JsonInclude.Include.NON_NULL) Integer submissionCount) {}

    record CodeRequest(@NotBlank(message = "언어를 보내 주세요.") String language, @NotBlank(message = "코드를 입력해 주세요.") String code) {}

    record GradeRequest(Integer score, @Size(max = 1000, message = "코멘트는 1000자까지입니다.") String comment) {}

    record FileResponse(long id, String name, String contentType, String url) {}

    /** 숨김 케이스와, 내 제출 목록의 옛 제출에는 입력과 출력 세 칸이 아예 없다. */
    record ResultResponse(
            long testCaseId, boolean hidden, Verdict verdict, @Nullable Integer timeMs, @Nullable Integer memoryKb,
            @JsonInclude(JsonInclude.Include.NON_NULL) String input,
            @JsonInclude(JsonInclude.Include.NON_NULL) String expectedOutput,
            @JsonInclude(JsonInclude.Include.NON_NULL) String actualOutput) {}

    record SubmissionResponse(
            long id, long assignmentId, long userId, String userName, Instant submittedAt, boolean late,
            @Nullable Verdict verdict, @Nullable Integer score, boolean graded, List<FileResponse> files, @Nullable String code, @Nullable String compileMessage,
            List<ResultResponse> results, @Nullable String comment) {}

    private AssignmentDtos() {}
}
