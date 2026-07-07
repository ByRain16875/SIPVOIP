package org.pc.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import org.pc.chat.ChatMessage;
import org.pc.chat.Conversation;
import org.pc.session.AppContext;
import org.pc.session.UserSession;
import org.pc.viewmodel.ChatViewModel;
import org.pc.viewmodel.CallViewModel;
import org.pc.viewmodel.ContactViewModel;
import org.pc.viewmodel.HomeViewModel;

public class HomeView extends BorderPane {
    private final AppContext appContext;
    private final HomeViewModel viewModel;
    private final ChatViewModel chatViewModel;
    private final CallViewModel callViewModel;
    private final ContactViewModel contactViewModel;
    private final ChatView chatView;
    private final CallView callView;
    private final ContactView contactView;
    private final ListView<Conversation> conversationListView = new ListView<>();

    public HomeView(AppContext appContext) {
        this.appContext = appContext;
        this.viewModel = new HomeViewModel(appContext.chatService(), appContext.contactService());
        this.chatViewModel = new ChatViewModel(appContext.chatService());
        this.callViewModel = new CallViewModel(appContext.callService());
        this.contactViewModel = new ContactViewModel(appContext.contactService());
        this.chatView = new ChatView(chatViewModel);
        this.callView = new CallView(callViewModel);
        this.contactView = new ContactView(contactViewModel);
        buildView();
        bindViewModel();
    }

    private void buildView() {
        setPadding(new Insets(16));
        setStyle("-fx-background-color: #eef2f7;");

        Label title = new Label("聊天会话");
        title.setFont(Font.font(20));
        Label subtitle = new Label("当前账号: " + currentUsername());
        subtitle.setStyle("-fx-text-fill: #6c757d;");
        Label connectionState = new Label();
        connectionState.textProperty().bind(viewModel.connectionStateTextProperty());
        connectionState.setStyle("-fx-text-fill: #198754; -fx-font-size: 11px;");

        conversationListView.setItems(viewModel.conversations());
        conversationListView.setCellFactory(listView -> new ConversationCell());
        conversationListView.setPlaceholder(new Label("暂无会话"));
        conversationListView.setStyle("-fx-background-color: transparent; -fx-control-inner-background: transparent;");
        VBox.setVgrow(conversationListView, Priority.ALWAYS);

        VBox leftPanel = new VBox(12, title, subtitle, connectionState, conversationListView);
        leftPanel.setPadding(new Insets(18));
        leftPanel.setPrefWidth(280);
        leftPanel.setMinWidth(240);
        leftPanel.setMaxWidth(320);
        leftPanel.setStyle("-fx-background-color: white; -fx-background-radius: 14; -fx-border-color: #dfe5ef; -fx-border-radius: 14;");

        setLeft(leftPanel);
        BorderPane mainPanel = new BorderPane();
        mainPanel.setCenter(chatView);
        mainPanel.setBottom(callView);
        mainPanel.setRight(contactView);
        contactView.setPrefWidth(300);
        BorderPane.setMargin(callView, new Insets(16, 0, 0, 0));
        BorderPane.setMargin(contactView, new Insets(0, 0, 0, 16));
        setCenter(mainPanel);
        BorderPane.setMargin(mainPanel, new Insets(0, 0, 0, 16));
    }

    private void bindViewModel() {
        chatViewModel.setConversationChangedHandler(viewModel::refreshConversations);
        conversationListView.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null && !sameConversation(newValue, viewModel.selectedConversation())) {
                viewModel.selectConversation(newValue);
            }
        });
        viewModel.selectedConversationProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue == null) {
                return;
            }
            if (!sameConversation(newValue, conversationListView.getSelectionModel().getSelectedItem())) {
                conversationListView.getSelectionModel().select(newValue);
            }
            chatView.showConversation(newValue);
        });
        viewModel.selectFirstConversation();
    }

    private static boolean sameConversation(Conversation first, Conversation second) {
        if (first == second) {
            return true;
        }
        if (first == null || second == null) {
            return false;
        }
        return first.conversationId().equals(second.conversationId());
    }

    private String currentUsername() {
        return appContext.sessionManager()
                .currentSession()
                .map(UserSession::username)
                .orElse("anonymous");
    }

    private static class ConversationCell extends ListCell<Conversation> {
        private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
                .withZone(ZoneId.systemDefault());

        @Override
        protected void updateItem(Conversation conversation, boolean empty) {
            super.updateItem(conversation, empty);
            if (empty || conversation == null) {
                setText(null);
                setGraphic(null);
                return;
            }

            Label title = new Label(titleText(conversation));
            title.setStyle("-fx-font-weight: bold; -fx-text-fill: #212529;");
            Label preview = new Label(previewText(conversation.lastMessage()));
            preview.setMaxWidth(210);
            preview.setStyle("-fx-text-fill: #6c757d;");
            Label time = new Label(timeText(conversation));
            time.setStyle("-fx-text-fill: #9aa3af; -fx-font-size: 11px;");

            VBox content = new VBox(4, title, preview, time);
            content.setPadding(new Insets(10));
            setGraphic(content);
            setText(null);
        }

        private static String titleText(Conversation conversation) {
            String unreadText = conversation.unreadCount() > 0 ? " (" + conversation.unreadCount() + ")" : "";
            return conversation.title() + unreadText;
        }

        private static String previewText(ChatMessage message) {
            if (message == null || message.content() == null || message.content().isBlank()) {
                return "暂无消息";
            }
            return message.content();
        }

        private static String timeText(Conversation conversation) {
            long updatedAt = conversation.updatedAt();
            if (updatedAt <= 0) {
                return "--:--";
            }
            return TIME_FORMATTER.format(Instant.ofEpochMilli(updatedAt));
        }
    }
}
