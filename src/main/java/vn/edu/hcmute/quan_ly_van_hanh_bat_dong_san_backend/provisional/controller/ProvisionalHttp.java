package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.controller;

import org.springframework.http.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.ProvisionalSummaryStatus;
import java.util.*;

final class ProvisionalHttp {
    private ProvisionalHttp() {}
    static ResponseEntity<ApiResponse<List<ProvisionalPeriodHeaderDto>>> list(ProvisionalPeriodListResult result) {
        return ResponseEntity.ok().cacheControl(CacheControl.noCache().cachePrivate()).varyBy("Cookie")
                .body(new ApiResponse<>(200,result.message(),result.periods(),result.code()));
    }
    static ResponseEntity<ApiResponse<ProvisionalChargeDetailResponse>> detail(ProvisionalChargeDetailResponse detail, String supplied) {
        String etag="\""+detail.concurrencyToken()+"\"";
        var response=ResponseEntity.status(matches(supplied,etag)?HttpStatus.NOT_MODIFIED:HttpStatus.OK)
                .cacheControl(CacheControl.noCache().cachePrivate()).varyBy("Cookie").eTag(etag);
        if(matches(supplied,etag)) return response.build();
        boolean empty=detail.summary().status()==ProvisionalSummaryStatus.EMPTY;
        return response.body(new ApiResponse<>(200,empty?"Không có khoản dịch vụ/phí trong kỳ đã chọn":
                "Lấy chi tiết tạm tính dịch vụ thành công",detail,empty?"NO_APPLICABLE_CHARGES":null));
    }
    private static boolean matches(String header,String etag) {
        return header!=null && Arrays.stream(header.split(",")).map(String::trim)
                .map(s->s.startsWith("W/")?s.substring(2):s).anyMatch(s->s.equals("*") || s.equals(etag));
    }
}
