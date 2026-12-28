package com.sjcstp.tutoring.team;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MembershipRepository extends JpaRepository<Membership, Long> {
    Optional<Membership> findByTeamIdAndUserId(long teamId, long userId);

    Optional<Membership> findByIdAndTeamId(long id, long teamId);

    List<Membership> findByUserIdAndStatusNot(long userId, MembershipStatus status);

    @EntityGraph(attributePaths = "user")
    List<Membership> findByTeamIdInOrderById(Collection<Long> teamIds);
}
