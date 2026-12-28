package com.sjcstp.tutoring.session;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    Optional<Attendance> findBySessionIdAndUserId(long sessionId, long userId);

    @EntityGraph(attributePaths = "user")
    List<Attendance> findBySessionIdInOrderById(Collection<Long> sessionIds);
}
