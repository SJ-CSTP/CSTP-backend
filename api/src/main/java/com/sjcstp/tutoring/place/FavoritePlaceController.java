package com.sjcstp.tutoring.place;

import com.sjcstp.tutoring.common.InputText;
import com.sjcstp.tutoring.common.LoginUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/places/favorites")
@RequiredArgsConstructor
public class FavoritePlaceController {
    public record FavoritePlaceRequest(
            @NotBlank(message = "건물을 입력해 주세요.") @Size(max = 100, message = "건물은 100자까지입니다.") String building,
            @Size(max = 100, message = "상세 장소는 100자까지입니다.") String detail) {
        public FavoritePlaceRequest {
            building = InputText.clean(building);
            detail = detail == null ? "" : InputText.clean(detail);
        }
    }

    public record FavoritePlaceResponse(long id, String building, String detail) {
        static FavoritePlaceResponse from(FavoritePlace p) {
            return new FavoritePlaceResponse(p.getId(), p.getBuilding(), p.getDetail());
        }
    }

    private final FavoritePlaceRepository places;
    private final Clock clock;

    @GetMapping
    public List<FavoritePlaceResponse> list(@LoginUser long userId) {
        return places.findByUserIdOrderById(userId).stream().map(FavoritePlaceResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FavoritePlaceResponse add(@LoginUser long userId, @Valid @RequestBody FavoritePlaceRequest request) {
        return FavoritePlaceResponse.from(places.save(new FavoritePlace(userId, request.building(), request.detail(), clock.instant())));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@LoginUser long userId, @PathVariable long id) {
        places.deleteByIdAndUserId(id, userId);
    }
}
