package org.pc.viewmodel;

import java.util.List;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.pc.account.Account;
import org.pc.chat.ChatMessage;
import org.pc.chat.ChatService;
import org.pc.chat.Conversation;
import org.pc.chat.ConversationRepository;
import org.pc.chat.ConversationService;
import org.pc.chat.ConversationType;
import org.pc.chat.MessageRepository;
import org.pc.chat.MessageStatus;
import org.pc.chat.MessageType;
import org.pc.contact.Contact;
import org.pc.contact.ContactRepository;
import org.pc.contact.ContactService;
import org.pc.media.AttachmentService;
import org.pc.session.UserSession;
import org.pc.websocket.RealtimeWebSocketClient;

public class HomeViewModel {
    private final ChatService chatService;
    private final ConversationService conversationService;
    private final ContactService contactService;
    private final ObservableList<Conversation> conversations;
    private final ObservableList<Contact> contacts;
    private final ObjectProperty<Conversation> selectedConversation;
    private final StringProperty connectionStateText;

    public HomeViewModel(Account account) {
        this(createChatService(account));
    }

    private HomeViewModel(ChatService chatService) {
        this(chatService, new ContactService(
                chatService.realtimeClient(),
                new ContactRepository(),
                chatService.session()
        ));
    }

    public HomeViewModel(ChatService chatService, ContactService contactService) {
        this.chatService = chatService;
        this.conversationService = chatService.conversationService();
        this.contactService = contactService;
        this.conversations = FXCollections.observableArrayList();
        this.contacts = FXCollections.observableArrayList();
        this.selectedConversation = new SimpleObjectProperty<>();
        this.connectionStateText = new SimpleStringProperty("本地聊天");

        seedDefaultConversations();
        refreshConversations();
    }

    public void refreshConversations() {
        String selectedConversationId = selectedConversation.get() == null ? null : selectedConversation.get().conversationId();
        refreshConversations(selectedConversationId);
    }

    public void selectConversation(Conversation conversation) {
        if (conversation == null) {
            selectedConversation.set(null);
            return;
        }
        selectedConversation.set(conversation);
        conversationService.markAsRead(conversation.conversationId());
        refreshConversationsAfterSelection(conversation.conversationId());
    }

    public void selectFirstConversation() {
        if (!conversations.isEmpty()) {
            selectConversation(conversations.getFirst());
        }
    }

    public ChatService chatService() {
        return chatService;
    }

    public ConversationService conversationService() {
        return conversationService;
    }

    public ContactService contactService() {
        return contactService;
    }

    public ObservableList<Conversation> conversations() {
        return conversations;
    }

    public ObservableList<Contact> contacts() {
        return contacts;
    }

    public ObjectProperty<Conversation> selectedConversationProperty() {
        return selectedConversation;
    }

    public Conversation selectedConversation() {
        return selectedConversation.get();
    }

    public StringProperty connectionStateTextProperty() {
        return connectionStateText;
    }

    public String connectionStateText() {
        return connectionStateText.get();
    }

    private void refreshConversations(String selectedConversationId) {
        List<Conversation> latestConversations = conversationService.listConversations();
        conversations.setAll(latestConversations);
        if (selectedConversationId == null) {
            return;
        }
        latestConversations.stream()
                .filter(conversation -> selectedConversationId.equals(conversation.conversationId()))
                .findFirst()
                .ifPresent(selectedConversation::set);
    }

    private void refreshConversationsAfterSelection(String selectedConversationId) {
        if (Platform.isFxApplicationThread()) {
            Platform.runLater(() -> refreshConversations(selectedConversationId));
            return;
        }
        refreshConversations(selectedConversationId);
    }

    private void seedDefaultConversations() {
        if (!conversationService.listConversations().isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        seedConversation("1001", "系统通知", "SIP 已注册，可开始聊天", now - 180_000L);
        seedConversation("1002", "测试联系人", "你好，欢迎使用 SIPVOIP", now - 120_000L);
        seedConversation("1003", "技术支持", "有问题可以在这里留言", now - 60_000L);
    }

    private void seedConversation(String conversationId, String title, String preview, long createdAt) {
        conversationService.ensureConversation(conversationId, ConversationType.SINGLE, title);
        chatService.receiveMessage(new ChatMessage(
                "welcome-" + conversationId,
                "",
                conversationId,
                0L,
                title,
                MessageType.TEXT,
                preview,
                "",
                "",
                "",
                MessageStatus.SENT,
                createdAt,
                createdAt
        ));
    }

    private static ChatService createChatService(Account account) {
        String username = account == null || account.username() == null || account.username().isBlank()
                ? "anonymous"
                : account.username();
        UserSession session = new UserSession(stableUserId(username), username, username, "", null);
        RealtimeWebSocketClient realtimeClient = new RealtimeWebSocketClient(session);
        MessageRepository messageRepository = new MessageRepository();
        ConversationRepository conversationRepository = new ConversationRepository();
        ConversationService conversationService = new ConversationService(conversationRepository, messageRepository, realtimeClient);
        return new ChatService(realtimeClient, messageRepository, conversationService, new AttachmentService(realtimeClient), session);
    }

    private static long stableUserId(String username) {
        return Integer.toUnsignedLong(username.hashCode()) + 1L;
    }
}
