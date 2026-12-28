package com.sjcstp.tutoring.session;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    Optional<Attendance> findBySessionIdAndUserId(long sessionId, long userId);

    /** 종료 시각보다 늦은 출석을 종료 시각으로 맞춘다. */
    @Modifying(flushAutomatically = true)
    @Query("update Attendance a set a.attendedAt = :endedAt where a.sessionId = :sessionId and a.attendedAt > :endedAt")
    void moveLateTo(long sessionId, Instant endedAt);

    @EntityGraph(attributePaths = "user")
    List<Attendance> findBySessionIdInOrderById(Collection<Long> sessionIds);
}
