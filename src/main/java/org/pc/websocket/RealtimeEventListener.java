package org.pc.websocket;

import org.common.websocket.WsEnvelope;

public interface RealtimeEventListener {
    String eventType();

    void onEvent(WsEnvelope envelope);
}
