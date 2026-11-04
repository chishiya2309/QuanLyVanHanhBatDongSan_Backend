package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation;

import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PhoneNumbers;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ProfileFailure;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ProfileMessages.*;

@Component
public class ProfilePatchValidator {
    private static final Set<String> TARGETS = Set.of("id", "accountId", "hostId", "customerId", "profileId");
    private static final Set<String> ADMIN_FIELDS = Set.of("fullName", "phoneNumber");
    private static final Set<String> HOST_FIELDS = Set.of("businessName", "phoneNumber", "officeAddress", "removeLogo");

    public PersonalProfilePatch validate(ProfileUpdateRequest request, AccountRole role) {
        if (role == AccountRole.CUSTOMER) throw new ProfileFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        if (request == null) throw new ProfileFailure(HttpStatus.BAD_REQUEST, FIELD_PROTECTED);
        var fields = request.fields();
        if (fields.keySet().stream().anyMatch(TARGETS::contains)) throw new ProfileFailure(HttpStatus.FORBIDDEN, FORBIDDEN);
        if (fields.containsKey("email") || fields.containsKey("businessEmail"))
            throw new ProfileFailure(HttpStatus.BAD_REQUEST, EMAIL_PROTECTED, Map.of("email", EMAIL_PROTECTED));
        var allowed = role == AccountRole.ADMIN ? ADMIN_FIELDS : HOST_FIELDS;
        for (String field : fields.keySet()) if (!allowed.contains(field))
            throw new ProfileFailure(HttpStatus.BAD_REQUEST, FIELD_PROTECTED, Map.of(field, FIELD_PROTECTED));
        return role == AccountRole.ADMIN ? admin(fields) : host(fields);
    }

    private AdminProfileUpdateRequest admin(Map<String, JsonNode> fields) {
        var name = text(fields, "fullName");
        var phone = text(fields, "phoneNumber");
        Map<String, String> errors = new LinkedHashMap<>();
        required(name, "fullName", NAME_REQUIRED, errors);
        phone(phone, false, errors);
        reject(errors);
        return new AdminProfileUpdateRequest(name, phone);
    }

    private HostProfileUpdateRequest host(Map<String, JsonNode> fields) {
        var name = text(fields, "businessName");
        var phone = text(fields, "phoneNumber");
        var address = text(fields, "officeAddress");
        Map<String, String> errors = new LinkedHashMap<>();
        required(name, "businessName", HOST_NAME_REQUIRED, errors);
        phone(phone, true, errors);
        reject(errors);
        JsonNode remove = fields.get("removeLogo");
        if (remove != null && !remove.isBoolean())
            throw new ProfileFailure(HttpStatus.BAD_REQUEST, FIELD_PROTECTED, Map.of("removeLogo", FIELD_PROTECTED));
        return new HostProfileUpdateRequest(name, phone, address, remove != null && remove.booleanValue());
    }

    private PatchField<String> text(Map<String, JsonNode> fields, String name) {
        JsonNode node = fields.get(name);
        if (node == null) return new PatchField<>(false, null);
        if (node.isNull()) return new PatchField<>(true, null);
        if (!node.isString()) throw new ProfileFailure(HttpStatus.BAD_REQUEST, FIELD_PROTECTED, Map.of(name, FIELD_PROTECTED));
        String value = name.equals("phoneNumber") ? PhoneNumbers.normalize(node.asString()) : node.asString().trim();
        if ((name.equals("fullName") || name.equals("businessName")) && value.length() > 255)
            throw new ProfileFailure(HttpStatus.BAD_REQUEST, FIELD_PROTECTED, Map.of(name, FIELD_PROTECTED));
        return new PatchField<>(true, value);
    }

    private void required(PatchField<String> field, String name, String message, Map<String, String> errors) {
        if (field.present() && (field.value() == null || field.value().isBlank())) errors.put(name, message);
    }

    private void phone(PatchField<String> phone, boolean required, Map<String, String> errors) {
        if (!phone.present()) return;
        if (required) required(phone, "phoneNumber", PHONE_REQUIRED, errors);
        if (!errors.containsKey("phoneNumber") && phone.value() != null && !PhoneNumbers.isValid(phone.value()))
            errors.put("phoneNumber", PHONE_INVALID);
    }

    private void reject(Map<String, String> errors) {
        if (!errors.isEmpty()) throw new ProfileFailure(HttpStatus.BAD_REQUEST, errors.values().iterator().next(), errors);
    }
}
