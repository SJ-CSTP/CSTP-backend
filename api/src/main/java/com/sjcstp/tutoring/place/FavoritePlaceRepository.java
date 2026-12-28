package com.sjcstp.tutoring.place;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoritePlaceRepository extends JpaRepository<FavoritePlace, Long> {
    List<FavoritePlace> findByUserIdOrderById(long userId);

    void deleteByIdAndUserId(long id, long userId);
}
