package org.pc.ui;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.pc.call.CallSession;
import org.pc.call.CallState;
import org.pc.call.CallType;
import org.pc.viewmodel.CallViewModel;

public class CallView extends VBox {
    private final CallViewModel viewModel;
    private final TextField targetUserIdField = new TextField();
    private final Label remoteLabel = new Label("未选择通话对象");
    private final Label statusLabel = new Label();
    private final Label durationLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button audioCallButton = new Button("语音呼叫");
    private final Button videoCallButton = new Button("视频呼叫");
    private final Button acceptButton = new Button("接听");
    private final Button rejectButton = new Button("拒接");
    private final Button hangupButton = new Button("挂断");
    private final Button muteButton = new Button("静音");
    private final Button cameraButton = new Button("关闭摄像头");

    public CallView(CallViewModel viewModel) {
        this.viewModel = viewModel;
        buildView();
        bindViewModel();
    }

    private void buildView() {
        setSpacing(10);
        setPadding(new Insets(14));
        setStyle("-fx-background-color: white; -fx-background-radius: 14; -fx-border-color: #dfe5ef; -fx-border-radius: 14;");

        Label title = new Label("音视频通话");
        title.setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");

        targetUserIdField.setPromptText("对方 SIP 用户 ID，例如 1002");
        HBox.setHgrow(targetUserIdField, Priority.ALWAYS);

        HBox dialRow = new HBox(8, targetUserIdField, audioCallButton, videoCallButton);
        dialRow.setAlignment(Pos.CENTER_LEFT);

        statusLabel.textProperty().bind(viewModel.statusTextProperty());
        durationLabel.textProperty().bind(viewModel.durationTextProperty());
        durationLabel.setStyle("-fx-font-family: monospace; -fx-font-size: 18px;");
        remoteLabel.setStyle("-fx-text-fill: #6c757d;");
        errorLabel.textProperty().bind(viewModel.errorTextProperty());
        errorLabel.setStyle("-fx-text-fill: #dc3545;");

        HBox stateRow = new HBox(16, statusLabel, durationLabel, remoteLabel);
        stateRow.setAlignment(Pos.CENTER_LEFT);

        HBox actionRow = new HBox(8, acceptButton, rejectButton, hangupButton, muteButton, cameraButton);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(title, dialRow, stateRow, actionRow, errorLabel);
    }

    private void bindViewModel() {
        audioCallButton.disableProperty().bind(viewModel.busyProperty().or(viewModel.currentCallProperty().isNotNull()));
        videoCallButton.disableProperty().bind(viewModel.busyProperty().or(viewModel.currentCallProperty().isNotNull()));
        hangupButton.disableProperty().bind(viewModel.currentCallProperty().isNull());
        muteButton.disableProperty().bind(viewModel.currentCallProperty().isNull());
        acceptButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> !isIncoming(viewModel.currentCall()),
                viewModel.currentCallProperty()
        ));
        rejectButton.disableProperty().bind(acceptButton.disableProperty());
        cameraButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> viewModel.currentCall() == null || viewModel.currentCall().type() != CallType.VIDEO,
                viewModel.currentCallProperty()
        ));

        muteButton.textProperty().bind(Bindings.when(viewModel.mutedProperty()).then("取消静音").otherwise("静音"));
        cameraButton.textProperty().bind(Bindings.when(viewModel.cameraEnabledProperty()).then("关闭摄像头").otherwise("开启摄像头"));

        audioCallButton.setOnAction(event -> startAudioCall());
        videoCallButton.setOnAction(event -> startVideoCall());
        acceptButton.setOnAction(event -> viewModel.accept());
        rejectButton.setOnAction(event -> viewModel.reject());
        hangupButton.setOnAction(event -> viewModel.hangup());
        muteButton.setOnAction(event -> viewModel.toggleMute());
        cameraButton.setOnAction(event -> viewModel.toggleCamera());

        viewModel.currentCallProperty().addListener((observable, oldValue, newValue) -> updateRemoteLabel(newValue));
        updateRemoteLabel(viewModel.currentCall());
    }

    private void startAudioCall() {
        Long targetUserId = targetUserId();
        if (targetUserId != null) {
            viewModel.startAudioCall(targetUserId);
        }
    }

    private void startVideoCall() {
        Long targetUserId = targetUserId();
        if (targetUserId != null) {
            viewModel.startVideoCall(targetUserId);
        }
    }

    private Long targetUserId() {
        String text = targetUserIdField.getText();
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            long targetUserId = Long.parseLong(text.trim());
            return targetUserId > 0L ? targetUserId : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void updateRemoteLabel(CallSession callSession) {
        if (callSession == null) {
            remoteLabel.setText("未选择通话对象");
            return;
        }
        if (!callSession.remoteUri().isBlank()) {
            remoteLabel.setText(callSession.remoteUri());
            return;
        }
        long peerId = callSession.calleeId() > 0L ? callSession.calleeId() : callSession.callerId();
        remoteLabel.setText(peerId > 0L ? "用户 " + peerId : callSession.sipCallId());
    }

    private static boolean isIncoming(CallSession callSession) {
        return callSession != null && callSession.state() == CallState.INCOMING;
    }
}
