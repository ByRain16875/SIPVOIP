package org.pc.session;

import org.pc.call.CallService;
import org.pc.call.MediaDeviceService;
import org.pc.chat.ChatService;
import org.pc.chat.ConversationRepository;
import org.pc.chat.ConversationService;
import org.pc.chat.MessageRepository;
import org.pc.contact.ContactService;
import org.pc.contact.ContactRepository;
import org.pc.group.GroupService;
import org.pc.group.GroupRepository;
import org.pc.media.AttachmentService;
import org.pc.media.LocalAttachmentStore;
import org.pc.media.ThumbnailGenerator;
import org.pc.sip.SipCallBridge;
import org.pc.sip.SipClient;
import org.pc.storage.LocalDatabase;
import org.pc.storage.ContactDao;
import org.pc.storage.ContactRequestDao;
import org.pc.storage.ConversationDao;
import org.pc.storage.GroupDao;
import org.pc.storage.GroupMemberDao;
import org.pc.storage.MessageDao;
import org.pc.websocket.RealtimeWebSocketClient;

import java.util.Objects;

public class AppContext {
    private final SessionManager sessionManager;
    private final RealtimeWebSocketClient realtimeClient;
    private final ChatService chatService;
    private final ContactService contactService;
    private final GroupService groupService;
    private final CallService callService;
    private final LocalDatabase localDatabase;
    private final AttachmentService attachmentService;

    public AppContext() {
        this(createAnonymousSession());
    }

    public AppContext(UserSession session) {
        this(createDefault(session));
    }

    public AppContext(
            SessionManager sessionManager,
            RealtimeWebSocketClient realtimeClient,
            ChatService chatService,
            ContactService contactService,
            GroupService groupService,
            CallService callService,
            LocalDatabase localDatabase,
            AttachmentService attachmentService
    ) {
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager");
        this.realtimeClient = Objects.requireNonNull(realtimeClient, "realtimeClient");
        this.chatService = Objects.requireNonNull(chatService, "chatService");
        this.contactService = Objects.requireNonNull(contactService, "contactService");
        this.groupService = Objects.requireNonNull(groupService, "groupService");
        this.callService = Objects.requireNonNull(callService, "callService");
        this.localDatabase = Objects.requireNonNull(localDatabase, "localDatabase");
        this.attachmentService = Objects.requireNonNull(attachmentService, "attachmentService");
    }

    private AppContext(AppContext context) {
        this(
                context.sessionManager,
                context.realtimeClient,
                context.chatService,
                context.contactService,
                context.groupService,
                context.callService,
                context.localDatabase,
                context.attachmentService
        );
    }

    public SessionManager sessionManager() {
        return sessionManager;
    }

    public RealtimeWebSocketClient realtimeClient() {
        return realtimeClient;
    }

    public ChatService chatService() {
        return chatService;
    }

    public ContactService contactService() {
        return contactService;
    }

    public GroupService groupService() {
        return groupService;
    }

    public CallService callService() {
        return callService;
    }

    public LocalDatabase localDatabase() {
        return localDatabase;
    }

    public AttachmentService attachmentService() {
        return attachmentService;
    }

    public void start() {
        localDatabase.open();
        localDatabase.migrate();
        realtimeClient.connect();
        callService.startSipRegistration();
    }

    public void shutdown() {
        callService.shutdown();
        realtimeClient.disconnect();
        localDatabase.close();
        sessionManager.clear();
    }

    private static AppContext createDefault(UserSession session) {
        UserSession safeSession = Objects.requireNonNull(session, "session");
        LocalDatabase localDatabase = new LocalDatabase();
        localDatabase.open();
        localDatabase.migrate();

        RealtimeWebSocketClient realtimeClient = new RealtimeWebSocketClient(safeSession);
        MessageRepository messageRepository = new MessageRepository(new MessageDao(localDatabase.connection()));
        ConversationRepository conversationRepository = new ConversationRepository(new ConversationDao(localDatabase.connection()));
        ConversationService conversationService = new ConversationService(conversationRepository, messageRepository, realtimeClient);
        AttachmentService attachmentService = new AttachmentService(new LocalAttachmentStore(), new ThumbnailGenerator(), realtimeClient);
        ChatService chatService = new ChatService(realtimeClient, messageRepository, conversationService, attachmentService, safeSession);

        ContactRepository contactRepository = new ContactRepository(
                new ContactDao(localDatabase.connection()),
                new ContactRequestDao(localDatabase.connection())
        );
        ContactService contactService = new ContactService(realtimeClient, contactRepository, safeSession);

        GroupRepository groupRepository = new GroupRepository(
                new GroupDao(localDatabase.connection()),
                new GroupMemberDao(localDatabase.connection())
        );
        GroupService groupService = new GroupService(realtimeClient, groupRepository, conversationService, safeSession);

        SipClient sipClient = new SipClient();
        CallService callService = new CallService(
                new SipCallBridge(sipClient),
                realtimeClient,
                new MediaDeviceService(),
                safeSession
        );

        SessionManager sessionManager = new SessionManager();
        sessionManager.setCurrentSession(safeSession);

        return new AppContext(
                sessionManager,
                realtimeClient,
                chatService,
                contactService,
                groupService,
                callService,
                localDatabase,
                attachmentService
        );
    }

    private static UserSession createAnonymousSession() {
        return new UserSession(0L, "anonymous", "Anonymous", "", null);
    }
}
