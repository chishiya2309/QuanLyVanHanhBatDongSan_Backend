package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerLookupDtos.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CustomerFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.CustomerHostAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerLookupService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.validation.CustomerInputValidator;
import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class CustomerLookupServiceImpl implements CustomerLookupService {
    private final CustomerLookupRepository repository;
    private final AuthSessionRepository sessions;
    private final CustomerInputValidator input;
    private final Clock clock;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Override public LookupPage search(CustomerLookupQuery query) {
        UUID hostId = CustomerHostAccess.requireHost(sessions, clock).getId();
        query = normalize(query);
        LocalDate today = clock.instant().atZone(BUSINESS_ZONE).toLocalDate();
        repository.requireRoom(hostId, query.roomId());
        repository.validateCandidates(hostId, query, today);
        long total = repository.count(hostId, query, today);
        int totalPages = (int) Math.min(Integer.MAX_VALUE, total / query.size() + (total % query.size() == 0 ? 0 : 1));
        boolean reset = query.page() > 0 && (long) query.page() * query.size() >= total;
        int page = reset ? 0 : query.page();
        var content = repository.page(hostId, query, today, page);
        return new LookupPage(content, page, query.size(), total, totalPages, page == 0,
                (long) page + 1 >= totalPages, query.page(), reset);
    }

    @Override public RentalHistory history(UUID customerId) {
        UUID hostId = CustomerHostAccess.requireHost(sessions, clock).getId();
        CustomerInputValidator.id(customerId, "customerId");
        LocalDate today = clock.instant().atZone(BUSINESS_ZONE).toLocalDate();
        repository.requireCustomer(hostId, customerId);
        repository.validateCustomer(hostId, customerId, today);
        return new RentalHistory(customerId, repository.history(hostId, customerId, today));
    }

    private CustomerLookupQuery normalize(CustomerLookupQuery query) {
        if (query == null) throw CustomerFailure.validation(Map.of());
        if (query.mode() == null) throw CustomerFailure.validation(Map.of("mode", "Chế độ tra cứu không hợp lệ"));
        var normalized = input.search(new CustomerSearchQuery(query.page(), query.size(), query.q()));
        return new CustomerLookupQuery(normalized.page(), normalized.size(), normalized.q(), query.roomId(), query.mode());
    }
}
