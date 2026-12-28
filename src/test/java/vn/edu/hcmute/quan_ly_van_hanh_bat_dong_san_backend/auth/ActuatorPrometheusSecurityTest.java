package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "uc02.api-tests=true")
@AutoConfigureMockMvc
@AutoConfigureMetrics
@Import(AuthTestConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ActuatorPrometheusSecurityTest {

    @Autowired
    MockMvc mvc;

    @Test
    void allowsInternalVpcScrapeWithoutForwardedForHeader() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_")));
    }

    @Test
    void rejectsExternalRequestThroughAlbWithForwardedForHeader() throws Exception {
        int status = mvc.perform(get("/actuator/prometheus")
                        .header("X-Forwarded-For", "203.0.113.10"))
                .andReturn()
                .getResponse()
                .getStatus();
        assertTrue(status == 401 || status == 403, "Expected 401 or 403 for external ALB request, got " + status);
    }
}
