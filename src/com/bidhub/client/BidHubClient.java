package com.bidhub.client;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ClientCallback;
import com.bidhub.shared.Protocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Network client handling TCP socket I/O, background listener thread,
 * periodic PING heartbeat, and immediate server-down detection.
 */
public class BidHubClient {
    private final ClientCallback callback;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private Thread listenerThread;
    private ScheduledExecutorService heartbeatScheduler;
    private volatile boolean connected = false;
    private volatile boolean intentionalDisconnect = false;

    public BidHubClient(ClientCallback callback) {
        this.callback = callback;
    }

    public boolean isConnected() {
        return connected;
    }

    public void connect(String host, int port) throws IOException {
        disconnectQuietly();
        intentionalDisconnect = false;
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        connected = true;

        callback.onConnected(host, port);

        listenerThread = new Thread(this::listenLoop, "BidHub-ClientListener");
        listenerThread.setDaemon(true);
        listenerThread.start();

        heartbeatScheduler = Executors.newSingleThreadScheduledExecutor();
        heartbeatScheduler.scheduleAtFixedRate(() -> {
            if (connected) {
                sendRaw(Protocol.CMD_PING);
            }
        }, Protocol.HEARTBEAT_INTERVAL_MS, Protocol.HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    private void listenLoop() {
        try {
            String line;
            while (connected && (line = in.readLine()) != null) {
                dispatchMessage(line);
            }
            if (!intentionalDisconnect) {
                handleServerDown("Server closed the connection unexpectedly (EOF).");
            }
        } catch (SocketException e) {
            if (!intentionalDisconnect) {
                handleServerDown("Connection lost: Server is unreachable (" + e.getMessage() + ").");
            }
        } catch (IOException e) {
            if (!intentionalDisconnect) {
                handleServerDown("Network I/O error: " + e.getMessage());
            }
        }
    }

    private void dispatchMessage(String line) {
        String[] t = Protocol.parse(line);
        if (t.length == 0) return;

        switch (t[0]) {
            case Protocol.RESP_PONG:
                break;
            case Protocol.RESP_OK:
                if (t.length >= 3) {
                    callback.onAuthSuccess(t[1], t[2]);
                }
                break;
            case Protocol.RESP_ERROR:
                callback.onAuthError(t.length >= 2 ? t[1] : "Unknown server error.");
                break;
            case Protocol.RESP_AUCTION_DATA:
            case Protocol.RESP_AUCTION_UPDATE:
                AuctionItem item = AuctionItem.fromProtocolTokens(t);
                if (item != null) callback.onAuctionUpdate(item);
                break;
            case Protocol.RESP_AUCTION_CLOSED:
                if (t.length >= 4) {
                    callback.onAuctionClosed(Integer.parseInt(t[1]), t[2], Double.parseDouble(t[3]));
                }
                break;
            case Protocol.RESP_BID_ACCEPTED:
                if (t.length >= 5) {
                    callback.onBidAccepted(Integer.parseInt(t[1]), t[2], Double.parseDouble(t[3]), t[4]);
                }
                break;
            case Protocol.RESP_BID_REJECTED:
                if (t.length >= 3) {
                    callback.onBidRejected(Integer.parseInt(t[1]), t[2]);
                }
                break;
            case Protocol.RESP_BID_HISTORY:
                if (t.length >= 3) {
                    int auctionId = Integer.parseInt(t[1]);
                    List<BidRecord> records = new ArrayList<>();
                    if (!t[2].isEmpty()) {
                        for (String entry : t[2].split(";")) {
                            String[] f = entry.split(",");
                            if (f.length >= 3) {
                                records.add(new BidRecord(0, auctionId, f[1], Double.parseDouble(f[2]), f[0]));
                            }
                        }
                    }
                    callback.onBidHistoryReceived(auctionId, records);
                }
                break;
            case Protocol.RESP_CHAT_MSG:
                if (t.length >= 4) {
                    callback.onChatMessage(t[1], t[2], t[3]);
                }
                break;
            case Protocol.RESP_USER_LIST:
                List<String> users = (t.length >= 2 && !t[1].isEmpty())
                        ? Arrays.asList(t[1].split(","))
                        : Collections.emptyList();
                callback.onUserListUpdated(users);
                break;
            case Protocol.RESP_SYSTEM_MSG:
                if (t.length >= 2) callback.onSystemMessage(t[1]);
                break;
            case Protocol.RESP_BYE:
                intentionalDisconnect = true;
                disconnectQuietly();
                break;
            default:
                break;
        }
    }

    private void handleServerDown(String reason) {
        if (!connected) return;
        disconnectQuietly();
        callback.onServerDisconnected(reason);
    }

    public synchronized void sendRaw(String line) {
        if (!connected || out == null) {
            callback.onServerDisconnected("Cannot send request: Not connected to server.");
            return;
        }
        out.println(line);
        if (out.checkError()) {
            handleServerDown("Failed to transmit packet: Server appears down.");
        }
    }

    public void register(String username, String password) {
        sendRaw(Protocol.build(Protocol.CMD_REGISTER, Protocol.sanitize(username), password));
    }

    public void login(String username, String password) {
        sendRaw(Protocol.build(Protocol.CMD_LOGIN, Protocol.sanitize(username), password));
    }

    public void createAuction(String title, String desc, long startPrice, int durationSec) {
        sendRaw(Protocol.build(Protocol.CMD_CREATE_AUCTION,
                Protocol.sanitize(title), Protocol.sanitize(desc),
                String.valueOf(startPrice), String.valueOf(durationSec)));
    }

    public void placeBid(int auctionId, long amount) {
        sendRaw(Protocol.build(Protocol.CMD_BID, String.valueOf(auctionId), String.valueOf(amount)));
    }

    public void requestBidHistory(int auctionId) {
        sendRaw(Protocol.build(Protocol.CMD_HISTORY, String.valueOf(auctionId)));
    }

    public void sendChat(String message) {
        sendRaw(Protocol.build(Protocol.CMD_CHAT, Protocol.sanitize(message)));
    }

    public void logout() {
        intentionalDisconnect = true;
        if (connected && out != null) {
            out.println(Protocol.CMD_LOGOUT);
        }
        disconnectQuietly();
    }

    public synchronized void disconnectQuietly() {
        connected = false;
        if (heartbeatScheduler != null) {
            heartbeatScheduler.shutdownNow();
            heartbeatScheduler = null;
        }
        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ignored) {}
    }
}
