package org.pc.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import org.pc.contact.Contact;
import org.pc.contact.ContactRequest;
import org.pc.viewmodel.ContactViewModel;

public class ContactView extends BorderPane {
    private final ContactViewModel viewModel;
    private final ListView<Contact> contactListView = new ListView<>();
    private final TextField searchField = new TextField();
    private final Button addContactButton = new Button("添加联系人");
    private final Button createGroupButton = new Button("发起群聊");
    private final ListView<ContactRequest> requestListView = new ListView<>();
    private final Label statusLabel = new Label();

    public ContactView(ContactViewModel viewModel) {
        this.viewModel = viewModel;
        buildView();
        bindViewModel();
    }

    private void buildView() {
        setPadding(new Insets(18));
        setStyle("-fx-background-color: white; -fx-background-radius: 14; -fx-border-color: #dfe5ef; -fx-border-radius: 14;");

        Label title = new Label("联系人");
        title.setFont(Font.font(18));
        searchField.setPromptText("搜索联系人");
        HBox actions = new HBox(8, addContactButton, createGroupButton);
        actions.setAlignment(Pos.CENTER_LEFT);
        createGroupButton.setDisable(true);

        VBox header = new VBox(10, title, searchField, actions, statusLabel);
        header.setPadding(new Insets(0, 0, 12, 0));
        statusLabel.setStyle("-fx-text-fill: #6c757d; -fx-font-size: 12px;");

        contactListView.setPlaceholder(new Label("暂无联系人"));
        contactListView.setCellFactory(listView -> new ContactCell());
        VBox.setVgrow(contactListView, Priority.ALWAYS);

        Label requestTitle = new Label("好友申请");
        requestTitle.setFont(Font.font(16));
        requestListView.setPlaceholder(new Label("暂无待处理申请"));
        requestListView.setCellFactory(listView -> new RequestCell(viewModel));
        requestListView.setPrefHeight(180);

        VBox content = new VBox(12, header, contactListView, requestTitle, requestListView);
        VBox.setVgrow(contactListView, Priority.ALWAYS);
        setCenter(content);
    }

    private void bindViewModel() {
        contactListView.setItems(viewModel.contacts());
        requestListView.setItems(viewModel.pendingRequests());
        statusLabel.textProperty().bind(viewModel.errorTextProperty());
        searchField.textProperty().addListener((observable, oldValue, newValue) -> viewModel.search(newValue));
        addContactButton.disableProperty().bind(viewModel.sendingProperty());
        addContactButton.setOnAction(event -> showAddContactDialog());
        contactListView.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                openChat(contactListView.getSelectionModel().getSelectedItem());
            }
        });
    }

    private void showAddContactDialog() {
        Dialog<AddContactInput> dialog = new Dialog<>();
        dialog.setTitle("添加联系人");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField usernameField = new TextField();
        usernameField.setPromptText("对方用户名");
        TextArea remarkArea = new TextArea();
        remarkArea.setPromptText("验证信息 / 备注");
        remarkArea.setPrefRowCount(3);
        VBox form = new VBox(10, new Label("用户名"), usernameField, new Label("备注"), remarkArea);
        form.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(form);
        dialog.setResultConverter(buttonType -> buttonType == ButtonType.OK
                ? new AddContactInput(usernameField.getText(), remarkArea.getText())
                : null);

        dialog.showAndWait().ifPresent(input -> sendContactRequest(input.targetUsername(), input.remark()));
    }

    private void sendContactRequest(String targetUsername, String remark) {
        viewModel.sendAddRequest(targetUsername, remark);
    }

    private void acceptRequest(ContactRequest request) {
        viewModel.accept(request);
    }

    private void rejectRequest(ContactRequest request) {
        viewModel.reject(request);
    }

    private void openChat(Contact contact) {
        if (contact != null) {
            viewModel.setStatusText("打开会话: " + contact.displayTitle());
        }
    }

    private record AddContactInput(String targetUsername, String remark) {
    }

    private static class ContactCell extends ListCell<Contact> {
        @Override
        protected void updateItem(Contact contact, boolean empty) {
            super.updateItem(contact, empty);
            if (empty || contact == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            Label title = new Label(contact.displayTitle());
            title.setStyle("-fx-font-weight: bold; -fx-text-fill: #212529;");
            Label subtitle = new Label(contact.username());
            subtitle.setStyle("-fx-text-fill: #6c757d; -fx-font-size: 12px;");
            VBox content = new VBox(4, title, subtitle);
            content.setPadding(new Insets(8));
            setGraphic(content);
            setText(null);
        }
    }

    private class RequestCell extends ListCell<ContactRequest> {
        private final ContactViewModel viewModel;

        private RequestCell(ContactViewModel viewModel) {
            this.viewModel = viewModel;
        }

        @Override
        protected void updateItem(ContactRequest request, boolean empty) {
            super.updateItem(request, empty);
            if (empty || request == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            Label title = new Label(request.fromUsername());
            title.setStyle("-fx-font-weight: bold;");
            Label remark = new Label(request.remark().isBlank() ? "请求添加你为联系人" : request.remark());
            remark.setWrapText(true);
            remark.setStyle("-fx-text-fill: #6c757d; -fx-font-size: 12px;");
            Button acceptButton = new Button("同意");
            Button rejectButton = new Button("拒绝");
            acceptButton.setOnAction(event -> acceptRequest(request));
            rejectButton.setOnAction(event -> rejectRequest(request));
            HBox buttons = new HBox(8, acceptButton, rejectButton);
            VBox content = new VBox(6, title, remark, buttons);
            content.setPadding(new Insets(8));
            setGraphic(content);
            setText(null);
        }
    }
}
