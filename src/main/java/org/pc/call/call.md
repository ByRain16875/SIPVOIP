### `org.pc.call.CallService`

音视频通话业务服务。

建议属性：

- `private final SipCallBridge sipCallBridge`：SIP 通话桥接。
- `private final RealtimeWebSocketClient realtimeClient`：实时信令客户端。
- `private final MediaDeviceService mediaDeviceService`：媒体设备服务。
- `private CallSession currentCallSession`：当前通话会话。
- `private final UserSession session`：当前用户会话。

建议方法：

- `CompletableFuture<CallSession> startAudioCall(long targetUserId)`：发起语音通话。
- `CompletableFuture<CallSession> startVideoCall(long targetUserId)`：发起视频通话。
- `void receiveIncomingCall(CallSession session)`：处理来电。
- `void acceptCall(String callId)`：接听。
- `void rejectCall(String callId)`：拒接。
- `void hangup(String callId)`：挂断。
- `void toggleMute(boolean muted)`：静音/取消静音。
- `void toggleCamera(boolean enabled)`：开关摄像头。
- `void switchCamera(String deviceId)`：切换摄像头。
- `Optional<CallSession> currentCall()`：返回当前通话。

作用：

- 管理音视频通话生命周期。

### `org.pc.call.CallSession`

通话会话实体。

建议属性：

- `private final String callId`：通话 ID。
- `private final long callerId`：主叫用户 ID。
- `private final long calleeId`：被叫用户 ID。
- `private final CallType type`：语音或视频。
- `private final CallState state`：当前通话状态。
- `private final long startedAt`：发起时间。
- `private final long acceptedAt`：接听时间。
- `private final long endedAt`：结束时间。
- `private final String sipCallId`：底层 SIP 通话 ID。

建议方法：

- `boolean isIncoming(long currentUserId)`：对当前用户来说是否来电。
- `boolean isActive()`：是否通话中。
- `CallSession withState(CallState state)`：返回更新状态后的对象。
- `long durationSeconds()`：计算通话时长。

作用：

- 表示一次语音或视频通话。

### `org.pc.call.CallType`

通话类型枚举。

建议枚举值：

- `AUDIO`：语音通话。
- `VIDEO`：视频通话。

作用：

- 区分通话类型。

### `org.pc.call.CallState`

通话状态枚举。

建议枚举值：

- `IDLE`：空闲。
- `OUTGOING`：呼出中。
- `INCOMING`：来电中。
- `RINGING`：振铃中。
- `CONNECTING`：连接中。
- `ACTIVE`：通话中。
- `ENDED`：已结束。
- `FAILED`：失败。
- `REJECTED`：已拒接。
- `MISSED`：未接。

作用：

- 驱动通话 UI 展示和按钮状态。

### `org.pc.call.IncomingCallHandler`

来电处理器。

建议属性：

- `private final CallService callService`：通话服务。
- `private final Consumer<CallSession> showIncomingCallView`：显示来电弹窗的回调。

建议方法：

- `void onIncomingCall(CallSession session)`：收到来电事件。
- `void accept(CallSession session)`：接听来电。
- `void reject(CallSession session)`：拒接来电。
- `void timeout(CallSession session)`：来电超时处理。

作用：

- 专门处理来电提示、超时、接听、拒接逻辑。

### `org.pc.call.MediaDeviceService`

媒体设备服务。

建议属性：

- `private List<MediaDevice> microphones`：麦克风列表。
- `private List<MediaDevice> speakers`：扬声器列表。
- `private List<MediaDevice> cameras`：摄像头列表。
- `private MediaDevice selectedMicrophone`：当前麦克风。
- `private MediaDevice selectedSpeaker`：当前扬声器。
- `private MediaDevice selectedCamera`：当前摄像头。

建议方法：

- `List<MediaDevice> listMicrophones()`：列出麦克风。
- `List<MediaDevice> listSpeakers()`：列出扬声器。
- `List<MediaDevice> listCameras()`：列出摄像头。
- `void selectMicrophone(String deviceId)`：选择麦克风。
- `void selectSpeaker(String deviceId)`：选择扬声器。
- `void selectCamera(String deviceId)`：选择摄像头。
- `void refreshDevices()`：刷新设备列表。

作用：

- 管理本机音频和视频设备。

### `org.pc.call.MediaDevice`

媒体设备实体。

建议属性：

- `private final String deviceId`：设备 ID。
- `private final String name`：设备名称。
- `private final MediaDeviceType type`：设备类型。
- `private final boolean defaultDevice`：是否默认设备。

建议方法：

- `String deviceId()`：返回设备 ID。
- `String name()`：返回设备名称。
- `MediaDeviceType type()`：返回设备类型。
- `boolean defaultDevice()`：是否默认设备。

作用：

- 表示麦克风、扬声器、摄像头等设备。

### `org.pc.call.MediaDeviceType`

媒体设备类型枚举。

建议枚举值：

- `MICROPHONE`：麦克风。
- `SPEAKER`：扬声器。
- `CAMERA`：摄像头。

作用：

- 区分设备用途。 