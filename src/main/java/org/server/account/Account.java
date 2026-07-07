package org.server.account;

public record Account(long id, String username, String passwordHash, String salt) {
}
