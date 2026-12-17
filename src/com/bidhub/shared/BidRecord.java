package com.bidhub.shared;

/**
 * Immutable record of an accepted bid persisted in the database.
 */
public class BidRecord {
    private final int id;
    private final int auctionId;
    private final String bidder;
    private final double amount;
    private final String timestamp;

    public BidRecord(int id, int auctionId, String bidder, double amount, String timestamp) {
        this.id = id;
        this.auctionId = auctionId;
        this.bidder = bidder;
        this.amount = amount;
        this.timestamp = timestamp;
    }

    public int getId() { return id; }
    public int getAuctionId() { return auctionId; }
    public String getBidder() { return bidder; }
    public double getAmount() { return amount; }
    public String getTimestamp() { return timestamp; }
}
