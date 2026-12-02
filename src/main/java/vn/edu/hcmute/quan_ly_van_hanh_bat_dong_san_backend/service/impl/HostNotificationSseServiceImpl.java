package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationSseService;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@Slf4j
public class HostNotificationSseServiceImpl implements HostNotificationSseService {

    private static final long EMITTER_TIMEOUT_MS = 30L * 60L * 1000L;

    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();

    @Override
    public SseEmitter subscribe(UUID hostId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        emitters.computeIfAbsent(hostId, _ -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable cleanup = () -> removeEmitter(hostId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(_ -> cleanup.run());

        try {
            emitter.send(SseEmitter.event().name("connected").data(Map.of("status", "connected")));
        } catch (IOException ex) {
            cleanup.run();
        }
        return emitter;
    }

    @Override
    public void dispatch(UUID hostId, String eventName, Object payload) {
        List<SseEmitter> hostEmitters = emitters.get(hostId);
        if (hostEmitters == null || hostEmitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : hostEmitters) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload));
            } catch (Exception ex) {
                log.debug("Removing dead SSE emitter for host {}: {}", hostId, ex.getMessage());
                removeEmitter(hostId, emitter);
            }
        }
    }

    private void removeEmitter(UUID hostId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = emitters.get(hostId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emitters.remove(hostId, list);
            }
        }
    }
}
