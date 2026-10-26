package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import java.net.http.HttpClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PasswordResetProperties.class)
public class PasswordResetConfig {
    @Bean public RestClient brevoPasswordResetClient(PasswordResetProperties properties, AuthProperties auth) {
        properties.frontendUri(auth);
        var brevo = properties.brevo();
        var client = HttpClient.newBuilder().connectTimeout(brevo.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(brevo.readTimeout());
        return RestClient.builder().baseUrl(brevo.baseUrl().toString()).requestFactory(factory).build();
    }
}
