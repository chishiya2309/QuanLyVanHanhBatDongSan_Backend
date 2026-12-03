package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class DashboardCacheConfig {

    public static final String SUMMARY_CACHE = "dashboardSummary";
    public static final String CHARTS_CACHE = "dashboardCharts";

    @Bean("dashboardCacheManager")
    public CacheManager dashboardCacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(SUMMARY_CACHE, CHARTS_CACHE);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(60))
                .maximumSize(2_000));
        return cacheManager;
    }
}
