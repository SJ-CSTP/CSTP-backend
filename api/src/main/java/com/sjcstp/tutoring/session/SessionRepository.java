package com.sjcstp.tutoring.session;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SessionRepository extends JpaRepository<Session, Long> {
    List<Session> findByTeamIdOrderByNumberDesc(long teamId);

    boolean existsByTeamIdAndStatus(long teamId, SessionStatus status);

    @Query("select coalesce(max(s.number), 0) from Session s where s.teamId = :teamId")
    int findLastNumber(long teamId);

    @Query("select s.teamId from Session s where s.id = :id")
    Optional<Long> findTeamId(long id);
}
