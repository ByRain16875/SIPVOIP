package org.pc.contact;

import org.common.contact.ContactProtocol;
import org.common.websocket.WsEnvelope;
import org.pc.session.UserSession;
import org.pc.websocket.RealtimeWebSocketClient;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class ContactService {
    private final RealtimeWebSocketClient realtimeClient;
    private final ContactRepository contactRepository;
    private final UserSession session;

    public ContactService() {
        this(new RealtimeWebSocketClient(), new ContactRepository(), null);
    }

    public ContactService(
            RealtimeWebSocketClient realtimeClient,
            ContactRepository contactRepository,
            UserSession session
    ) {
        this.realtimeClient = Objects.requireNonNull(realtimeClient, "realtimeClient");
        this.contactRepository = Objects.requireNonNull(contactRepository, "contactRepository");
        this.session = session == null ? realtimeClient.session() : session;
    }

    public List<Contact> listContacts() {
        return contactRepository.findAll().stream()
                .filter(contact -> contact.status() != ContactStatus.DELETED)
                .toList();
    }

    public CompletableFuture<Void> sendAddContactRequest(String targetUsername, String remark) {
        requireText(targetUsername, "targetUsername");
        ContactRequest request = new ContactRequest(
                UUID.randomUUID().toString(),
                session.userId(),
                session.username(),
                0L,
                remark,
                ContactRequestStatus.PENDING,
                System.currentTimeMillis(),
                0L
        );
        realtimeClient.sendEnvelope(WsEnvelope.of(
                ContactProtocol.CONTACT_REQUEST_ADD,
                ContactProtocol.addRequestPayload(targetUsername, request)
        ));
        return CompletableFuture.completedFuture(null);
    }

    public void receiveContactRequest(ContactRequest request) {
        ContactRequest normalizedRequest = normalizeRequest(request);
        contactRepository.saveRequest(normalizedRequest);
    }

    public CompletableFuture<Void> acceptRequest(String requestId) {
        ContactRequest request = requireRequest(requestId);
        ContactRequest acceptedRequest = request.accepted(System.currentTimeMillis());
        contactRepository.saveRequest(acceptedRequest);
        contactRepository.save(contactFromRequest(request));
        realtimeClient.sendEnvelope(WsEnvelope.of(
                ContactProtocol.CONTACT_REQUEST_ACCEPT,
                ContactProtocol.requestActionPayload(acceptedRequest, "")
        ));
        return CompletableFuture.completedFuture(null);
    }

    public CompletableFuture<Void> rejectRequest(String requestId, String reason) {
        ContactRequest request = requireRequest(requestId);
        ContactRequest rejectedRequest = request.rejected(System.currentTimeMillis());
        contactRepository.saveRequest(rejectedRequest);
        realtimeClient.sendEnvelope(WsEnvelope.of(
                ContactProtocol.CONTACT_REQUEST_REJECT,
                ContactProtocol.requestActionPayload(rejectedRequest, reason)
        ));
        return CompletableFuture.completedFuture(null);
    }

    public List<Contact> searchLocalContacts(String keyword) {
        return contactRepository.search(keyword).stream()
                .filter(contact -> contact.status() != ContactStatus.DELETED)
                .toList();
    }

    public CompletableFuture<List<Contact>> searchRemoteUsers(String keyword) {
        requireText(keyword, "keyword");
        realtimeClient.sendEnvelope(WsEnvelope.of(
                ContactProtocol.CONTACT_USER_SEARCH,
                ContactProtocol.searchPayload(keyword)
        ));
        return CompletableFuture.completedFuture(List.of());
    }

    public void deleteContact(long contactUserId) {
        Contact contact = contactRepository.findByUserId(contactUserId)
                .orElseThrow(() -> new IllegalArgumentException("contact not found: " + contactUserId));
        contactRepository.save(contact.withStatus(ContactStatus.DELETED));
        realtimeClient.sendEnvelope(WsEnvelope.of(
                ContactProtocol.CONTACT_DELETE,
                ContactProtocol.userPayload(contactUserId)
        ));
    }

    public void updateRemark(long contactUserId, String remark) {
        Contact contact = contactRepository.findByUserId(contactUserId)
                .orElseThrow(() -> new IllegalArgumentException("contact not found: " + contactUserId));
        contactRepository.save(contact.withRemark(remark));
        realtimeClient.sendEnvelope(WsEnvelope.of(
                ContactProtocol.CONTACT_REMARK_UPDATE,
                ContactProtocol.remarkPayload(contactUserId, remark)
        ));
    }

    public List<ContactRequest> pendingRequests() {
        return contactRepository.findPendingRequests();
    }

    public ContactRepository contactRepository() {
        return contactRepository;
    }

    public RealtimeWebSocketClient realtimeClient() {
        return realtimeClient;
    }

    public UserSession session() {
        return session;
    }

    private ContactRequest normalizeRequest(ContactRequest request) {
        Objects.requireNonNull(request, "request");
        String requestId = isBlank(request.requestId()) ? UUID.randomUUID().toString() : request.requestId();
        long createdAt = request.createdAt() > 0 ? request.createdAt() : System.currentTimeMillis();
        ContactRequestStatus status = request.status() == null ? ContactRequestStatus.PENDING : request.status();
        return new ContactRequest(
                requestId,
                request.fromUserId(),
                request.fromUsername(),
                request.toUserId() > 0 ? request.toUserId() : session.userId(),
                request.remark(),
                status,
                createdAt,
                request.handledAt()
        );
    }

    private Contact contactFromRequest(ContactRequest request) {
        long now = System.currentTimeMillis();
        return new Contact(
                request.fromUserId(),
                request.fromUsername(),
                request.fromUsername(),
                request.remark(),
                "",
                ContactStatus.NORMAL,
                now,
                now
        );
    }

    private ContactRequest requireRequest(String requestId) {
        requireText(requestId, "requestId");
        return contactRepository.findRequestById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("contact request not found: " + requestId));
    }

    private static void requireText(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
