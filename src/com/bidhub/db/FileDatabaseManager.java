package com.bidhub.db;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.AuctionRepository;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ChatMessage;
import com.bidhub.shared.Protocol;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Zero-dependency flat-file persistence fallback implementing AuctionRepository.
 * Automatically activated if sqlite-jdbc JAR is not present on the runtime classpath.
 */
public class FileDatabaseManager implements AuctionRepository {
    private final Path dataDir;
    private final Path usersFile;
    private final Path auctionsFile;
    private final Path bidsFile;
    private final Path chatFile;

    private final Map<String, String> users = new LinkedHashMap<>();
    private final Map<Integer, AuctionItem> auctions = new LinkedHashMap<>();
    private final List<BidRecord> bids = new ArrayList<>();
    private final List<ChatMessage> chats = new ArrayList<>();
    private int nextAuctionId = 1;
    private int nextBidId = 1;
    private int nextChatId = 1;

    public FileDatabaseManager(String directory) {
        this.dataDir = Paths.get(directory);
        this.usersFile = dataDir.resolve("users.db");
        this.auctionsFile = dataDir.resolve("auctions.db");
        this.bidsFile = dataDir.resolve("bids.db");
        this.chatFile = dataDir.resolve("chat.db");
    }

    @Override
    public synchronized void initialize() {
        try {
            Files.createDirectories(dataDir);
            loadUsers();
            loadAuctions();
            loadBids();
            loadChats();
        } catch (IOException e) {
            System.err.println("[FileDB] Init warning: " + e.getMessage());
        }

        if (auctions.isEmpty()) {
            createAuction("Mechanical Keyboard Keychron K2",
                    "Hot-swappable RGB wireless mechanical keyboard, mint condition",
                    850000, "admin", 300);
            createAuction("ThinkPad T14 Gen 3 (16GB/512GB)",
                    "Refurbished business laptop ideal for coding & Linux",
                    7500000, "admin", 420);
            createAuction("Sony WH-1000XM5 Headphones",
                    "Active noise cancelling wireless headphones with carry case",
                    3200000, "admin", 360);
        }
    }

    private void loadUsers() throws IOException {
        if (!Files.exists(usersFile)) return;
        try (BufferedReader br = Files.newBufferedReader(usersFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                if (p.length >= 2) users.put(p[0], p[1]);
            }
        }
    }

    private void loadAuctions() throws IOException {
        if (!Files.exists(auctionsFile)) return;
        try (BufferedReader br = Files.newBufferedReader(auctionsFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                if (p.length >= 9) {
                    int id = Integer.parseInt(p[0]);
                    AuctionItem item = new AuctionItem(
                            id, p[1], p[2], Double.parseDouble(p[3]), Double.parseDouble(p[4]),
                            p[5], p[6], Integer.parseInt(p[7]), AuctionItem.Status.valueOf(p[8])
                    );
                    auctions.put(id, item);
                    nextAuctionId = Math.max(nextAuctionId, id + 1);
                }
            }
        }
    }

    private void loadBids() throws IOException {
        if (!Files.exists(bidsFile)) return;
        try (BufferedReader br = Files.newBufferedReader(bidsFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                if (p.length >= 5) {
                    int id = Integer.parseInt(p[0]);
                    bids.add(new BidRecord(id, Integer.parseInt(p[1]), p[2], Double.parseDouble(p[3]), p[4]));
                    nextBidId = Math.max(nextBidId, id + 1);
                }
            }
        }
    }

    private void loadChats() throws IOException {
        if (!Files.exists(chatFile)) return;
        try (BufferedReader br = Files.newBufferedReader(chatFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                if (p.length >= 4) {
                    int id = Integer.parseInt(p[0]);
                    chats.add(new ChatMessage(id, p[1], p[2], p[3]));
                    nextChatId = Math.max(nextChatId, id + 1);
                }
            }
        }
    }

    private void saveAllAuctions() {
        try (BufferedWriter bw = Files.newBufferedWriter(auctionsFile, StandardCharsets.UTF_8)) {
            for (AuctionItem item : auctions.values()) {
                bw.write(Protocol.build(
                        String.valueOf(item.getId()),
                        Protocol.sanitize(item.getTitle()),
                        Protocol.sanitize(item.getDescription()),
                        String.valueOf((long) item.getStartingPrice()),
                        String.valueOf((long) item.getCurrentBid()),
                        Protocol.sanitize(item.getHighestBidder()),
                        Protocol.sanitize(item.getCreator()),
                        String.valueOf(item.getRemainingSeconds()),
                        item.getStatus().name()
                ));
                bw.newLine();
            }
        } catch (IOException e) {
            System.err.println("[FileDB] saveAllAuctions error: " + e.getMessage());
        }
    }

    private void appendLine(Path file, String line) {
        try (BufferedWriter bw = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            bw.write(line);
            bw.newLine();
        } catch (IOException e) {
            System.err.println("[FileDB] appendLine error: " + e.getMessage());
        }
    }

    @Override
    public synchronized boolean registerUser(String username, String passwordHash) {
        if (users.containsKey(username)) return false;
        users.put(username, passwordHash);
        appendLine(usersFile, Protocol.build(Protocol.sanitize(username), passwordHash));
        return true;
    }

    @Override
    public synchronized boolean authenticateUser(String username, String passwordHash) {
        return passwordHash.equals(users.get(username));
    }

    @Override
    public synchronized AuctionItem createAuction(String title, String description,
                                                  double startingPrice, String creator,
                                                  int durationSeconds) {
        int id = nextAuctionId++;
        AuctionItem item = new AuctionItem(id, title, description, startingPrice, startingPrice,
                "None", creator, durationSeconds, AuctionItem.Status.OPEN);
        auctions.put(id, item);
        saveAllAuctions();
        return item;
    }

    @Override
    public synchronized List<AuctionItem> getAllAuctions() {
        return new ArrayList<>(auctions.values());
    }

    @Override
    public synchronized void updateAuctionState(int auctionId, double currentBid,
                                                String highestBidder, int remainingSeconds,
                                                AuctionItem.Status status) {
        AuctionItem item = auctions.get(auctionId);
        if (item != null) {
            item.updateBid(currentBid, highestBidder);
            if (status == AuctionItem.Status.CLOSED) {
                item.close();
            }
            saveAllAuctions();
        }
    }

    @Override
    public synchronized void recordBid(int auctionId, String bidder, double amount, String timestamp) {
        int id = nextBidId++;
        BidRecord rec = new BidRecord(id, auctionId, bidder, amount, timestamp);
        bids.add(rec);
        appendLine(bidsFile, Protocol.build(String.valueOf(id), String.valueOf(auctionId),
                Protocol.sanitize(bidder), String.valueOf((long) amount), timestamp));
    }

    @Override
    public synchronized List<BidRecord> getBidHistory(int auctionId) {
        List<BidRecord> result = new ArrayList<>();
        for (int i = bids.size() - 1; i >= 0 && result.size() < 30; i--) {
            if (bids.get(i).getAuctionId() == auctionId) {
                result.add(bids.get(i));
            }
        }
        return result;
    }

    @Override
    public synchronized void saveChatMessage(String sender, String content, String timestamp) {
        int id = nextChatId++;
        chats.add(new ChatMessage(id, sender, content, timestamp));
        appendLine(chatFile, Protocol.build(String.valueOf(id), Protocol.sanitize(sender),
                Protocol.sanitize(content), timestamp));
    }

    @Override
    public synchronized List<ChatMessage> getRecentChatMessages(int limit) {
        int start = Math.max(0, chats.size() - limit);
        return new ArrayList<>(chats.subList(start, chats.size()));
    }

    @Override
    public String getStorageEngineName() {
        return "Built-in FileDB (SQLite Fallback)";
    }
}
