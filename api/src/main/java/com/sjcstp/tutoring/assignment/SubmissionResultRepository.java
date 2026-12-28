package com.sjcstp.tutoring.assignment;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SubmissionResultRepository extends JpaRepository<SubmissionResult, Long> {
    interface PassCount {
        long getSubmissionId();

        int getPassed();

        int getTotal();
    }

    @Query("""
            select r.submissionId as submissionId, cast(count(r) as int) as total,
                cast(sum(case when r.verdict = com.sjcstp.tutoring.assignment.Verdict.ACCEPTED then 1 else 0 end) as int) as passed
            from SubmissionResult r where r.submissionId in :submissionIds group by r.submissionId""")
    List<PassCount> countPassed(Collection<Long> submissionIds);

    /** 테스트케이스 순서대로 저장하므로 번호순이 곧 케이스 순서다. */
    List<SubmissionResult> findBySubmissionIdInOrderById(Collection<Long> submissionIds);

    @Modifying
    @Query("delete from SubmissionResult r where r.submissionId = :submissionId")
    void deleteBySubmissionId(long submissionId);
}
