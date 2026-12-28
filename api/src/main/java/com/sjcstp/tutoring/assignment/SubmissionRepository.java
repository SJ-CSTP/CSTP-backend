package com.sjcstp.tutoring.assignment;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    interface Running {
        long getId();

        String getJobId();

        Instant getStartedAt();

        /** 케이스별 시간 제한의 합 */
        long getLimitMs();
    }

    interface Waiting {
        long getId();

        String getJobId();
    }

    interface SubmitterCount {
        long getAssignmentId();

        int getCount();
    }

    long countByVerdict(Verdict verdict);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Submission s where s.id = :id")
    Optional<Submission> findByIdForUpdate(long id);

    @EntityGraph(attributePaths = "user")
    List<Submission> findByAssignmentIdAndUserIdOrderBySubmittedAtDescIdDesc(long assignmentId, long userId);

    @EntityGraph(attributePaths = "user")
    @Query("select s from Submission s where s.id in :ids")
    List<Submission> findAllWithUser(Collection<Long> ids);

    /**
     * 과제와 튜티마다 최신 제출 하나. 채점 환경 문제(SYSTEM_ERROR)로 끝난 것은 건너뛰고, 그것뿐일 때만 쓴다.
     * userId 가 null 이면 모든 튜티.
     */
    @Query(nativeQuery = true, value = """
            select id from (
                select id, row_number() over (
                    partition by assignment_id, user_id
                    order by coalesce(verdict, '') = 'SYSTEM_ERROR', submitted_at desc, id desc) as rn
                from submissions
                where assignment_id in (:assignmentIds) and (:userId is null or user_id = :userId)) t
            where rn = 1""")
    List<Long> findLatestIds(Collection<Long> assignmentIds, Long userId);

    @Query("""
            select s.assignmentId as assignmentId, cast(count(distinct s.user.id) as int) as count
            from Submission s where s.assignmentId in :assignmentIds group by s.assignmentId""")
    List<SubmitterCount> countSubmitters(Collection<Long> assignmentIds);

    @Query("""
            select s.id as id, s.jobId as jobId, s.startedAt as startedAt,
                (select count(t) from TestCase t where t.assignmentId = a.id) * a.timeLimitMs as limitMs
            from Submission s join Assignment a on a.id = s.assignmentId
            where s.verdict = com.sjcstp.tutoring.assignment.Verdict.JUDGING""")
    List<Running> findRunning();

    @Query("""
            select s.id as id, s.jobId as jobId from Submission s
            where s.verdict = com.sjcstp.tutoring.assignment.Verdict.PENDING and s.queuedAt < :before order by s.queuedAt""")
    List<Waiting> findWaitingSince(Instant before);
}
