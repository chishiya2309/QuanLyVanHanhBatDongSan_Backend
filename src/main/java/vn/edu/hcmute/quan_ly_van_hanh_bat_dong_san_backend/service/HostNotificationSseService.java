package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

public interface HostNotificationSseService {

    SseEmitter subscribe(UUID hostId);

    void dispatch(UUID hostId, String eventName, Object payload);
}
