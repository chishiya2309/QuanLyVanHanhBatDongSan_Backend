package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetState;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AssetFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.AssetSearchQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Money;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AssetMessages.*;

public final class AssetInputValidator {
    public record Values(String name, Money value, String note) {}

    public static Values info(String name, BigDecimal amount, String note) {
        var errors = new LinkedHashMap<String, String>();
        name = normalize(name);
        if (name == null) errors.put("name", NAME_REQUIRED);
        else if (name.length() > 255) errors.put("name", NAME_TOO_LONG);
        Money money = null;
        try { if (amount != null) money = new Money(amount); }
        catch (IllegalArgumentException | ArithmeticException _) { /* report the public field error below */ }
        if (money == null) errors.put("purchaseValue", VALUE_INVALID);
        note = note(note, errors);
        if (!errors.isEmpty()) throw AssetFailure.validation(errors);
        return new Values(name, money, note);
    }

    public static String inspection(AssetState condition, String note) {
        var errors = new LinkedHashMap<String, String>();
        if (condition == null) errors.put("condition", CONDITION_INVALID);
        note = note(note, errors);
        if (!errors.isEmpty()) throw AssetFailure.validation(errors);
        return note;
    }

    public static AssetSearchQuery search(AssetSearchQuery query) {
        var errors = new LinkedHashMap<String, String>();
        if (query.page() < 0) errors.put("page", PAGE_INVALID);
        if (query.size() < 1 || query.size() > 100) errors.put("size", SIZE_INVALID);
        String q = normalize(query.q());
        if (q != null && q.length() > 200) errors.put("q", QUERY_TOO_LONG);
        if (!errors.isEmpty()) throw AssetFailure.validation(errors);
        return new AssetSearchQuery(query.page(), query.size(), q);
    }

    private static String note(String note, Map<String, String> errors) {
        note = normalize(note);
        if (note != null && note.length() > 2000) errors.put("note", NOTE_TOO_LONG);
        return note;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private AssetInputValidator() {}
}
