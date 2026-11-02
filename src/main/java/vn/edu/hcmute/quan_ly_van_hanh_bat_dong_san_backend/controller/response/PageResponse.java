package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import org.springframework.data.domain.Page;
import java.util.List;

/** Stable JSON contract, independent of Spring Data's PageImpl serialization. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements,
                              int totalPages, boolean first, boolean last) {
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(List.copyOf(page.getContent()), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }
}
