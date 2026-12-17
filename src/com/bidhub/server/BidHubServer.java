package com.bidhub.server;

import com.bidhub.db.DatabaseFactory;
import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.AuctionRepository;
import com.bidhub.shared.Protocol;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Multithreaded TCP Socket Server for BidHub Live Auction & Chat.
 * Manages client threads, auction countdown timers, broadcasts, and disconnect detection.
 */
public class BidHubServer {
    private final int port;
    private final AuctionRepository repository;
    private final AuctionEngine engine;
    private final Set<ClientHandler> clients = ConcurrentHashMap.newKeySet();
    private final ExecutorService clientPool = Executors.newCachedThreadPool();
    private final ScheduledExecutorService timerScheduler = Executors.newSingleThreadScheduledExecutor();

    private ServerSocket serverSocket;
    private volatile boolean running = false;

    public BidHubServer(int port, AuctionRepository repository) {
        this.port = port;
        this.repository = repository;
        this.engine = new AuctionEngine(repository);
    }

    public AuctionEngine getEngine() {
        return engine;
    }

    public int getConnectedClientCount() {
        return clients.size();
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;
        System.out.println("====================================================");
        System.out.println("  BidHub Live Auction Server started on port " + port);
        System.out.println("  Storage Engine : " + repository.getStorageEngineName());
        System.out.println("  Waiting for client connections...");
        System.out.println("====================================================");

        // Tick auction countdowns every 1 second and broadcast updates
        timerScheduler.scheduleAtFixedRate(this::onTimerTick, 1, 1, TimeUnit.SECONDS);

        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                System.out.println("[Server] Incoming connection from " + clientSocket.getRemoteSocketAddress());
                ClientHandler handler = new ClientHandler(clientSocket, this, engine);
                clients.add(handler);
                clientPool.submit(handler);
            } catch (SocketException e) {
                if (running) {
                    System.err.println("[Server] Socket accept error: " + e.getMessage());
                }
            }
        }
    }

    /** Starts the server asynchronously (useful for automated distributed tests). */
    public void startAsync() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;
        timerScheduler.scheduleAtFixedRate(this::onTimerTick, 1, 1, TimeUnit.SECONDS);
        Thread acceptThread = new Thread(() -> {
            while (running) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    ClientHandler handler = new ClientHandler(clientSocket, this, engine);
                    clients.add(handler);
                    clientPool.submit(handler);
                } catch (IOException e) {
                    if (running) {
                        System.err.println("[Server] Accept error: " + e.getMessage());
                    }
                }
            }
        }, "BidHub-AcceptThread");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void onTimerTick() {
        try {
            List<AuctionItem> closed = engine.tickAllTimers();
            for (AuctionItem item : closed) {
                broadcast(Protocol.build(Protocol.RESP_AUCTION_CLOSED,
                        String.valueOf(item.getId()),
                        item.getHighestBidder(),
                        String.valueOf((long) item.getCurrentBid())));
                broadcast(item.toProtocolString(Protocol.RESP_AUCTION_UPDATE));
                broadcastSystem("Auction #" + item.getId() + " (" + item.getTitle()
                        + ") CLOSED! Winner: " + item.getHighestBidder()
                        + " @ Rp " + (long) item.getCurrentBid());
            }
            // Periodic timer sync broadcast every 5 seconds
            for (AuctionItem item : engine.listAuctions()) {
                if (item.getStatus() == AuctionItem.Status.OPEN && item.getRemainingSeconds() % 5 == 0) {
                    broadcast(item.toProtocolString(Protocol.RESP_AUCTION_UPDATE));
                }
            }
        } catch (Exception e) {
            System.err.println("[Server] Timer tick error: " + e.getMessage());
        }
    }

    public boolean isUserOnline(String username) {
        for (ClientHandler c : clients) {
            if (username.equals(c.getUsername())) return true;
        }
        return false;
    }

    public void broadcast(String protocolLine) {
        for (ClientHandler client : clients) {
            if (client.isAuthenticated()) {
                client.sendMessage(protocolLine);
            }
        }
    }

    public void broadcastSystem(String message) {
        broadcast(Protocol.build(Protocol.RESP_SYSTEM_MSG, Protocol.sanitize(message)));
    }

    public String buildUserListMessage() {
        List<String> online = new ArrayList<>();
        for (ClientHandler c : clients) {
            if (c.isAuthenticated()) online.add(c.getUsername());
        }
        return Protocol.build(Protocol.RESP_USER_LIST, String.join(",", online));
    }

    public void broadcastUserList() {
        broadcast(buildUserListMessage());
    }

    public void onClientDisconnected(ClientHandler handler, String remoteAddr) {
        boolean removed = clients.remove(handler);
        if (removed) {
            String user = handler.getUsername();
            System.out.println("[Server] Client disconnected: "
                    + (user != null ? user : remoteAddr) + " (active=" + clients.size() + ")");
            if (user != null) {
                broadcastUserList();
                broadcastSystem(user + " disconnected from the auction room.");
            }
        }
    }

    public void stop() {
        running = false;
        for (ClientHandler client : new ArrayList<>(clients)) {
            client.disconnect("Server shutting down");
        }
        clients.clear();
        timerScheduler.shutdownNow();
        clientPool.shutdownNow();
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {}
        System.out.println("[Server] BidHub Server stopped.");
    }

    public static void main(String[] args) {
        int port = Protocol.DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {}
        }
        AuctionRepository repo = DatabaseFactory.createRepository("bidhub.db");
        BidHubServer server = new BidHubServer(port, repo);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("[Server] Fatal startup error on port " + port + ": " + e.getMessage());
        }
    }
}
