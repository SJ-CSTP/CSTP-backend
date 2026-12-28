package com.sjcstp.tutoring.assignment;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByTeamIdOrderByCreatedAtDescIdDesc(long teamId);

    List<Assignment> findBySessionIdOrderById(long sessionId);
}
