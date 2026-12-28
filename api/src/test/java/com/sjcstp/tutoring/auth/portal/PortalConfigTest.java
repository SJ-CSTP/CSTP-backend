package com.sjcstp.tutoring.auth.portal;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class PortalConfigTest {
    @Configuration
    @EnableConfigurationProperties(AppProperties.class)
    @Import(PortalConfig.class)
    static class TestApp {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TestApp.class)
            .withPropertyValues("JWT_SECRET=x");

    @Test
    void prod_에서_모의_인증을_고르면_시작하지_않는다() {
        runner.withPropertyValues("spring.profiles.active=prod", "PORTAL_MODE=mock")
                .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("모의 포털 인증"));
    }

    @Test
    void prod_의_기본값은_실제_포털이고_dev_는_모의_인증이다() {
        runner.withPropertyValues("spring.profiles.active=prod")
                .run(c -> assertThat(c.getBean(PortalClient.class)).isInstanceOf(SejongPortalClient.class));
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(c -> assertThat(c.getBean(PortalClient.class)).isInstanceOf(MockPortalClient.class));
    }
}
