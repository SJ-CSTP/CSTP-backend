package com.sjcstp.tutoring.auth.portal;

import com.sjcstp.tutoring.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration
public class PortalConfig {
    @Bean
    PortalClient portalClient(AppProperties properties, Environment env) {
        var portal = properties.portal();
        return switch (portal.mode()) {
            case SEJONG -> new SejongPortalClient(portal);
            case MOCK -> {
                // 모의 인증은 아무 학번이나 통과시킨다
                if (env.acceptsProfiles(Profiles.of("prod"))) {
                    throw new IllegalStateException("prod 에서는 모의 포털 인증(PORTAL_MODE=mock)을 쓸 수 없습니다.");
                }
                yield new MockPortalClient();
            }
        };
    }
}
