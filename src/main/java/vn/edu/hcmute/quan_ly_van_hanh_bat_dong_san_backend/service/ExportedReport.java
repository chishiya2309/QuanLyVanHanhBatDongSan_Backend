package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest.Format;

import java.util.Arrays;
import java.util.Objects;

public record ExportedReport(Format format, String filename, byte[] bytes) {
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ExportedReport that)) return false;
        return format == that.format
                && Objects.equals(filename, that.filename)
                && Arrays.equals(bytes, that.bytes);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(format, filename);
        result = 31 * result + Arrays.hashCode(bytes);
        return result;
    }

    @Override
    public String toString() {
        return "ExportedReport["
                + "format=" + format
                + ", filename=" + filename
                + ", bytes=" + Arrays.toString(bytes)
                + ']';
    }
}
