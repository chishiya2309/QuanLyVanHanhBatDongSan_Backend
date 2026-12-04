package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.util.List;

public record DashboardBlock<T>(
        Status status,
        T data,
        String errorMessage,
        boolean empty,
        List<String> notes
) {
    public enum Status {
        OK,
        INSUFFICIENT_HISTORY,
        ERROR
    }

    public static <T> DashboardBlock<T> ok(T data, boolean empty, List<String> notes) {
        return new DashboardBlock<>(Status.OK, data, null, empty, notes == null ? List.of() : List.copyOf(notes));
    }

    public static <T> DashboardBlock<T> insufficientHistory(String message) {
        return new DashboardBlock<>(Status.INSUFFICIENT_HISTORY, null, message, false, List.of());
    }

    public static <T> DashboardBlock<T> error(String message) {
        return new DashboardBlock<>(Status.ERROR, null, message, false, List.of());
    }

    public boolean isError() {
        return status == Status.ERROR;
    }
}
