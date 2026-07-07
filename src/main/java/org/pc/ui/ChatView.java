package org.pc.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import org.pc.chat.ChatMessage;
import org.pc.chat.ChatService;
import org.pc.chat.Conversation;
import org.pc.viewmodel.ChatViewModel;

public class ChatView extends BorderPane {
    private final ChatViewModel viewModel;
    private final Label titleLabel = new Label("请选择会话");
    private final Label statusLabel = new Label("准备聊天");
    private final Label errorLabel = new Label();
    private final ListView<ChatMessage> messageListView = new ListView<>();
    private final TextArea messageInput = new TextArea();

    public ChatView(ChatViewModel viewModel) {
        this.viewModel = viewModel;
        buildView();
        bindViewModel();
    }

    public ChatView() {
        this(new ChatViewModel(new ChatService()));
    }

    public void showConversation(Conversation conversation) {
        viewModel.setConversation(conversation);
        messageInput.requestFocus();
    }

    private void buildView() {
        setStyle("-fx-background-color: white; -fx-background-radius: 14; -fx-border-color: #dfe5ef; -fx-border-radius: 14;");

        VBox header = new VBox(4, titleLabel, statusLabel, errorLabel);
        header.setPadding(new Insets(18));
        titleLabel.setFont(Font.font(20));
        statusLabel.setStyle("-fx-text-fill: #6c757d;");
        errorLabel.setStyle("-fx-text-fill: #dc3545;");
        setTop(header);

        messageListView.setItems(viewModel.messages());
        messageListView.setCellFactory(listView -> new MessageCell(viewModel));
        messageListView.setPlaceholder(new Label("暂无聊天内容"));
        messageListView.setStyle("-fx-background-color: #f8fafc; -fx-control-inner-background: #f8fafc;");
        setCenter(messageListView);

        messageInput.setPromptText("输入消息，按发送保存到当前会话");
        messageInput.setPrefRowCount(2);
        messageInput.setWrapText(true);

        Button sendButton = new Button("发送");
        sendButton.setDefaultButton(true);
        sendButton.setPrefWidth(88);
        sendButton.disableProperty().bind(viewModel.sendingProperty()
                .or(viewModel.conversationProperty().isNull())
                .or(Bindings.createBooleanBinding(
                        () -> messageInput.getText() == null || messageInput.getText().trim().isEmpty(),
                        messageInput.textProperty()
                )));
        sendButton.setOnAction(event -> viewModel.sendDraftMessage());

        Button imageButton = new Button("图片");
        imageButton.disableProperty().bind(viewModel.sendingProperty().or(viewModel.conversationProperty().isNull()));
        imageButton.setOnAction(event -> chooseAndSendImage());

        HBox composer = new HBox(12, imageButton, messageInput, sendButton);
        composer.setAlignment(Pos.CENTER);
        composer.setPadding(new Insets(16));
        HBox.setHgrow(messageInput, Priority.ALWAYS);
        setBottom(composer);
    }

    private void chooseAndSendImage() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("选择图片");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "图片文件", "*.jpg", "*.jpeg", "*.png", "*.gif", "*.bmp"
        ));
        File selectedFile = fileChooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
        if (selectedFile != null) {
            viewModel.sendImage(selectedFile.toPath());
        }
    }

    private void bindViewModel() {
        messageInput.textProperty().bindBidirectional(viewModel.draftTextProperty());
        errorLabel.textProperty().bind(viewModel.errorTextProperty());
        errorLabel.visibleProperty().bind(viewModel.errorTextProperty().isNotEmpty());
        errorLabel.managedProperty().bind(errorLabel.visibleProperty());

        viewModel.conversationProperty().addListener((observable, oldValue, newValue) -> updateHeader(newValue));
        viewModel.messages().addListener((javafx.collections.ListChangeListener<ChatMessage>) change -> {
            if (!viewModel.messages().isEmpty()) {
                messageListView.scrollTo(viewModel.messages().size() - 1);
            }
        });
        updateHeader(viewModel.conversation());
    }

    private void updateHeader(Conversation conversation) {
        if (conversation == null) {
            titleLabel.setText("请选择会话");
            statusLabel.setText("准备聊天");
            return;
        }
        titleLabel.setText(conversation.title());
        statusLabel.setText("会话 ID: " + conversation.conversationId() + " · 当前用户: " + viewModel.currentDisplayName());
    }

    private static class MessageCell extends ListCell<ChatMessage> {
        private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
                .withZone(ZoneId.systemDefault());

        private final ChatViewModel viewModel;

        private MessageCell(ChatViewModel viewModel) {
            this.viewModel = viewModel;
        }

        @Override
        protected void updateItem(ChatMessage message, boolean empty) {
            super.updateItem(message, empty);
            if (empty || message == null) {
                setText(null);
                setGraphic(null);
                return;
            }

            boolean outgoing = viewModel.isOutgoing(message);
            Label sender = new Label((outgoing ? "我" : displayName(message)) + " · " + formatTime(message.createdAt()));
            sender.setStyle("-fx-text-fill: #6c757d; -fx-font-size: 11px;");

            Node content = createContent(message, outgoing);

            Label status = new Label(outgoing ? message.status().name() : "");
            status.setStyle("-fx-text-fill: #9aa3af; -fx-font-size: 10px;");
            status.setVisible(outgoing);
            status.setManaged(outgoing);

            VBox bubble = new VBox(4, sender, content, status);
            bubble.setAlignment(outgoing ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            HBox row = new HBox(bubble);
            row.setAlignment(outgoing ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            row.setPadding(new Insets(8, 14, 8, 14));
            setGraphic(row);
            setText(null);
        }

        private static Node createContent(ChatMessage message, boolean outgoing) {
            if (message.isImage()) {
                String imageSource = imageSource(message);
                if (!imageSource.isBlank()) {
                    ImageView imageView = new ImageView(new Image(imageSource, 240, 240, true, true, true));
                    imageView.setPreserveRatio(true);
                    imageView.setFitWidth(240);
                    imageView.setSmooth(true);
                    imageView.setStyle(outgoing
                            ? "-fx-background-color: #d8ecff; -fx-background-radius: 12;"
                            : "-fx-background-color: white; -fx-background-radius: 12; -fx-border-color: #e8edf4; -fx-border-radius: 12;");
                    return imageView;
                }
                return textBubble("[图片] " + message.content(), outgoing);
            }
            return textBubble(message.content(), outgoing);
        }

        private static Label textBubble(String text, boolean outgoing) {
            Label content = new Label(text);
            content.setWrapText(true);
            content.setMaxWidth(420);
            content.setPadding(new Insets(8, 12, 8, 12));
            content.setContentDisplay(ContentDisplay.TEXT_ONLY);
            content.setStyle(outgoing
                    ? "-fx-background-color: #d8ecff; -fx-background-radius: 12; -fx-text-fill: #0b2e4a;"
                    : "-fx-background-color: white; -fx-background-radius: 12; -fx-border-color: #e8edf4; -fx-border-radius: 12;");
            return content;
        }

        private static String imageSource(ChatMessage message) {
            if (message.localPath() != null && !message.localPath().isBlank()) {
                Path localPath = Path.of(message.localPath());
                if (Files.isRegularFile(localPath)) {
                    return localPath.toUri().toString();
                }
            }
            return message.remoteUrl() == null ? "" : message.remoteUrl();
        }

        private static String displayName(ChatMessage message) {
            if (message.senderName() == null || message.senderName().isBlank()) {
                return "对方";
            }
            return message.senderName();
        }

        private static String formatTime(long timestamp) {
            if (timestamp <= 0) {
                return "--:--";
            }
            return TIME_FORMATTER.format(Instant.ofEpochMilli(timestamp));
        }
    }
}
