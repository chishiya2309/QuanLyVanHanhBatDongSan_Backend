package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FundingDtos;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;

public final class FundingRequests {
    public record Create(@Schema(example="Quỹ tiền mặt", requiredMode=Schema.RequiredMode.REQUIRED, maxLength=100) String name,
                         @Schema(requiredMode=Schema.RequiredMode.REQUIRED) FundingType type, FundingDtos.Details bankDetails) {}

    public record Patch(String name, FundingDtos.Details bankDetails,
                        @Schema(requiredMode=Schema.RequiredMode.REQUIRED, minimum="0") Long version) {}

    public record ChangeStatus(@Schema(requiredMode=Schema.RequiredMode.REQUIRED) Boolean active,
                               @Schema(requiredMode=Schema.RequiredMode.REQUIRED, allowableValues="true") Boolean confirmed,
                               @Schema(requiredMode=Schema.RequiredMode.REQUIRED, minimum="0") Long version,
                               @Schema(description="Bắt buộc khi tắt; lấy từ deactivation-impact") String confirmationToken) {}

    public record Update(boolean namePresent, String name, boolean bankPresent, FundingDtos.Details bankDetails, long version) {}

    public static Create create(JsonNode body) {
        object(body,Set.of("name","type","bankDetails"),"body");
        return new Create(name(body.get("name")),type(text(body.get("type"),"type")),details(body.get("bankDetails")));
    }

    public static Update update(JsonNode body) {
        object(body,Set.of("name","bankDetails","version"),"body");
        if(!body.has("name") && !body.has("bankDetails")) throw FundingFailure.invalid("body","Vui lòng cung cấp thông tin cần cập nhật");
        return new Update(body.has("name"),body.has("name")?name(body.get("name")):null,
                body.has("bankDetails"),details(body.get("bankDetails")),version(body.get("version")));
    }

    public static ChangeStatus status(JsonNode body) {
        object(body,Set.of("active","confirmed","version","confirmationToken"),"body");
        boolean active=bool(body.get("active"),"active");
        boolean confirmed=bool(body.get("confirmed"),"confirmed");
        if(!confirmed) throw FundingFailure.invalid("confirmed","Vui lòng xác nhận thao tác");
        String token=body.hasNonNull("confirmationToken")?text(body.get("confirmationToken"),"confirmationToken"):null;
        if(!active && (token==null || !token.matches("[0-9a-f]{64}")))
            throw FundingFailure.invalid("confirmationToken","Vui lòng kiểm tra ảnh hưởng trước khi ngừng hoạt động");
        return new ChangeStatus(active,true,version(body.get("version")),token);
    }

    public static FundingType type(String value) {
        try { return FundingType.valueOf(value); }
        catch(IllegalArgumentException e) { throw FundingFailure.invalid("type","Loại nguồn tiền phải là CASH hoặc BANK"); }
    }

    public static String name(JsonNode node) {
        String value=text(node,"name").strip();
        if(value.isBlank() || value.codePointCount(0,value.length())>100)
            throw FundingFailure.invalid("name","Tên nguồn tiền phải có từ 1 đến 100 ký tự");
        return value;
    }

    private static FundingDtos.Details details(JsonNode node) {
        if(node==null || node.isNull()) return null;
        object(node,Set.of("bankCode","accountNumber","accountHolder"),"bankDetails");
        String bank=text(node.get("bankCode"),"bankDetails.bankCode").strip().toUpperCase(Locale.ROOT);
        String account=text(node.get("accountNumber"),"bankDetails.accountNumber").strip();
        String holder=text(node.get("accountHolder"),"bankDetails.accountHolder").strip();
        if(bank.isBlank() || bank.length()>30) throw FundingFailure.invalid("bankDetails.bankCode","Mã ngân hàng không hợp lệ");
        if(!account.matches("[0-9]{6,25}")) throw FundingFailure.invalid("bankDetails.accountNumber","Số tài khoản phải gồm 6 đến 25 chữ số");
        if(holder.isBlank() || holder.codePointCount(0,holder.length())>255)
            throw FundingFailure.invalid("bankDetails.accountHolder","Tên chủ tài khoản không được rỗng và tối đa 255 ký tự");
        return new FundingDtos.Details(bank,account,holder);
    }

    private static long version(JsonNode node) {
        if(node==null || !node.isIntegralNumber() || !node.canConvertToLong() || node.longValue()<0)
            throw FundingFailure.invalid("version","Version phải là số nguyên không âm");
        return node.longValue();
    }

    private static boolean bool(JsonNode node,String field) {
        if(node==null || !node.isBoolean()) throw FundingFailure.invalid(field,"Trường này phải là true hoặc false");
        return node.booleanValue();
    }

    private static String text(JsonNode node,String field) {
        if(node==null || !node.isString()) throw FundingFailure.invalid(field,"Trường này phải là chuỗi và không được để trống");
        return node.asString();
    }

    private static void object(JsonNode node,Set<String> allowed,String path) {
        if(node==null || !node.isObject()) throw FundingFailure.invalid(path,"Dữ liệu phải là JSON object");
        for(String key:node.propertyNames()) if(!allowed.contains(key))
            throw FundingFailure.invalid(key,"type".equals(key)?"Không thể thay đổi loại nguồn tiền sau khi tạo":"Không được phép gửi trường "+key);
    }

    private FundingRequests() {}
}
