package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.NonNull;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.*;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.web.*;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.web.cors.*;
import org.springframework.web.servlet.config.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;
import java.time.Clock;
import java.util.*;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    private static final Set<String> AUTH_ROUTES = Set.of("/api/v1/auth/login", "/api/v1/auth/refresh",
            "/api/v1/auth/logout", "/api/v1/auth/csrf", "/api/v1/auth/register-host", "/api/v1/auth/google",
            "/api/v1/auth/google/onboarding", "/api/v1/auth/google/register", "/api/v1/auth/google/set-password",
            "/api/v1/auth/google/cancel", "/api/v1/auth/google/callback", "/api/v1/auth/google/link", "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password/validate", "/api/v1/auth/reset-password");
    private static final Set<String> BANK_HUB_INGRESS = Set.of(BankHubSandbox.ROUTE + "/webhook", BankHubSandbox.ROUTE + "/ipn");

    @Bean public PasswordEncoder passwordEncoder(@Value("${app.security.bcrypt-strength:12}") int strength) {
        return new BCryptPasswordEncoder(strength);
    }

    @Bean public CsrfTokenRepository csrfTokenRepository(AuthProperties properties) {
        var repository = new CookieCsrfTokenRepository();
        repository.setCookieName("crm_csrf");
        repository.setHeaderName("X-CSRF-TOKEN");
        repository.setCookieCustomizer(cookie -> cookie.path("/api").httpOnly(true)
                .secure(properties.secureCookies()).sameSite("Lax"));
        return repository;
    }

    @Bean public CorsConfigurationSource corsConfigurationSource(AuthProperties properties) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(properties.frontendOrigin()));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "X-CSRF-TOKEN", "If-None-Match", "Idempotency-Key", "Cache-Control"));
        cors.setExposedHeaders(List.of("ETag"));
        cors.setAllowCredentials(true);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    @Bean public SecurityFilterChain securityFilterChain(HttpSecurity http, AuthProperties properties, AuthCookies cookies,
            CsrfTokenRepository csrf, SecurityErrors errors, SessionService sessions, Clock clock,
            ObjectProvider<ClientRegistrationRepository> registrations, GoogleLoginHandlers google, JwtDecoder decoder,
            vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.GoogleOnboardingTransactions onboarding) {
        var regularAuthentication = new JwtAuthenticationProvider(decoder);
        regularAuthentication.setJwtAuthenticationConverter(token -> authenticated(sessions.authenticate(token)));
        var profileAuthentication = new JwtAuthenticationProvider(decoder);
        profileAuthentication.setJwtAuthenticationConverter(token -> authenticated(sessions.authenticateProfile(token)));
        var rentalProfileAuthentication = new JwtAuthenticationProvider(decoder);
        rentalProfileAuthentication.setJwtAuthenticationConverter(token -> authenticated(sessions.authenticateRentalProfile(token)));
        http.addFilterBefore(new GoogleAuthCacheControlFilter(), CsrfFilter.class)
                .addFilterBefore(new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingCacheControlFilter(), CsrfFilter.class)
                .addFilterBefore(new PasswordResetCacheControlFilter(), CsrfFilter.class)
                .addFilterBefore(new HostAccountCacheControlFilter(), CsrfFilter.class)
                .addFilterBefore(new AssetCacheControlFilter(), CsrfFilter.class)
                .addFilterBefore(new CatalogCacheControlFilter(), CsrfFilter.class)
                .addFilterBefore(new CustomerCacheControlFilter(), CsrfFilter.class)
                .cors(_ -> {}).csrf(config -> config.csrfTokenRepository(csrf)

                        .withObjectPostProcessor(new ObjectPostProcessor<CsrfFilter>() {
                            @Override public <O extends CsrfFilter> O postProcess(O filter) {
                                // Cookie JWT requests need CSRF even though Resource Server adds a bearer-token exemption.
                                filter.setRequireCsrfProtectionMatcher(request -> CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request)
                                        && !bankHubIngress(request)
                                        && !route(request).startsWith("/api/v1/public/pay/")
                                        && !("POST".equals(request.getMethod()) && "/api/v1/auth/register-host".equals(route(request))));
                                return filter;
                            }
                        }))
                .formLogin(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .securityContext(config -> config.securityContextRepository(new NullSecurityContextRepository()))
                .requestCache(config -> config.requestCache(new NullRequestCache()))
                .exceptionHandling(config -> config.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/prometheus", "/actuator/health")
                        .access((_, context) -> new org.springframework.security.authorization.AuthorizationDecision(
                                context.getRequest().getHeader("X-Forwarded-For") == null))
                        .requestMatchers(SecurityConfig::bankHubIngress).permitAll()
                        .requestMatchers("/api/v1/public/pay/**").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers(AUTH_ROUTES.toArray(String[]::new)).permitAll()
                        .requestMatchers("/oauth2/authorization/google").permitAll()
                        .requestMatchers("/api/v1/admin/host-accounts", "/api/v1/admin/host-accounts/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/assets", "/api/v1/assets/**").hasRole("HOST")
                        .requestMatchers("/api/v1/services", "/api/v1/services/**").hasRole("HOST")
                        .requestMatchers("/api/v1/funding-sources", "/api/v1/funding-sources/**", "/api/v1/banks").hasRole("HOST")
                        .requestMatchers("/api/v1/uc41/mock/**").hasRole("HOST")
                        .requestMatchers("/api/v1/rooms/*/services", "/api/v1/rooms/*/services/**").hasRole("HOST")
                        .requestMatchers("/api/v1/rooms/*/payment-policy", "/api/v1/rooms/*/payment-policy/**").hasRole("HOST")
                        .requestMatchers(CustomerRoutes.RENTAL_PROFILE).hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/customers", "/api/v1/customers/**").hasRole("HOST")
                        .requestMatchers("/api/v1/billing-periods", "/api/v1/meter-readings", "/api/v1/meter-readings/**").hasRole("HOST")
                        .requestMatchers("/api/v1/provisional-charges/host/**").hasRole("HOST")
                        .requestMatchers("/api/v1/provisional-charges/customer/**").hasRole("CUSTOMER")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(config -> config.authenticationEntryPoint(errors).accessDeniedHandler(errors)
                        .bearerTokenResolver(request -> AUTH_ROUTES.contains(route(request))
                                || bankHubIngress(request)
                                || !route(request).startsWith("/api/") ? null : cookies.read(request, AuthCookies.ACCESS))
                        .authenticationManagerResolver(request -> switch (route(request)) {
                            case CustomerRoutes.RENTAL_PROFILE -> rentalProfileAuthentication::authenticate;
                            case "/api/v1/profile", "/api/v1/auth/change-password" -> profileAuthentication::authenticate;
                            default -> regularAuthentication::authenticate;
                        }));
        if (properties.googleEnabled()) {
            var resolver = new DefaultOAuth2AuthorizationRequestResolver(registrations.getObject(), "/oauth2/authorization");
            resolver.setAuthorizationRequestCustomizer(builder -> {
                OAuth2AuthorizationRequestCustomizers.withPkce().accept(builder);
                builder.additionalParameters(parameters -> parameters.put("prompt", "select_account"));
            });
            http.oauth2Login(config -> config
                    .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(resolver)
                            .authorizationRequestRepository(new ExpiringAuthorizationRequests(clock, onboarding)))
                    .redirectionEndpoint(endpoint -> endpoint.baseUri("/api/v1/auth/google/callback"))
                    .successHandler(google).failureHandler(google));
        }
        return http.build();
    }

    private static String route(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private static boolean bankHubIngress(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && BANK_HUB_INGRESS.contains(route(request));
    }

    private static UsernamePasswordAuthenticationToken authenticated(
            vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity identity) {
        return UsernamePasswordAuthenticationToken.authenticated(identity, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + identity.principal().role().name())));
    }

    @Bean public WebMvcConfigurer activityTracking(SessionActivityInterceptor interceptor) {
        return new WebMvcConfigurer() {
            @Override public void addInterceptors(@NonNull InterceptorRegistry registry) { registry.addInterceptor(interceptor); }
        };
    }
}
