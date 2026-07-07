### `org.pc.sip.SipClient`

SIP 客户端外观类。

建议属性：

- `private final Pjsua2Endpoint endpoint`：PJSUA2 封装对象。
- `private SipAccountConfig accountConfig`：当前 SIP 账号配置。
- `private boolean started`：SIP 栈是否已启动。

建议方法：

- `void start()`：启动 SIP 栈。
- `void stop()`：停止 SIP 栈。
- `void configure(SipAccountConfig config)`：配置 SIP 账号。
- `void register()`：注册 SIP 账号。
- `void unregister()`：注销 SIP 账号。
- `String makeCall(String targetSipUri, boolean video)`：发起通话。
- `void answerCall(String sipCallId)`：接听。
- `void hangupCall(String sipCallId)`：挂断。
- `boolean isStarted()`：是否已启动。

作用：

- 为业务层提供简单稳定的 SIP 操作入口。

### `org.pc.sip.SipAccountConfig`

SIP 账号配置。

建议属性：

- `private final String sipUsername`：SIP 用户名。
- `private final String sipDomain`：SIP 域。
- `private final String sipPassword`：SIP 密码。
- `private final String proxyHost`：代理服务器地址。
- `private final int proxyPort`：代理端口。
- `private final String transport`：传输协议，例如 UDP/TCP/TLS。

建议方法：

- `String sipUsername()`：返回 SIP 用户。
- `String sipDomain()`：返回 SIP 域。
- `String sipPassword()`：返回 SIP 密码。
- `String sipUri()`：返回 `sip:username@domain`。
- `String registrarUri()`：返回注册服务器 URI。
- `boolean isValid()`：校验配置是否完整。

作用：

- 表示用户的 SIP 注册配置。

### `org.pc.sip.SipRegistrationManager`

SIP 注册管理器。

建议属性：

- `private final SipClient sipClient`：SIP 客户端。
- `private SipAccountConfig currentConfig`：当前配置。
- `private boolean registered`：是否已注册。

建议方法：

- `void register(SipAccountConfig config)`：注册账号。
- `void refreshRegistration()`：刷新注册。
- `void unregister()`：注销。
- `boolean isRegistered()`：是否已注册。
- `SipAccountConfig currentConfig()`：返回当前配置。

作用：

- 专门负责 SIP 注册生命周期。

### `org.pc.sip.SipCallBridge`

SIP 通话桥接类。

建议属性：

- `private final SipClient sipClient`：SIP 客户端。
- `private final Map<String, CallSession> callSessions`：SIP callId 与业务通话对象的映射。

建议方法：

- `CallSession startCall(long targetUserId, String targetSipUri, CallType type)`：发起 SIP 通话并创建业务会话。
- `void answer(String callId)`：接听通话。
- `void hangup(String callId)`：挂断通话。
- `void onSipIncomingCall(String sipCallId, String fromUri)`：底层 SIP 来电回调。
- `void onSipCallStateChanged(String sipCallId, CallState state)`：底层 SIP 状态变化回调。
- `Optional<CallSession> findBySipCallId(String sipCallId)`：按 SIP callId 查询业务会话。

作用：

- 把 PJSUA2/SIP 层的通话事件转换成业务层 `CallSession`。

### `org.pc.sip.Pjsua2Endpoint`

PJSUA2 底层封装。

建议属性：

- `private org.pjsip.pjsua2.Endpoint endpoint`：PJSUA2 Endpoint。
- `private org.pjsip.pjsua2.Account account`：PJSUA2 账号对象。
- `private boolean initialized`：是否初始化完成。

建议方法：

- `void init()`：初始化 PJSUA2。
- `void createTransport(int port)`：创建 SIP transport。
- `void start()`：启动 endpoint。
- `void shutdown()`：关闭 endpoint。
- `void createAccount(SipAccountConfig config)`：创建 SIP 账号。
- `String makeCall(String sipUri, boolean video)`：发起底层 SIP 通话。
- `void answer(String sipCallId)`：接听底层通话。
- `void hangup(String sipCallId)`：挂断底层通话。

作用：

- 隔离 PJSUA2 API，避免业务层直接依赖复杂原生接口。0