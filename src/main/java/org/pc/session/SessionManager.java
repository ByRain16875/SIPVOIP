package org.pc.session;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

public class SessionManager {
    private volatile UserSession currentSession;
    private final List<SessionListener> listeners = new CopyOnWriteArrayList<>();

    public Optional<UserSession> currentSession() {
        return Optional.ofNullable(currentSession);
    }

    public void setCurrentSession(UserSession session) {
        currentSession = Objects.requireNonNull(session, "session");
        notifySessionChanged();
    }

    public void clear() {
        UserSession previousSession = currentSession;
        currentSession = null;
        if (previousSession != null) {
            notifyLogout();
        }
    }

    public boolean isLoggedIn() {
        return currentSession != null;
    }

    public void addListener(SessionListener listener) {
        Objects.requireNonNull(listener, "listener");
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(SessionListener listener) {
        listeners.remove(listener);
    }

    private void notifySessionChanged() {
        UserSession session = currentSession;
        if (session == null) {
            return;
        }
        for (SessionListener listener : listeners) {
            listener.onSessionChanged(session);
        }
    }

    private void notifyLogout() {
        for (SessionListener listener : listeners) {
            listener.onLogout();
        }
    }
}
