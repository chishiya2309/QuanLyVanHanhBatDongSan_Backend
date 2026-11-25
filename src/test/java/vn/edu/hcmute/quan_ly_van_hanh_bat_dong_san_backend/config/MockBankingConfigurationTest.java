package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BankingProvider;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.MockBankingProvider;
import static org.assertj.core.api.Assertions.assertThat;

class MockBankingConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(MockBankingConfiguration.class);

    @Test
    void mockDisabledByDefault() {
        context.withPropertyValues("spring.profiles.active=local").run(ctx -> assertThat(ctx).doesNotHaveBean(BankingProvider.class));
    }

    @Test
    void productionRejectsMockEvenWhenLocalProfileAlsoActive() {
        context.withPropertyValues("spring.profiles.active=prod,local", "app.uc41.mock.enabled=true")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasRootCauseInstanceOf(IllegalStateException.class));
    }

    @Test
    void accountTypeRestrictionWithoutSourceAccountTypeReturnsUnknown() {
        context.withPropertyValues("spring.profiles.active=test", "app.uc41.mock.enabled=true",
                "app.uc41.mock.webhook-key=test", "app.uc41.mock.supported-banks=VCB", "app.uc41.mock.account-type=BUSINESS")
                .run(ctx -> {
                    var mock = ctx.getBean(MockBankingProvider.class);
                    assertThat(mock.eligibility(new BankingProvider.Account("VCB", "123456", null, mock.connectionMethod())))
                            .isEqualTo(BankingProvider.Eligibility.UNKNOWN);
                    assertThat(mock.eligibility(new BankingProvider.Account("VCB", "123456", "BUSINESS", mock.connectionMethod())))
                            .isEqualTo(BankingProvider.Eligibility.SUPPORTED);
                });
    }
}
