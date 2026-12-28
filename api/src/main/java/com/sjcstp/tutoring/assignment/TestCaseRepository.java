package com.sjcstp.tutoring.assignment;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TestCaseRepository extends JpaRepository<TestCase, Long> {
    List<TestCase> findByAssignmentIdOrderByPosition(long assignmentId);

    List<TestCase> findByAssignmentIdInOrderByPosition(Collection<Long> assignmentIds);
}
