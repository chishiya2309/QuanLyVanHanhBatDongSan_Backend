package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
@JsonPropertyOrder({"status", "message", "data"})
public class ApiResponse<T> {
    private final int status;
    private final String message;
    private final T data;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String code;

    public ApiResponse(int status, String message, T data, String code) {
        this(status, message, data);
        this.code = code;
    }
}
