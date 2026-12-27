package com.tomato.live.tracking;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TrackingHub {
    private final Map<String, Set<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    public SseEmitter subscribe(String orderId) {
        SseEmitter emitter = new SseEmitter(0L);
        subscribers.computeIfAbsent(orderId, k -> ConcurrentHashMap.newKeySet()).add(emitter);
        emitter.onCompletion(() -> remove(orderId, emitter)); emitter.onTimeout(() -> remove(orderId, emitter)); emitter.onError(e -> remove(orderId, emitter));
        try { emitter.send(SseEmitter.event().name("connected").data(Map.of("order_id",orderId))); } catch (IOException e) { remove(orderId,emitter); }
        return emitter;
    }
    public void publish(String orderId, String event, Object data) {
        Set<SseEmitter> set = subscribers.getOrDefault(orderId, Set.of());
        for (SseEmitter emitter : set) try { emitter.send(SseEmitter.event().name(event).data(data)); } catch (IOException ex) { remove(orderId,emitter); }
    }
    private void remove(String id,SseEmitter emitter) { Set<SseEmitter> set=subscribers.get(id); if(set!=null){set.remove(emitter);if(set.isEmpty())subscribers.remove(id);} }
}
