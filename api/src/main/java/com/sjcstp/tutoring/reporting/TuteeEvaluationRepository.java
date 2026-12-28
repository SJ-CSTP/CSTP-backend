package com.sjcstp.tutoring.reporting;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TuteeEvaluationRepository extends JpaRepository<TuteeEvaluation, Long> {
    List<TuteeEvaluation> findBySessionId(long sessionId);
}
