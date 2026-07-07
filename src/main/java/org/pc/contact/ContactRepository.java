package org.pc.contact;

import org.pc.storage.ContactDao;
import org.pc.storage.ContactRequestDao;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class ContactRepository {
    private final ContactDao contactDao;
    private final ContactRequestDao contactRequestDao;
    private final Map<Long, Contact> contacts;
    private final Map<String, ContactRequest> requests;

    public ContactRepository() {
        this(null, null);
    }

    public ContactRepository(ContactDao contactDao, ContactRequestDao contactRequestDao) {
        this.contactDao = contactDao;
        this.contactRequestDao = contactRequestDao;
        this.contacts = new LinkedHashMap<>();
        this.requests = new LinkedHashMap<>();
    }

    public List<Contact> findAll() {
        if (contactDao != null) {
            return contactDao.findAll();
        }
        return contacts.values().stream()
                .sorted(Comparator.comparingLong(Contact::updatedAt).reversed()
                        .thenComparing(Contact::username))
                .toList();
    }

    public Optional<Contact> findByUserId(long userId) {
        if (contactDao != null) {
            return contactDao.findByUserId(userId);
        }
        return Optional.ofNullable(contacts.get(userId));
    }

    public void save(Contact contact) {
        Objects.requireNonNull(contact, "contact");
        if (contactDao != null) {
            contactDao.upsert(contact);
            return;
        }
        contacts.put(contact.userId(), contact);
    }

    public void saveAll(List<Contact> contacts) {
        Objects.requireNonNull(contacts, "contacts");
        for (Contact contact : contacts) {
            save(contact);
        }
    }

    public void delete(long userId) {
        if (contactDao != null) {
            contactDao.delete(userId);
            return;
        }
        contacts.remove(userId);
    }

    public List<Contact> search(String keyword) {
        if (isBlank(keyword)) {
            return findAll();
        }
        if (contactDao != null) {
            return contactDao.search(keyword);
        }
        String normalizedKeyword = keyword.toLowerCase();
        return contacts.values().stream()
                .filter(contact -> contains(contact.username(), normalizedKeyword)
                        || contains(contact.displayName(), normalizedKeyword)
                        || contains(contact.remark(), normalizedKeyword))
                .sorted(Comparator.comparingLong(Contact::updatedAt).reversed()
                        .thenComparing(Contact::username))
                .toList();
    }

    public void saveRequest(ContactRequest request) {
        Objects.requireNonNull(request, "request");
        if (contactRequestDao != null) {
            contactRequestDao.upsert(request);
            return;
        }
        requests.put(request.requestId(), request);
    }

    public Optional<ContactRequest> findRequestById(String requestId) {
        requireText(requestId, "requestId");
        if (contactRequestDao != null) {
            return contactRequestDao.findById(requestId);
        }
        return Optional.ofNullable(requests.get(requestId));
    }

    public List<ContactRequest> findPendingRequests() {
        if (contactRequestDao != null) {
            return contactRequestDao.findPending();
        }
        return requests.values().stream()
                .filter(ContactRequest::isPending)
                .sorted(Comparator.comparingLong(ContactRequest::createdAt).reversed())
                .toList();
    }

    public ContactDao contactDao() {
        return contactDao;
    }

    public ContactRequestDao contactRequestDao() {
        return contactRequestDao;
    }

    private static boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase().contains(keyword);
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
