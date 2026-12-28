package com.sjcstp.tutoring.team;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamTrackChangeRepository extends JpaRepository<TeamTrackChange, Long> {
    List<TeamTrackChange> findByTeamIdInOrderById(Collection<Long> teamIds);
}
