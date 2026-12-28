package com.sjcstp.tutoring.assignment;

import com.sjcstp.tutoring.assignment.AssignmentDtos.CodeRequest;
import com.sjcstp.tutoring.assignment.AssignmentDtos.GradeRequest;
import com.sjcstp.tutoring.assignment.AssignmentDtos.SubmissionResponse;
import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.common.RateLimiter;
import com.sjcstp.tutoring.config.AppProperties;
import com.sjcstp.tutoring.storage.StorageService;
import com.sjcstp.tutoring.team.Membership;
import com.sjcstp.tutoring.team.MembershipRepository;
import com.sjcstp.tutoring.user.UserRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
class SubmissionService {
    private static final int MAX_CODE_BYTES = 64 * 1024;
    private static final int MAX_FILE_NAME = 200;

    private final SubmissionRepository submissions;
    private final SubmissionFileRepository files;
    private final AssignmentAccess access;
    private final SubmissionViews views;
    private final JudgeDispatcher judge;
    private final MembershipRepository memberships;
    private final UserRepository users;
    private final StorageService storage;
    private final RateLimiter limiter;
    private final AppProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    private record Upload(MultipartFile file, String name, String contentType, String key) {}

    /** 파일을 먼저 올리고 DB 에 적는다. DB 에 적지 못하면 올린 파일을 지운다. */
    SubmissionResponse submitFiles(long assignmentId, List<MultipartFile> parts, long userId) {
        var now = clock.instant();
        var assignment = access.asSubmitter(assignmentId, AssignmentType.MANUAL, userId);
        var given = parts == null ? List.<MultipartFile>of() : parts.stream().filter(f -> !f.isEmpty()).toList();
        if (given.isEmpty()) throw ApiException.badRequest("NO_FILE", "파일을 한 개 이상 올려 주세요.");
        // submissions/ 아래는 저장소 수명주기 정책으로 지워진다
        var uploads = given.stream().map(f -> new Upload(f, fileName(f), contentType(f),
                "submissions/%d/%d/%s".formatted(assignment.getTeamId(), assignmentId, UUID.randomUUID()))).toList();

        var stored = new ArrayList<String>();
        try {
            for (var u : uploads) {
                stored.add(u.key());
                put(u);
            }
            return tx.execute(status -> {
                var saved = submissions.save(Submission.ofFiles(assignment, users.findById(userId).orElseThrow(), now));
                files.saveAll(IntStream.range(0, uploads.size()).mapToObj(i -> {
                    var u = uploads.get(i);
                    return new SubmissionFile(saved.getId(), i, u.name(), u.contentType(), u.file().getSize(), u.key());
                }).toList());
                return views.one(saved);
            });
        } catch (RuntimeException e) {
            storage.deleteQuietly(stored);
            throw e;
        }
    }

    SubmissionResponse submitCode(long assignmentId, CodeRequest request, long userId) {
        var assignment = access.asSubmitter(assignmentId, AssignmentType.CODE, userId);
        if (!request.language().equals("C")) throw ApiException.validation("C 언어만 제출할 수 있습니다.");
        if (request.code().getBytes(StandardCharsets.UTF_8).length > MAX_CODE_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "CODE_TOO_LARGE", "코드는 64KB 이하만 제출할 수 있습니다.");
        }
        limiter.checkIfAvailable("submit", String.valueOf(userId), properties.rateLimit().submitPerUser(), properties.rateLimit().window());
        var now = clock.instant();
        return judge(() -> submissions.save(Submission.ofCode(assignment, users.findById(userId).orElseThrow(), request.language(), request.code(), now)));
    }

    private record Queued(SubmissionResponse response, JudgeDispatcher.Request request) {}

    /** 제출을 저장하고, 저장이 끝난 뒤에 채점을 요청한다. */
    private SubmissionResponse judge(Supplier<Submission> save) {
        var queued = tx.execute(status -> {
            var saved = save.get();
            return new Queued(views.one(saved), judge.prepare(saved));
        });
        judge.send(queued.request());
        return queued.response();
    }

    /** 케이스별 입출력은 화면이 펼쳐 보이는 최신 제출에만 넣는다. */
    @Transactional(readOnly = true)
    public List<SubmissionResponse> mine(long assignmentId, long userId) {
        access.asMember(assignmentId, userId);
        var mine = submissions.findByAssignmentIdAndUserIdOrderBySubmittedAtDescIdDesc(assignmentId, userId);
        return views.all(assignmentId, mine, mine.stream().limit(1).toList());
    }

    /** 승인된 튜티마다 최신 제출 하나. 참여한 순서대로 */
    @Transactional(readOnly = true)
    public List<SubmissionResponse> latest(long assignmentId, long userId) {
        var assignment = access.asTutor(assignmentId, userId);
        var byUser = submissions.findAllWithUser(submissions.findLatestIds(List.of(assignmentId), null)).stream()
                .collect(Collectors.toMap(s -> s.getUser().getId(), s -> s));
        var ordered = memberships.findByTeamIdInOrderById(List.of(assignment.getTeamId())).stream()
                .filter(m -> m.isApproved() && !m.isTutor())
                .map(Membership::getUser).filter(u -> byUser.containsKey(u.getId())).map(u -> byUser.get(u.getId())).toList();
        return views.all(assignmentId, ordered);
    }

    @Transactional(readOnly = true)
    public SubmissionResponse get(long submissionId, long userId) {
        var submission = submissions.findById(submissionId).orElseThrow(SubmissionService::notFound);
        access.asOwnerOrTutor(submission, userId, "본인 제출만 볼 수 있습니다.");
        return views.one(submission);
    }

    @Transactional
    public SubmissionResponse grade(long submissionId, GradeRequest request, long userId) {
        var submission = submissions.findByIdForUpdate(submissionId).orElseThrow(SubmissionService::notFound);
        var max = access.asTutor(submission.getAssignmentId(), userId).getMaxScore();
        if (request.score() == null || request.score() < 0 || request.score() > max) {
            throw ApiException.badRequest("INVALID_SCORE", "점수는 0~%d 사이여야 합니다.".formatted(max));
        }
        submission.grade(request.score(), request.comment());
        return views.one(submission);
    }

    SubmissionResponse rejudge(long submissionId, long userId) {
        return judge(() -> reopen(submissionId, userId));
    }

    private Submission reopen(long submissionId, long userId) {
        var submission = submissions.findByIdForUpdate(submissionId).orElseThrow(SubmissionService::notFound);
        access.asOwnerOrTutor(submission, userId, "본인 제출만 다시 채점할 수 있습니다.");
        if (submission.getVerdict() != Verdict.SYSTEM_ERROR) {
            throw ApiException.conflict("NOT_REJUDGEABLE", "채점 오류가 난 제출만 다시 채점할 수 있습니다.");
        }
        submission.requestJudge(clock.instant());
        return submission;
    }

    private void put(Upload u) {
        try (var in = u.file().getInputStream()) {
            storage.put(u.key(), in, u.file().getSize(), u.contentType());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String contentType(MultipartFile file) {
        try (var in = file.getInputStream()) {
            return FileType.of(in.readNBytes(FileType.HEAD))
                    .orElseThrow(() -> ApiException.validation("사진(JPEG, PNG, GIF, WebP, HEIC)이나 PDF 만 올릴 수 있습니다."));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 경로와 제어 문자를 떼고, 길면 확장자가 남도록 앞을 자른다. */
    private static String fileName(MultipartFile file) {
        var raw = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        var name = raw.substring(Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\')) + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) return "file";
        var length = name.codePointCount(0, name.length());
        return length <= MAX_FILE_NAME ? name : name.substring(name.offsetByCodePoints(0, length - MAX_FILE_NAME));
    }

    private static ApiException notFound() {
        return ApiException.notFound("제출을 찾을 수 없습니다.");
    }
}
