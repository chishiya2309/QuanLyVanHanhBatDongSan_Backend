package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

final class CsrfTestClient {
    static <B extends AbstractMockHttpServletRequestBuilder<B>> B protect(MockMvc mvc, B request) throws Exception {
        var result = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        var data = JsonMapper.builder().build().readTree(result.getResponse().getContentAsString()).get("data");
        return request.cookie(AuthApiTest.cookie(result, "crm_csrf"))
                .header(data.get("headerName").asText(), data.get("token").asText());
    }
    private CsrfTestClient() {}
}
