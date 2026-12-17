package com.bidhub.shared;

import java.util.List;

/**
 * Server-side service interface defining core auction & authentication operations.
 */
public interface AuctionService {
    String register(String username, String password);
    String login(String username, String password);
    AuctionItem createAuction(String title, String description, double startingPrice,
                              String creator, int durationSeconds);
    String placeBid(int auctionId, String bidder, double amount);
    List<AuctionItem> listAuctions();
    List<BidRecord> getBidHistory(int auctionId);
}
