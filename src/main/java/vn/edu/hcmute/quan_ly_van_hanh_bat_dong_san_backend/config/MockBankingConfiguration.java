package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.MockBankingProvider;

@Configuration(proxyBeanMethods = false)
public class MockBankingConfiguration {
    @Bean
    @ConditionalOnProperty(name = "app.uc41.mock.enabled", havingValue = "true")
    MockBankingProvider mockBankingProvider(Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("prod", "production"))
                || !environment.acceptsProfiles(Profiles.of("local", "test"))) {
            throw new IllegalStateException("UC41 Mock Provider requires local/test and cannot run in production");
        }
        return new MockBankingProvider(
                environment.getProperty("app.uc41.mock.supported-banks", ""),
                environment.getProperty("app.uc41.mock.account-type", ""),
                environment.getRequiredProperty("app.uc41.mock.webhook-key"),
                environment.getProperty("app.uc41.mock.available", Boolean.class, true),
                environment.getProperty("app.uc41.mock.revocation-available", Boolean.class, true));
    }
}
