package com.bidhub.test;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.AuctionRepository;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ChatMessage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory stub implementation of AuctionRepository for isolated unit and load testing.
 */
public class MockAuctionRepository implements AuctionRepository {
    private final Map<String, String> users = new LinkedHashMap<>();
    private final Map<Integer, AuctionItem> auctions = new LinkedHashMap<>();
    private final List<BidRecord> bids = new ArrayList<>();
    private final List<ChatMessage> chats = new ArrayList<>();
    private int nextAuctionId = 1;
    private int nextBidId = 1;
    private int nextChatId = 1;

    @Override
    public void initialize() {}

    @Override
    public synchronized boolean registerUser(String username, String passwordHash) {
        if (users.containsKey(username)) return false;
        users.put(username, passwordHash);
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
            if (status == AuctionItem.Status.CLOSED) item.close();
        }
    }

    @Override
    public synchronized void recordBid(int auctionId, String bidder, double amount, String timestamp) {
        bids.add(new BidRecord(nextBidId++, auctionId, bidder, amount, timestamp));
    }

    @Override
    public synchronized List<BidRecord> getBidHistory(int auctionId) {
        List<BidRecord> out = new ArrayList<>();
        for (BidRecord b : bids) {
            if (b.getAuctionId() == auctionId) out.add(b);
        }
        return out;
    }

    @Override
    public synchronized void saveChatMessage(String sender, String content, String timestamp) {
        chats.add(new ChatMessage(nextChatId++, sender, content, timestamp));
    }

    @Override
    public synchronized List<ChatMessage> getRecentChatMessages(int limit) {
        int start = Math.max(0, chats.size() - limit);
        return new ArrayList<>(chats.subList(start, chats.size()));
    }

    @Override
    public String getStorageEngineName() {
        return "In-Memory Mock Stub";
    }
}
