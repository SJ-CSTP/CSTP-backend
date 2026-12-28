package com.sjcstp.tutoring.program;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProgramRepository extends JpaRepository<Program, Long> {
    List<Program> findBySemesterIdOrderBySortOrder(long semesterId);

    Optional<Program> findBySemesterIdAndProgram(long semesterId, ProgramType program);
}
