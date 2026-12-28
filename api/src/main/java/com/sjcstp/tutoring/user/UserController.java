package com.sjcstp.tutoring.user;

import com.sjcstp.tutoring.common.ApiException;
import com.sjcstp.tutoring.common.LoginUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class UserController {
    /** grade 를 보내지 않으면 그대로 두고, null 로 보내면 지운다. */
    public static class UpdateMeRequest {
        @Getter
        @Min(value = 1, message = "학년은 1~6 입니다.")
        @Max(value = 6, message = "학년은 1~6 입니다.")
        private Integer grade;
        private boolean gradeSent;

        public void setGrade(Integer grade) {
            this.grade = grade;
            this.gradeSent = true;
        }
    }

    private final UserRepository users;

    @GetMapping
    public UserResponse me(@LoginUser long userId) {
        return UserResponse.from(find(userId));
    }

    @PatchMapping
    @Transactional
    public UserResponse update(@LoginUser long userId, @Valid @RequestBody UpdateMeRequest request) {
        var user = find(userId);
        if (request.gradeSent) user.setGrade(request.getGrade());
        return UserResponse.from(user);
    }

    private User find(long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "로그인이 필요합니다."));
    }
}
