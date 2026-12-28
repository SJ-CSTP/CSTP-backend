package com.sjcstp.tutoring.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTest {
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    private String ip(boolean behindProxy) {
        request.setRemoteAddr("172.18.0.5");
        return new ClientIp(new AppProperties(behindProxy, null, null, null, null, null, null)).of(request);
    }

    @Test
    void 프록시_뒤에서는_nginx_가_붙인_마지막_값만_믿는다() {
        request.addHeader("X-Forwarded-For", "1.1.1.1, 10.0.0.1, 203.0.113.7");
        assertThat(ip(true)).isEqualTo("203.0.113.7");
    }

    @Test
    void 헤더를_여러_개_보내도_마지막_값을_쓴다() {
        request.addHeader("X-Forwarded-For", "1.1.1.1");
        request.addHeader("X-Forwarded-For", "2.2.2.2, 203.0.113.7");
        assertThat(ip(true)).isEqualTo("203.0.113.7");
    }

    @Test
    void 프록시가_없으면_헤더를_보지_않는다() {
        request.addHeader("X-Forwarded-For", "1.1.1.1");
        assertThat(ip(false)).isEqualTo("172.18.0.5");
    }

    @Test
    void 헤더가_없으면_접속한_주소를_쓴다() {
        assertThat(ip(true)).isEqualTo("172.18.0.5");
    }
}
