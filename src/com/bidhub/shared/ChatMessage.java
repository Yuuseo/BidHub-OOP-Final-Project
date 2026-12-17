package com.bidhub.shared;

/**
 * Immutable record of a real-time chat message in the auction room.
 */
public class ChatMessage {
    private final int id;
    private final String sender;
    private final String content;
    private final String timestamp;

    public ChatMessage(int id, String sender, String content, String timestamp) {
        this.id = id;
        this.sender = sender;
        this.content = content;
        this.timestamp = timestamp;
    }

    public int getId() { return id; }
    public String getSender() { return sender; }
    public String getContent() { return content; }
    public String getTimestamp() { return timestamp; }
}
