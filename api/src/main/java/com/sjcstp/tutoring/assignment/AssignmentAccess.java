package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.team.TeamAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AssignmentAccess {
    private final AssignmentRepository assignments;
    private final TeamAccess access;

    record Viewed(Assignment assignment, boolean tutor) {}

    Viewed asMember(long assignmentId, long userId) {
        var a = find(assignmentId);
        return new Viewed(a, access.requireMember(a.getTeamId(), userId).isTutor());
    }

    Assignment asTutor(long assignmentId, long userId) {
        var a = find(assignmentId);
        access.requireTutor(a.getTeamId(), userId);
        return a;
    }

    /** 제출할 수 있는 튜티인지, 과제 유형이 맞는지 */
    Assignment asSubmitter(long assignmentId, AssignmentType type, long userId) {
        var viewed = asMember(assignmentId, userId);
        if (viewed.tutor()) throw ApiException.badRequest("NOT_TUTEE", "튜티만 제출할 수 있습니다.");
        if (viewed.assignment().getType() != type) {
            throw ApiException.badRequest("WRONG_TYPE", type == AssignmentType.CODE ? "이 과제는 파일로 제출합니다." : "코드 과제는 코드로 제출해 주세요.");
        }
        return viewed.assignment();
    }

    /** 제출은 본인과 튜터만 본다. */
    Assignment asOwnerOrTutor(Submission submission, long userId, String message) {
        var viewed = asMember(submission.getAssignmentId(), userId);
        if (!viewed.tutor() && submission.getUser().getId() != userId) throw ApiException.forbidden(message);
        return viewed.assignment();
    }

    private Assignment find(long assignmentId) {
        return assignments.findById(assignmentId).orElseThrow(() -> ApiException.notFound("과제를 찾을 수 없습니다."));
    }
}
