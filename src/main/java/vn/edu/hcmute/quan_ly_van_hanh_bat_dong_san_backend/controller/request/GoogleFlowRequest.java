package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
public record GoogleFlowRequest(@NotNull UUID flowId) {}
