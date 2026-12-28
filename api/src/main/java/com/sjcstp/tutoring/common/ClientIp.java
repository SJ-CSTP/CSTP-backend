package com.sjcstp.tutoring.common;

import com.sjcstp.tutoring.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 횟수 제한에 쓰는 접속 IP. nginx 는 자기가 본 주소를 X-Forwarded-For 맨 뒤에 붙이므로 마지막 값만 믿는다.
 * 앞의 값은 요청한 쪽이 마음대로 쓸 수 있다.
 */
@Component
@RequiredArgsConstructor
public class ClientIp {
    private final AppProperties properties;

    public String of(HttpServletRequest request) {
        if (!properties.behindProxy()) return request.getRemoteAddr();
        var headers = Collections.list(request.getHeaders("X-Forwarded-For"));
        if (headers.isEmpty()) return request.getRemoteAddr();
        var last = headers.getLast();
        var ip = last.substring(last.lastIndexOf(',') + 1).trim();
        return ip.isEmpty() ? request.getRemoteAddr() : ip;
    }
}
