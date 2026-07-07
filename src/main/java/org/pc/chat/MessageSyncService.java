package org.pc.chat;

import org.pc.websocket.RealtimeWebSocketClient;

public class MessageSyncService {
    private RealtimeWebSocketClient realtimeClient;
    private MessageRepository messageRepository;
    private ConversationRepository conversationRepository;
    private volatile boolean syncing;
}
