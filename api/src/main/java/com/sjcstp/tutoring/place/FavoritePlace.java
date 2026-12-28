package com.sjcstp.tutoring.place;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "favorite_places")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FavoritePlace {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private String building;
    private String detail;
    private Instant createdAt;

    public FavoritePlace(long userId, String building, String detail, Instant createdAt) {
        this.userId = userId;
        this.building = building;
        this.detail = detail;
        this.createdAt = createdAt;
    }
}
