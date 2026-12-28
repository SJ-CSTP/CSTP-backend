package com.sjcstp.tutoring.common;

import org.springframework.http.HttpStatusCode;

/** 프레임워크와 서블릿 컨테이너가 만든 오류를 공통 형식으로 바꾼다. */
final class HttpErrors {
    static ErrorResponse of(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> ErrorResponse.of(status, "VALIDATION_FAILED", "입력 형식을 확인해 주세요.");
            case 401 -> ErrorResponse.of(status, "UNAUTHORIZED", "로그인이 필요합니다.");
            case 403 -> ErrorResponse.of(status, "FORBIDDEN", "권한이 없습니다.");
            case 404 -> ErrorResponse.of(status, "NOT_FOUND", "찾을 수 없습니다.");
            case 405 -> ErrorResponse.of(status, "METHOD_NOT_ALLOWED", "지원하지 않는 요청입니다.");
            case 413 -> ErrorResponse.of(status, "FILE_TOO_LARGE", "파일은 하나에 20MB, 한 번에 25MB 까지 올릴 수 있습니다.");
            case 415 -> ErrorResponse.of(status, "UNSUPPORTED_MEDIA_TYPE", "지원하지 않는 형식입니다.");
            default -> status.is4xxClientError()
                    ? ErrorResponse.of(status, "BAD_REQUEST", "요청을 처리할 수 없습니다.")
                    : ErrorResponse.of(status, "INTERNAL_ERROR", "서버 오류가 발생했습니다. 잠시 뒤 다시 해 주세요.");
        };
    }

    private HttpErrors() {}
}
