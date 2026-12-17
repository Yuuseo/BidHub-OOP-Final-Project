package com.bidhub.server;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.AuctionRepository;
import com.bidhub.shared.AuctionService;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ChatMessage;
import com.bidhub.shared.Protocol;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thread-safe core business logic for BidHub auctions.
 * Synchronizes bid validation and state updates to prevent race conditions under concurrent bidding.
 */
public class AuctionEngine implements AuctionService {
    private final AuctionRepository repository;
    private final Map<Integer, AuctionItem> activeAuctions = new LinkedHashMap<>();

    public AuctionEngine(AuctionRepository repository) {
        this.repository = repository;
        loadFromRepository();
    }

    private synchronized void loadFromRepository() {
        activeAuctions.clear();
        for (AuctionItem item : repository.getAllAuctions()) {
            activeAuctions.put(item.getId(), item);
        }
    }

    public static String hashPassword(String rawPassword) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(rawPassword.hashCode());
        }
    }

    @Override
    public synchronized String register(String username, String password) {
        String cleanUser = Protocol.sanitize(username);
        if (cleanUser.length() < 3) {
            return "ERROR:Username must be at least 3 characters.";
        }
        if (password == null || password.length() < 4) {
            return "ERROR:Password must be at least 4 characters.";
        }
        boolean created = repository.registerUser(cleanUser, hashPassword(password));
        return created ? "OK" : "ERROR:Username already exists.";
    }

    @Override
    public synchronized String login(String username, String password) {
        String cleanUser = Protocol.sanitize(username);
        if (cleanUser.isEmpty() || password == null || password.isEmpty()) {
            return "ERROR:Username and password are required.";
        }
        boolean valid = repository.authenticateUser(cleanUser, hashPassword(password));
        return valid ? "OK" : "ERROR:Invalid username or password.";
    }

    @Override
    public synchronized AuctionItem createAuction(String title, String description,
                                                  double startingPrice, String creator,
                                                  int durationSeconds) {
        if (title == null || title.trim().isEmpty()) {
            throw new IllegalArgumentException("Auction title cannot be empty.");
        }
        if (startingPrice <= 0) {
            throw new IllegalArgumentException("Starting price must be positive.");
        }
        int safeDuration = Math.max(30, Math.min(3600, durationSeconds));
        AuctionItem created = repository.createAuction(
                Protocol.sanitize(title),
                Protocol.sanitize(description == null ? "-" : description),
                startingPrice,
                Protocol.sanitize(creator),
                safeDuration
        );
        activeAuctions.put(created.getId(), created);
        return created;
    }

    /**
     * Atomically validates and applies a bid.
     * Returns "OK|<timestamp>" on success or "ERROR|<reason>" on rejection.
     */
    @Override
    public synchronized String placeBid(int auctionId, String bidder, double amount) {
        AuctionItem item = activeAuctions.get(auctionId);
        if (item == null) {
            return "ERROR|Auction lot #" + auctionId + " not found.";
        }
        if (item.getStatus() != AuctionItem.Status.OPEN) {
            return "ERROR|Auction lot #" + auctionId + " is already CLOSED.";
        }
        if (amount <= item.getCurrentBid()) {
            return "ERROR|Bid must exceed current highest bid (Rp " + (long) item.getCurrentBid() + ").";
        }
        if (bidder.equals(item.getHighestBidder())) {
            return "ERROR|You are already the highest bidder on this lot.";
        }

        String ts = Protocol.nowTime();
        item.updateBid(amount, bidder);
        repository.updateAuctionState(auctionId, amount, bidder, item.getRemainingSeconds(), item.getStatus());
        repository.recordBid(auctionId, bidder, amount, ts);
        return "OK|" + ts;
    }

    /** Advances all OPEN auction timers by 1 second and returns items that just closed. */
    public synchronized List<AuctionItem> tickAllTimers() {
        List<AuctionItem> newlyClosed = new ArrayList<>();
        for (AuctionItem item : activeAuctions.values()) {
            if (item.getStatus() == AuctionItem.Status.OPEN) {
                boolean closedNow = item.tickSecond();
                if (closedNow) {
                    repository.updateAuctionState(item.getId(), item.getCurrentBid(),
                            item.getHighestBidder(), 0, AuctionItem.Status.CLOSED);
                    newlyClosed.add(item);
                } else if (item.getRemainingSeconds() % 10 == 0) {
                    repository.updateAuctionState(item.getId(), item.getCurrentBid(),
                            item.getHighestBidder(), item.getRemainingSeconds(), AuctionItem.Status.OPEN);
                }
            }
        }
        return newlyClosed;
    }

    public synchronized AuctionItem getAuction(int auctionId) {
        return activeAuctions.get(auctionId);
    }

    @Override
    public synchronized List<AuctionItem> listAuctions() {
        return new ArrayList<>(activeAuctions.values());
    }

    @Override
    public synchronized List<BidRecord> getBidHistory(int auctionId) {
        return repository.getBidHistory(auctionId);
    }

    public synchronized void saveChat(String sender, String message, String timestamp) {
        repository.saveChatMessage(sender, message, timestamp);
    }

    public synchronized List<ChatMessage> getRecentChats(int limit) {
        return repository.getRecentChatMessages(limit);
    }
}
