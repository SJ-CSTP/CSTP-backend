package com.sjcstp.tutoring.session;

import jakarta.validation.constraints.Size;

public record Place(
        @Size(max = 100, message = "건물은 100자까지입니다.") String building,
        @Size(max = 100, message = "상세 장소는 100자까지입니다.") String detail) {
    public Place {
        building = building == null ? "" : building.trim();
        detail = detail == null ? "" : detail.trim();
    }
}
