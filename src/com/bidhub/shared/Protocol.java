package com.bidhub.shared;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Defines the line-based UTF-8 text communication protocol between BidHub Client and Server.
 * Message format: COMMAND|field1|field2|...
 */
public final class Protocol {
    public static final int DEFAULT_PORT = 5555;
    public static final int HEARTBEAT_INTERVAL_MS = 5000;
    public static final int SOCKET_READ_TIMEOUT_MS = 15000;
    public static final String DELIMITER = "|";
    public static final String DELIMITER_REGEX = "\\|";

    // Client -> Server commands
    public static final String CMD_REGISTER = "REGISTER";
    public static final String CMD_LOGIN = "LOGIN";
    public static final String CMD_LIST_AUCTIONS = "LIST_AUCTIONS";
    public static final String CMD_CREATE_AUCTION = "CREATE_AUCTION";
    public static final String CMD_BID = "BID";
    public static final String CMD_HISTORY = "HISTORY";
    public static final String CMD_CHAT = "CHAT";
    public static final String CMD_USERS = "USERS";
    public static final String CMD_PING = "PING";
    public static final String CMD_LOGOUT = "LOGOUT";

    // Server -> Client responses / broadcasts
    public static final String RESP_OK = "OK";
    public static final String RESP_ERROR = "ERROR";
    public static final String RESP_AUCTION_DATA = "AUCTION_DATA";
    public static final String RESP_AUCTION_UPDATE = "AUCTION_UPDATE";
    public static final String RESP_AUCTION_CLOSED = "AUCTION_CLOSED";
    public static final String RESP_BID_ACCEPTED = "BID_ACCEPTED";
    public static final String RESP_BID_REJECTED = "BID_REJECTED";
    public static final String RESP_BID_HISTORY = "BID_HISTORY";
    public static final String RESP_CHAT_MSG = "CHAT_MSG";
    public static final String RESP_USER_LIST = "USER_LIST";
    public static final String RESP_SYSTEM_MSG = "SYSTEM_MSG";
    public static final String RESP_PONG = "PONG";
    public static final String RESP_BYE = "BYE";

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Protocol() {}

    /** Sanitizes text fields so pipe delimiters and newlines do not break framing. */
    public static String sanitize(String text) {
        if (text == null) return "";
        return text.replace("|", "/").replace("\r", " ").replace("\n", " ").trim();
    }

    public static String build(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(DELIMITER);
            sb.append(parts[i] == null ? "" : parts[i]);
        }
        return sb.toString();
    }

    public static String[] parse(String line) {
        if (line == null || line.trim().isEmpty()) {
            return new String[0];
        }
        return line.split(DELIMITER_REGEX, -1);
    }

    public static String nowTime() {
        return LocalTime.now().format(TIME_FMT);
    }
}
