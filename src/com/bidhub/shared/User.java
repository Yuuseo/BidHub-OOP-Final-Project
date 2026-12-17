package com.bidhub.shared;

/**
 * Domain entity representing a registered BidHub user.
 */
public class User {
    private final int id;
    private final String username;
    private final String passwordHash;

    public User(int id, String username, String passwordHash) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
    }

    public int getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
}
