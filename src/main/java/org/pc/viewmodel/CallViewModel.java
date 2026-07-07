package org.pc.viewmodel;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.util.Duration;
import org.pc.call.CallService;
import org.pc.call.CallSession;
import org.pc.call.CallState;

public class CallViewModel {
    private final CallService callService;
    private final ObjectProperty<CallSession> currentCall = new SimpleObjectProperty<>();
    private final BooleanProperty muted = new SimpleBooleanProperty(false);
    private final BooleanProperty cameraEnabled = new SimpleBooleanProperty(true);
    private final BooleanProperty busy = new SimpleBooleanProperty(false);
    private final StringProperty durationText = new SimpleStringProperty("00:00");
    private final StringProperty statusText = new SimpleStringProperty("空闲");
    private final StringProperty errorText = new SimpleStringProperty("");
    private final Timeline durationTimer;

    public CallViewModel() {
        this(new CallService());
    }

    public CallViewModel(CallService callService) {
        this.callService = Objects.requireNonNull(callService, "callService");
        callService.currentCall().ifPresent(currentCall::set);
        muted.set(callService.muted());
        cameraEnabled.set(callService.cameraEnabled());
        callService.addCallStateListener(this::setCurrentCallOnFxThread);
        durationTimer = new Timeline(new KeyFrame(Duration.seconds(1), event -> updateDuration()));
        durationTimer.setCycleCount(Timeline.INDEFINITE);
        currentCall.addListener((observable, oldValue, newValue) -> refreshCallPresentation(newValue));
        refreshCallPresentation(currentCall.get());
    }

    public void startAudioCall(long targetUserId) {
        startCall(callService.startAudioCall(targetUserId));
    }

    public void startVideoCall(long targetUserId) {
        startCall(callService.startVideoCall(targetUserId));
    }

    public void accept() {
        CallSession callSession = currentCall.get();
        if (callSession == null) {
            return;
        }
        runOperation(() -> callService.acceptCall(callSession.callId()));
    }

    public void reject() {
        CallSession callSession = currentCall.get();
        if (callSession == null) {
            return;
        }
        runOperation(() -> {
            callService.rejectCall(callSession.callId());
            currentCall.set(null);
        });
    }

    public void hangup() {
        CallSession callSession = currentCall.get();
        if (callSession == null) {
            return;
        }
        runOperation(() -> {
            callService.hangup(callSession.callId());
            currentCall.set(null);
        });
    }

    public void toggleMute() {
        boolean nextMuted = !muted.get();
        callService.toggleMute(nextMuted);
        muted.set(nextMuted);
    }

    public void toggleCamera() {
        boolean nextEnabled = !cameraEnabled.get();
        callService.toggleCamera(nextEnabled);
        cameraEnabled.set(nextEnabled);
    }

    public void updateDuration() {
        CallSession callSession = currentCall.get();
        durationText.set(formatDuration(callSession == null ? 0L : callSession.durationSeconds()));
    }

    public ObjectProperty<CallSession> currentCallProperty() {
        return currentCall;
    }

    public BooleanProperty mutedProperty() {
        return muted;
    }

    public BooleanProperty cameraEnabledProperty() {
        return cameraEnabled;
    }

    public BooleanProperty busyProperty() {
        return busy;
    }

    public StringProperty durationTextProperty() {
        return durationText;
    }

    public StringProperty statusTextProperty() {
        return statusText;
    }

    public StringProperty errorTextProperty() {
        return errorText;
    }

    public CallSession currentCall() {
        return currentCall.get();
    }

    private void startCall(CompletableFuture<CallSession> callFuture) {
        busy.set(true);
        errorText.set("");
        callFuture.whenComplete((callSession, throwable) -> Platform.runLater(() -> {
            busy.set(false);
            if (throwable != null) {
                errorText.set(rootMessage(throwable));
                return;
            }
            currentCall.set(callSession);
        }));
    }

    private void runOperation(Runnable operation) {
        try {
            errorText.set("");
            operation.run();
        } catch (RuntimeException exception) {
            errorText.set(rootMessage(exception));
        }
    }

    private void setCurrentCallOnFxThread(CallSession callSession) {
        if (Platform.isFxApplicationThread()) {
            currentCall.set(callSession);
            return;
        }
        Platform.runLater(() -> currentCall.set(callSession));
    }

    private void refreshCallPresentation(CallSession callSession) {
        if (callSession == null) {
            statusText.set("空闲");
            durationText.set("00:00");
            durationTimer.stop();
            return;
        }
        statusText.set(statusText(callSession));
        updateDuration();
        if (callSession.state() == CallState.ACTIVE) {
            durationTimer.play();
        } else {
            durationTimer.stop();
        }
    }

    private static String statusText(CallSession callSession) {
        String type = callSession.type() == null ? "通话" : switch (callSession.type()) {
            case AUDIO -> "语音";
            case VIDEO -> "视频";
        };
        return type + " · " + switch (callSession.state()) {
            case IDLE -> "空闲";
            case OUTGOING -> "呼叫中";
            case INCOMING -> "来电";
            case RINGING -> "振铃";
            case CONNECTING -> "连接中";
            case ACTIVE -> "通话中";
            case ENDED -> "已结束";
            case REJECTED -> "已拒接";
            case MISSED -> "未接";
            case FAILED -> "失败";
        };
    }

    private static String formatDuration(long seconds) {
        long minutes = seconds / 60L;
        long remainingSeconds = seconds % 60L;
        return "%02d:%02d".formatted(minutes, remainingSeconds);
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null || current.getMessage().isBlank()
                ? current.getClass().getSimpleName()
                : current.getMessage();
    }
}
