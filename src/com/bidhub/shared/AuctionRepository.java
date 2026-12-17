package com.bidhub.shared;

import java.util.List;

/**
 * Data Access Interface abstracting database operations from server business logic.
 * Allows switching between SQLite JDBC, flat-file fallback, and in-memory test stubs.
 */
public interface AuctionRepository {
    void initialize();

    boolean registerUser(String username, String passwordHash);
    boolean authenticateUser(String username, String passwordHash);

    AuctionItem createAuction(String title, String description, double startingPrice,
                              String creator, int durationSeconds);
    List<AuctionItem> getAllAuctions();
    void updateAuctionState(int auctionId, double currentBid, String highestBidder,
                            int remainingSeconds, AuctionItem.Status status);

    void recordBid(int auctionId, String bidder, double amount, String timestamp);
    List<BidRecord> getBidHistory(int auctionId);

    void saveChatMessage(String sender, String content, String timestamp);
    List<ChatMessage> getRecentChatMessages(int limit);

    String getStorageEngineName();
}
