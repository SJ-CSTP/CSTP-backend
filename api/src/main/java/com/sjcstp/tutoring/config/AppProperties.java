package com.sjcstp.tutoring.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(
        boolean behindProxy,
        Jwt jwt,
        RefreshToken refreshToken,
        Duration verificationTokenTtl,
        Storage storage,
        Portal portal,
        RateLimit rateLimit) {

    public record Jwt(String secret, Duration accessTokenTtl) {}

    /** reuseGrace: 여러 탭이 같은 토큰으로 동시에 재발급해도 도난으로 보지 않는 시간 */
    public record RefreshToken(Duration ttl, Duration reuseGrace) {}

    public record Storage(URI endpoint, String region, String bucket, String accessKey, String secretKey, Duration presignedTtl) {}

    public record Portal(PortalType client, URI loginUrl, URI ssoUrl, URI statusUrl, Duration timeout) {}

    public enum PortalType { MOCK, SEJONG }

    /** submitPerUser: 한 사람의 코드 제출 횟수 */
    public record RateLimit(Duration window, Limit login, Limit portal, int submitPerUser) {}

    public record Limit(int perId, int perIp) {}
}
