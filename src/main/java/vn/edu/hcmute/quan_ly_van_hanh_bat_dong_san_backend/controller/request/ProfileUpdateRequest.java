package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;
import com.fasterxml.jackson.annotation.JsonCreator;
import tools.jackson.databind.JsonNode;
import java.util.Map;
import io.swagger.v3.oas.annotations.media.Schema;
@Schema(oneOf = {AdminProfileUpdateRequest.class, HostProfileUpdateRequest.class})
public record ProfileUpdateRequest(@Schema(hidden = true) Map<String, JsonNode> fields) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public ProfileUpdateRequest { fields = fields == null ? Map.of() : Map.copyOf(fields); }
    @Override public String toString() { return "ProfileUpdateRequest[redacted]"; }
}
