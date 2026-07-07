package org.pc.ui;

import java.util.List;
import java.util.function.Consumer;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;

public class ChatSessionView extends VBox {
    private final Consumer<ChatSession> selectionHandler;
    private final ListView<ChatSession> sessionListView = new ListView<>();

    public ChatSessionView(Consumer<ChatSession> selectionHandler) {
        this.selectionHandler = selectionHandler;
        buildView();
    }

    public void selectFirstSession() {
        if (!sessionListView.getItems().isEmpty()) {
            sessionListView.getSelectionModel().selectFirst();
        }
    }

    private void buildView() {
        setSpacing(12);
        setPadding(new Insets(18));
        setStyle("-fx-background-color: white; -fx-background-radius: 14; -fx-border-color: #dfe5ef; -fx-border-radius: 14;");

        Label title = new Label("聊天会话");
        title.setFont(Font.font(20));
        Label subtitle = new Label("选择左侧会话查看聊天内容");
        subtitle.setStyle("-fx-text-fill: #6c757d;");

        sessionListView.setItems(FXCollections.observableArrayList(defaultSessions()));
        sessionListView.setCellFactory(listView -> new ChatSessionCell());
        sessionListView.setStyle("-fx-background-color: transparent; -fx-control-inner-background: transparent;");
        VBox.setVgrow(sessionListView, Priority.ALWAYS);
        sessionListView.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null) {
                selectionHandler.accept(newValue);
            }
        });

        getChildren().addAll(title, subtitle, sessionListView);
    }

    private List<ChatSession> defaultSessions() {
        return List.of(
                new ChatSession("1001", "系统通知", "SIP 已注册，可开始聊天", "刚刚"),
                new ChatSession("1002", "测试联系人", "你好，欢迎使用 SIPVOIP", "09:30"),
                new ChatSession("1003", "技术支持", "有问题可以在这里留言", "昨天")
        );
    }

    public record ChatSession(String id, String title, String preview, String time) {
    }

    private static class ChatSessionCell extends ListCell<ChatSession> {
        @Override
        protected void updateItem(ChatSession session, boolean empty) {
            super.updateItem(session, empty);
            if (empty || session == null) {
                setText(null);
                setGraphic(null);
                return;
            }

            Label title = new Label(session.title());
            title.setStyle("-fx-font-weight: bold; -fx-text-fill: #212529;");
            Label preview = new Label(session.preview());
            preview.setMaxWidth(190);
            preview.setStyle("-fx-text-fill: #6c757d;");
            Label time = new Label(session.time());
            time.setStyle("-fx-text-fill: #9aa3af; -fx-font-size: 11px;");

            VBox content = new VBox(4, title, preview, time);
            content.setPadding(new Insets(10));
            setGraphic(content);
            setText(null);
        }
    }
}
