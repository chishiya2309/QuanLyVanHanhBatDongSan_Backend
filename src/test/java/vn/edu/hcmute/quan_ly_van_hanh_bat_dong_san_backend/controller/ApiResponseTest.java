package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostRegistrationResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RegistrationMessages.SUCCESS;

class ApiResponseTest {
    @Test
    void serializesStatusMessageAndDataInOrder() {
        String response = JsonMapper.builder().build().writeValueAsString(new HostRegistrationResponse());

        assertEquals("{\"status\":201,\"message\":\"" + SUCCESS + "\",\"data\":null}", response);
    }
}
