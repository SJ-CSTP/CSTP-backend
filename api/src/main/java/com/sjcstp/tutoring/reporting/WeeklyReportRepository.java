package com.sjcstp.tutoring.reporting;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WeeklyReportRepository extends JpaRepository<WeeklyReport, Long> {
    interface StatusOf {
        long getSessionId();

        ReportStatus getStatus();
    }

    Optional<WeeklyReport> findBySessionId(long sessionId);

    List<WeeklyReport> findBySessionIdIn(Collection<Long> sessionIds);

    @Query("select w.sessionId as sessionId, w.status as status from WeeklyReport w where w.sessionId in :sessionIds")
    List<StatusOf> findStatuses(Collection<Long> sessionIds);

    boolean existsBySessionIdAndStatus(long sessionId, ReportStatus status);
}
