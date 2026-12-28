package com.sjcstp.tutoring.auth.portal;

import static org.assertj.core.api.Assertions.assertThat;

import com.sjcstp.tutoring.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
            .withPropertyValues("JWT_SECRET=x", "STORAGE_ENDPOINT=http://x", "STORAGE_REGION=x", "STORAGE_BUCKET=x",
                    "STORAGE_ACCESS_KEY=x", "STORAGE_SECRET_KEY=x");

    private ApplicationContextRunner with(String profiles, String client) {
        var r = runner.withPropertyValues("spring.profiles.active=" + profiles);
        return client == null ? r : r.withPropertyValues("PORTAL_CLIENT=" + client);
    }

    @ParameterizedTest
    @CsvSource({"prod,", "dev,", "default,", "prod, mock", "dev, mock", "default, mock", "'local,prod', mock", "'local,dev', mock"})
    void 배포_프로필에서_값이_없거나_모의_인증이면_시작하지_않는다(String profiles, String client) {
        with(profiles, client).run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("PORTAL_CLIENT"));
    }

    @ParameterizedTest
    @CsvSource({"prod", "dev", "local"})
    void 실제_포털은_어디서나_고를_수_있다(String profile) {
        with(profile, "sejong").run(c -> assertThat(c.getBean(PortalClient.class)).isInstanceOf(SejongPortalClient.class));
    }

    @Test
    void local_의_기본값은_모의_인증이다() {
        with("local", null).run(c -> assertThat(c.getBean(PortalClient.class)).isInstanceOf(MockPortalClient.class));
    }
}
