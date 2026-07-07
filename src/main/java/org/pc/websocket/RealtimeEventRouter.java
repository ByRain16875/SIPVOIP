package org.pc.websocket;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.common.websocket.WsEnvelope;

public class RealtimeEventRouter {
    public static final String WILDCARD_EVENT_TYPE = "*";

    private final Map<String, List<RealtimeEventListener>> listeners = new ConcurrentHashMap<>();

    public void register(String eventType, RealtimeEventListener listener) {
        Objects.requireNonNull(listener, "listener");
        String normalizedEventType = normalizeEventType(eventType == null || eventType.isBlank() ? listener.eventType() : eventType);
        listeners.computeIfAbsent(normalizedEventType, ignored -> new CopyOnWriteArrayList<>()).add(listener);
    }

    public void unregister(String eventType, RealtimeEventListener listener) {
        if (listener == null) {
            return;
        }

        String normalizedEventType = normalizeEventType(eventType == null || eventType.isBlank() ? listener.eventType() : eventType);
        List<RealtimeEventListener> eventListeners = listeners.get(normalizedEventType);
        if (eventListeners == null) {
            return;
        }

        eventListeners.remove(listener);
        if (eventListeners.isEmpty()) {
            listeners.remove(normalizedEventType, eventListeners);
        }
    }

    public void route(String rawMessage) {
        route(WsEnvelope.parse(rawMessage));
    }

    public void route(WsEnvelope envelope) {
        Objects.requireNonNull(envelope, "envelope");
        notifyListeners(envelope);
    }

    private void notifyListeners(WsEnvelope envelope) {
        notifyEventType(envelope.eventType(), envelope);
        if (!WILDCARD_EVENT_TYPE.equals(envelope.eventType())) {
            notifyEventType(WILDCARD_EVENT_TYPE, envelope);
        }
    }

    private void notifyEventType(String eventType, WsEnvelope envelope) {
        List<RealtimeEventListener> eventListeners = listeners.get(normalizeEventType(eventType));
        if (eventListeners == null) {
            return;
        }

        for (RealtimeEventListener listener : eventListeners) {
            try {
                listener.onEvent(envelope);
            } catch (RuntimeException exception) {
                System.err.println("Realtime event listener failed: " + exception.getMessage());
            }
        }
    }

    private static String normalizeEventType(String eventType) {
        return eventType == null || eventType.isBlank() ? WILDCARD_EVENT_TYPE : eventType.trim();
    }
}
