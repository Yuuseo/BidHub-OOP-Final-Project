package com.bidhub.server;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ChatMessage;
import com.bidhub.shared.Protocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Dedicated worker thread managing a single connected BidHub client socket.
 * Detects client disconnects via EOF, SocketException, or read timeout (missed heartbeats).
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final BidHubServer server;
    private final AuctionEngine engine;
    private PrintWriter out;
    private BufferedReader in;
    private volatile String username;
    private volatile boolean active = true;

    public ClientHandler(Socket socket, BidHubServer server, AuctionEngine engine) {
        this.socket = socket;
        this.server = server;
        this.engine = engine;
    }

    public String getUsername() {
        return username;
    }

    public boolean isAuthenticated() {
        return username != null;
    }

    public synchronized void sendMessage(String protocolLine) {
        if (out != null && active) {
            out.println(protocolLine);
            if (out.checkError()) {
                // Broken pipe detected during write -> client is down
                disconnect("Write error (broken pipe)");
            }
        }
    }

    @Override
    public void run() {
        String remoteAddr = socket.getRemoteSocketAddress().toString();
        try {
            socket.setSoTimeout(Protocol.SOCKET_READ_TIMEOUT_MS);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            String line;
            while (active && (line = in.readLine()) != null) {
                handleCommand(line);
            }
            // readLine() returned null -> clean or abrupt EOF (client closed socket)
            if (active) {
                disconnect("Client closed connection (EOF)");
            }
        } catch (SocketTimeoutException e) {
            disconnect("Heartbeat timeout (" + Protocol.SOCKET_READ_TIMEOUT_MS + "ms without PING)");
        } catch (SocketException e) {
            disconnect("Connection reset / Client down (" + e.getMessage() + ")");
        } catch (IOException e) {
            disconnect("I/O error (" + e.getMessage() + ")");
        } finally {
            server.onClientDisconnected(this, remoteAddr);
            closeQuietly();
        }
    }

    private void handleCommand(String rawLine) {
        String[] tokens = Protocol.parse(rawLine);
        if (tokens.length == 0) return;

        String cmd = tokens[0].toUpperCase();
        switch (cmd) {
            case Protocol.CMD_PING:
                sendMessage(Protocol.RESP_PONG);
                break;

            case Protocol.CMD_REGISTER:
                if (tokens.length < 3) {
                    sendMessage(Protocol.build(Protocol.RESP_ERROR, "Usage: REGISTER|username|password"));
                    return;
                }
                String regRes = engine.register(tokens[1], tokens[2]);
                if ("OK".equals(regRes)) {
                    sendMessage(Protocol.build(Protocol.RESP_OK, Protocol.CMD_REGISTER, Protocol.sanitize(tokens[1])));
                } else {
                    sendMessage(Protocol.build(Protocol.RESP_ERROR, regRes.replace("ERROR:", "")));
                }
                break;

            case Protocol.CMD_LOGIN:
                if (tokens.length < 3) {
                    sendMessage(Protocol.build(Protocol.RESP_ERROR, "Usage: LOGIN|username|password"));
                    return;
                }
                String user = Protocol.sanitize(tokens[1]);
                String loginRes = engine.login(user, tokens[2]);
                if (!"OK".equals(loginRes)) {
                    sendMessage(Protocol.build(Protocol.RESP_ERROR, loginRes.replace("ERROR:", "")));
                    return;
                }
                if (server.isUserOnline(user)) {
                    sendMessage(Protocol.build(Protocol.RESP_ERROR, "User is already logged in on another client."));
                    return;
                }
                this.username = user;
                sendMessage(Protocol.build(Protocol.RESP_OK, Protocol.CMD_LOGIN, user));
                sendInitialSnapshot();
                server.broadcastUserList();
                server.broadcastSystem(user + " joined the auction room.");
                break;

            case Protocol.CMD_LIST_AUCTIONS:
                if (!requireAuth()) return;
                for (AuctionItem item : engine.listAuctions()) {
                    sendMessage(item.toProtocolString(Protocol.RESP_AUCTION_DATA));
                }
                break;

            case Protocol.CMD_CREATE_AUCTION:
                if (!requireAuth()) return;
                if (tokens.length < 5) {
                    sendMessage(Protocol.build(Protocol.RESP_ERROR, "Invalid CREATE_AUCTION payload."));
                    return;
                }
                try {
                    double price = Double.parseDouble(tokens[3]);
                    int duration = Integer.parseInt(tokens[4]);
                    AuctionItem created = engine.createAuction(tokens[1], tokens[2], price, username, duration);
                    server.broadcast(created.toProtocolString(Protocol.RESP_AUCTION_UPDATE));
                    server.broadcastSystem(username + " listed new item: " + created.getTitle()
                            + " (Start Rp " + (long) created.getStartingPrice() + ")");
                } catch (Exception e) {
                    sendMessage(Protocol.build(Protocol.RESP_ERROR, e.getMessage()));
                }
                break;

            case Protocol.CMD_BID:
                if (!requireAuth()) return;
                if (tokens.length < 3) {
                    sendMessage(Protocol.build(Protocol.RESP_BID_REJECTED, "0", "Invalid BID format."));
                    return;
                }
                try {
                    int auctionId = Integer.parseInt(tokens[1]);
                    double amount = Double.parseDouble(tokens[2]);
                    String bidResult = engine.placeBid(auctionId, username, amount);
                    String[] parts = bidResult.split("\\|", 2);
                    if ("OK".equals(parts[0])) {
                        String ts = parts[1];
                        AuctionItem updated = engine.getAuction(auctionId);
                        server.broadcast(Protocol.build(Protocol.RESP_BID_ACCEPTED,
                                String.valueOf(auctionId), username, String.valueOf((long) amount), ts));
                        if (updated != null) {
                            server.broadcast(updated.toProtocolString(Protocol.RESP_AUCTION_UPDATE));
                        }
                    } else {
                        sendMessage(Protocol.build(Protocol.RESP_BID_REJECTED,
                                String.valueOf(auctionId), parts.length > 1 ? parts[1] : "Bid rejected."));
                    }
                } catch (NumberFormatException e) {
                    sendMessage(Protocol.build(Protocol.RESP_BID_REJECTED, "0", "Bid amount must be numeric."));
                }
                break;

            case Protocol.CMD_HISTORY:
                if (!requireAuth()) return;
                if (tokens.length < 2) return;
                try {
                    int auctionId = Integer.parseInt(tokens[1]);
                    List<BidRecord> history = engine.getBidHistory(auctionId);
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < history.size(); i++) {
                        BidRecord r = history.get(i);
                        if (i > 0) sb.append(";");
                        sb.append(r.getTimestamp()).append(",")
                          .append(Protocol.sanitize(r.getBidder())).append(",")
                          .append((long) r.getAmount());
                    }
                    sendMessage(Protocol.build(Protocol.RESP_BID_HISTORY,
                            String.valueOf(auctionId), sb.toString()));
                } catch (NumberFormatException ignored) {}
                break;

            case Protocol.CMD_CHAT:
                if (!requireAuth()) return;
                if (tokens.length < 2) return;
                String msg = Protocol.sanitize(tokens[1]);
                if (!msg.isEmpty()) {
                    String ts = Protocol.nowTime();
                    engine.saveChat(username, msg, ts);
                    server.broadcast(Protocol.build(Protocol.RESP_CHAT_MSG, ts, username, msg));
                }
                break;

            case Protocol.CMD_USERS:
                if (!requireAuth()) return;
                sendMessage(server.buildUserListMessage());
                break;

            case Protocol.CMD_LOGOUT:
                sendMessage(Protocol.build(Protocol.RESP_BYE, "Logged out safely."));
                disconnect("Client requested LOGOUT");
                break;

            default:
                sendMessage(Protocol.build(Protocol.RESP_ERROR, "Unknown command: " + cmd));
        }
    }

    private boolean requireAuth() {
        if (username == null) {
            sendMessage(Protocol.build(Protocol.RESP_ERROR, "Authentication required. Please LOGIN first."));
            return false;
        }
        return true;
    }

    private void sendInitialSnapshot() {
        for (AuctionItem item : engine.listAuctions()) {
            sendMessage(item.toProtocolString(Protocol.RESP_AUCTION_DATA));
        }
        for (ChatMessage chat : engine.getRecentChats(20)) {
            sendMessage(Protocol.build(Protocol.RESP_CHAT_MSG,
                    chat.getTimestamp(), chat.getSender(), chat.getContent()));
        }
    }

    public void disconnect(String reason) {
        if (!active) return;
        active = false;
        System.out.println("[Server] Disconnecting " + (username != null ? username : "guest")
                + " -> " + reason);
        closeQuietly();
    }

    private void closeQuietly() {
        try {
            if (!socket.isClosed()) socket.close();
        } catch (IOException ignored) {}
    }
}
