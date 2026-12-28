package com.sjcstp.tutoring.auth.portal;

import com.sjcstp.tutoring.common.ApiException;
import org.springframework.http.HttpStatus;

public final class PortalErrors {
    public static ApiException authFailed() {
        return ApiException.badRequest("PORTAL_AUTH_FAILED", "포털 학번 또는 비밀번호를 확인해 주세요.");
    }

    static ApiException notEnrolled() {
        return ApiException.badRequest("NOT_ENROLLED", "재학 중인 학생만 가입할 수 있습니다.");
    }

    static ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "PORTAL_UNAVAILABLE", "포털에 연결할 수 없습니다. 잠시 뒤 다시 해 주세요.");
    }

    private PortalErrors() {}
}
