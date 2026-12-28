package com.sjcstp.tutoring.common;

import lombok.extern.slf4j.Slf4j;
import org.apache.tomcat.util.http.fileupload.impl.FileCountLimitExceededException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(ErrorResponse.of(e.getStatus(), e.getCode(), e.getMessage()));
    }

    /** 같은 순간의 요청끼리 잠금이 부딪힌 경우 */
    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(PessimisticLockingFailureException e) {
        log.warn("잠금 충돌: {}", e.getMostSpecificCause().getMessage());
        return handle(ApiException.conflict("CONFLICT", "다른 요청과 겹쳤습니다. 다시 시도해 주세요."));
    }

    /** Redis 나 DB 에 연결하지 못했거나 응답이 없는 경우 */
    @ExceptionHandler({DataAccessResourceFailureException.class, QueryTimeoutException.class, RedisSystemException.class})
    ResponseEntity<ErrorResponse> handleUnavailable(DataAccessException e) {
        log.error("저장소가 응답하지 않음: {}", e.toString());
        var status = HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(HttpErrors.of(status));
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(MultipartException e) {
        return handle(ApiException.validation("업로드 형식이 올바르지 않습니다."));
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(Exception e) {
        log.error("처리하지 못한 오류", e);
        var status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).body(HttpErrors.of(status));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var error = e.getBindingResult().getFieldError();
        // 기본 문구는 영어이거나 필드를 알 수 없으므로 직접 적은 문구만 화면에 보낸다
        var message = error != null && !error.isBindingFailure() ? error.getDefaultMessage() : "입력 값을 확인해 주세요.";
        return ResponseEntity.badRequest().body(ErrorResponse.of(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message));
    }

    /** 톰캣은 파일 개수가 넘쳐도 크기가 넘친 것과 같은 예외로 알려 준다. */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (e.getMostSpecificCause() instanceof FileCountLimitExceededException) {
            return ResponseEntity.badRequest().body(ErrorResponse.of(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "한 번에 올릴 수 있는 파일 개수를 넘었습니다."));
        }
        return super.handleMaxUploadSizeExceededException(e, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) log.error("처리하지 못한 오류", e);
        return ResponseEntity.status(status).headers(headers).body(HttpErrors.of(status));
    }
}
