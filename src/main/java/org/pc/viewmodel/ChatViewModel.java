package org.pc.viewmodel;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.pc.chat.ChatMessage;
import org.pc.chat.ChatService;
import org.pc.chat.Conversation;

public class ChatViewModel {
    private static final int HISTORY_LIMIT = 100;

    private final ChatService chatService;
    private final ObjectProperty<Conversation> conversation;
    private final ObservableList<ChatMessage> messages;
    private final BooleanProperty sending;
    private final StringProperty draftText;
    private final StringProperty errorText;
    private Runnable conversationChangedHandler;

    public ChatViewModel(ChatService chatService) {
        this.chatService = Objects.requireNonNull(chatService, "chatService");
        this.conversation = new SimpleObjectProperty<>();
        this.messages = FXCollections.observableArrayList();
        this.sending = new SimpleBooleanProperty(false);
        this.draftText = new SimpleStringProperty("");
        this.errorText = new SimpleStringProperty("");
    }

    public void setConversation(Conversation conversation) {
        this.conversation.set(conversation);
        draftText.set("");
        errorText.set("");
        loadLocalMessages();
    }

    public void loadLocalMessages() {
        Conversation currentConversation = conversation.get();
        if (currentConversation == null) {
            messages.clear();
            return;
        }
        List<ChatMessage> loadedMessages = new ArrayList<>(chatService.loadHistory(
                currentConversation.conversationId(),
                HISTORY_LIMIT,
                0L
        ));
        Collections.reverse(loadedMessages);
        messages.setAll(loadedMessages);
    }

    public void sendDraftMessage() {
        Conversation currentConversation = conversation.get();
        String content = draftText.get() == null ? "" : draftText.get().trim();
        if (currentConversation == null || content.isBlank() || sending.get()) {
            return;
        }

        sending.set(true);
        errorText.set("");
        chatService.sendTextMessage(currentConversation.conversationId(), content)
                .whenComplete((message, exception) -> runOnFxThread(() -> {
                    sending.set(false);
                    if (exception != null) {
                        errorText.set(exception.getMessage() == null ? "消息发送失败" : exception.getMessage());
                        return;
                    }
                    draftText.set("");
                    loadLocalMessages();
                    if (conversationChangedHandler != null) {
                        conversationChangedHandler.run();
                    }
                }));
    }

    public void sendImage(Path imagePath) {
        Conversation currentConversation = conversation.get();
        if (currentConversation == null || imagePath == null || sending.get()) {
            return;
        }

        sending.set(true);
        errorText.set("");
        chatService.sendImageMessage(currentConversation.conversationId(), imagePath)
                .whenComplete((message, exception) -> runOnFxThread(() -> {
                    sending.set(false);
                    if (exception != null) {
                        errorText.set(exception.getMessage() == null ? "图片发送失败" : exception.getMessage());
                        return;
                    }
                    loadLocalMessages();
                    if (conversationChangedHandler != null) {
                        conversationChangedHandler.run();
                    }
                }));
    }

    public boolean isOutgoing(ChatMessage message) {
        return message != null && message.isOutgoing(chatService.session().userId());
    }

    public String currentDisplayName() {
        return chatService.session().displayName();
    }

    public void setConversationChangedHandler(Runnable conversationChangedHandler) {
        this.conversationChangedHandler = conversationChangedHandler;
    }

    public ChatService chatService() {
        return chatService;
    }

    public ObjectProperty<Conversation> conversationProperty() {
        return conversation;
    }

    public Conversation conversation() {
        return conversation.get();
    }

    public ObservableList<ChatMessage> messages() {
        return messages;
    }

    public BooleanProperty sendingProperty() {
        return sending;
    }

    public boolean sending() {
        return sending.get();
    }

    public StringProperty draftTextProperty() {
        return draftText;
    }

    public String draftText() {
        return draftText.get();
    }

    public StringProperty errorTextProperty() {
        return errorText;
    }

    public String errorText() {
        return errorText.get();
    }

    private static void runOnFxThread(Runnable runnable) {
        if (Platform.isFxApplicationThread()) {
            runnable.run();
        } else {
            Platform.runLater(runnable);
        }
    }
}
