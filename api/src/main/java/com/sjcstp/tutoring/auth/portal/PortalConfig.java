package com.sjcstp.tutoring.auth.portal;

import com.sjcstp.tutoring.config.AppProperties;
import com.sjcstp.tutoring.config.AppProperties.PortalType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration
public class PortalConfig {
    /** 모의 인증은 아무 학번이나 통과시키므로 배포 프로필과 함께 켜면 막는다. */
    private static final Profiles MOCK_ALLOWED = Profiles.of("(local | test) & !dev & !prod");

    @Bean
    PortalClient portalClient(AppProperties properties, Environment env) {
        var portal = properties.portal();
        if (portal.client() == PortalType.SEJONG) return new SejongPortalClient(portal);
        if (portal.client() == PortalType.MOCK && env.acceptsProfiles(MOCK_ALLOWED)) return new MockPortalClient();
        throw new IllegalStateException("PORTAL_CLIENT 를 sejong 으로 정해야 합니다. mock 은 local, test 프로필에서만 쓸 수 있습니다.");
    }
}
