package com.sjcstp.tutoring.auth;

import com.sjcstp.tutoring.user.UserResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** 비밀번호와 토큰이 로그에 남지 않도록 요청의 toString 은 값을 숨긴다. */
final class AuthDtos {
    record PortalVerifyRequest(
            @NotBlank(message = "학번을 입력해 주세요.") String portalId,
            @NotBlank(message = "포털 비밀번호를 입력해 주세요.") String portalPassword) {
        @Override
        public String toString() {
            return "PortalVerifyRequest[***]";
        }
    }

    record PortalVerifyResponse(String verificationToken, String name, String studentId, String department, @Nullable Integer grade) {}

    record SignupRequest(
            @NotBlank(message = "재학생 인증을 먼저 진행해 주세요.") String verificationToken,
            @NotNull(message = "아이디를 입력해 주세요.")
            @Pattern(regexp = "[a-z0-9_]{4,20}", message = "아이디는 영문 소문자, 숫자, _ 로 4~20자입니다.") String loginId,
            @NotNull(message = "비밀번호를 입력해 주세요.")
            @Size(min = 8, message = "비밀번호는 8자 이상입니다.") String password,
            @Min(value = 1, message = "학년은 1~6 입니다.") @Max(value = 6, message = "학년은 1~6 입니다.") Integer grade) {
        @Override
        public String toString() {
            return "SignupRequest[***]";
        }
    }

    record LoginRequest(
            @NotBlank(message = "아이디를 입력해 주세요.") String loginId,
            @NotBlank(message = "비밀번호를 입력해 주세요.") String password) {
        @Override
        public String toString() {
            return "LoginRequest[***]";
        }
    }

    record RefreshRequest(String refreshToken) {
        @Override
        public String toString() {
            return "RefreshRequest[***]";
        }
    }

    record TokenResponse(String accessToken, String refreshToken, UserResponse user) {}

    record RefreshResponse(String accessToken, String refreshToken) {}

    private AuthDtos() {}
}
