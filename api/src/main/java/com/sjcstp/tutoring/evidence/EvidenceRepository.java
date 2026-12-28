package com.sjcstp.tutoring.evidence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvidenceRepository extends JpaRepository<Evidence, Long> {
    List<Evidence> findBySessionIdInOrderById(Collection<Long> sessionIds);

    boolean existsBySessionIdAndSource(long sessionId, EvidenceSource source);

    Optional<Evidence> findBySessionIdAndKind(long sessionId, EvidenceKind kind);

    Optional<Evidence> findByIdAndSessionId(long id, long sessionId);
}
