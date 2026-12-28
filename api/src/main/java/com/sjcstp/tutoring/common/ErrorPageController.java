package com.sjcstp.tutoring.common;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 컨트롤러에 닿기 전에 난 오류(잘못된 주소 등)도 같은 형식으로 답한다. */
@Hidden
@RestController
class ErrorPageController implements ErrorController {
    @RequestMapping("/error")
    ResponseEntity<ErrorResponse> error(HttpServletRequest request) {
        var code = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        var status = HttpStatus.valueOf(code == null ? 404 : code);
        return ResponseEntity.status(status).body(HttpErrors.of(status));
    }
}
