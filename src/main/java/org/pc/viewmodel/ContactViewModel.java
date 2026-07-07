package org.pc.viewmodel;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.pc.contact.Contact;
import org.pc.contact.ContactRequest;
import org.pc.contact.ContactService;

import java.util.Objects;

public class ContactViewModel {
    private final ContactService contactService;
    private final ObservableList<Contact> contacts;
    private final ObservableList<ContactRequest> pendingRequests;
    private final StringProperty keyword;
    private final StringProperty errorText;
    private final BooleanProperty sending;

    public ContactViewModel(ContactService contactService) {
        this.contactService = Objects.requireNonNull(contactService, "contactService");
        this.contacts = FXCollections.observableArrayList();
        this.pendingRequests = FXCollections.observableArrayList();
        this.keyword = new SimpleStringProperty("");
        this.errorText = new SimpleStringProperty("");
        this.sending = new SimpleBooleanProperty(false);
        loadContacts();
        loadPendingRequests();
    }

    public void loadContacts() {
        contacts.setAll(contactService.listContacts());
    }

    public void loadPendingRequests() {
        pendingRequests.setAll(contactService.pendingRequests());
    }

    public void search(String keyword) {
        this.keyword.set(keyword == null ? "" : keyword);
        contacts.setAll(contactService.searchLocalContacts(this.keyword.get()));
    }

    public void sendAddRequest(String targetUsername, String remark) {
        if (targetUsername == null || targetUsername.isBlank() || sending.get()) {
            return;
        }
        sending.set(true);
        errorText.set("");
        contactService.sendAddContactRequest(targetUsername.trim(), remark)
                .whenComplete((unused, exception) -> runOnFxThread(() -> {
                    sending.set(false);
                    if (exception != null) {
                        errorText.set(exception.getMessage() == null ? "发送好友申请失败" : exception.getMessage());
                        return;
                    }
                    errorText.set("好友申请已发送");
                }));
    }

    public void accept(ContactRequest request) {
        if (request == null) {
            return;
        }
        contactService.acceptRequest(request.requestId())
                .whenComplete((unused, exception) -> runOnFxThread(() -> refreshAfterRequest(exception, "同意好友申请失败")));
    }

    public void reject(ContactRequest request) {
        if (request == null) {
            return;
        }
        contactService.rejectRequest(request.requestId(), "")
                .whenComplete((unused, exception) -> runOnFxThread(() -> refreshAfterRequest(exception, "拒绝好友申请失败")));
    }

    public ObservableList<Contact> contacts() {
        return contacts;
    }

    public ObservableList<ContactRequest> pendingRequests() {
        return pendingRequests;
    }

    public StringProperty keywordProperty() {
        return keyword;
    }

    public String keyword() {
        return keyword.get();
    }

    public StringProperty errorTextProperty() {
        return errorText;
    }

    public String errorText() {
        return errorText.get();
    }

    public void setStatusText(String message) {
        errorText.set(message == null ? "" : message);
    }

    public BooleanProperty sendingProperty() {
        return sending;
    }

    public boolean sending() {
        return sending.get();
    }

    public ContactService contactService() {
        return contactService;
    }

    private void refreshAfterRequest(Throwable exception, String failureMessage) {
        if (exception != null) {
            errorText.set(exception.getMessage() == null ? failureMessage : exception.getMessage());
            return;
        }
        errorText.set("");
        loadContacts();
        loadPendingRequests();
    }

    private static void runOnFxThread(Runnable runnable) {
        if (Platform.isFxApplicationThread()) {
            runnable.run();
        } else {
            Platform.runLater(runnable);
        }
    }
}
