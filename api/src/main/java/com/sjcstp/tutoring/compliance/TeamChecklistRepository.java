package com.sjcstp.tutoring.compliance;

import com.sjcstp.tutoring.program.ChecklistKey;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamChecklistRepository extends JpaRepository<TeamChecklistItem, Long> {
    List<TeamChecklistItem> findByTeamId(long teamId);

    Optional<TeamChecklistItem> findByTeamIdAndItemKey(long teamId, ChecklistKey itemKey);
}
