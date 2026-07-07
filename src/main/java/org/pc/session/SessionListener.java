package org.pc.session;

public interface SessionListener {
    void onSessionChanged(UserSession session);

    void onLogout();
}
