package com.bidhub.shared;

/**
 * Domain entity representing an auction lot in BidHub.
 */
public class AuctionItem {
    public enum Status {
        OPEN, CLOSED
    }

    private final int id;
    private final String title;
    private final String description;
    private final double startingPrice;
    private double currentBid;
    private String highestBidder;
    private final String creator;
    private int remainingSeconds;
    private Status status;

    public AuctionItem(int id, String title, String description, double startingPrice,
                       double currentBid, String highestBidder, String creator,
                       int remainingSeconds, Status status) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.startingPrice = startingPrice;
        this.currentBid = currentBid;
        this.highestBidder = highestBidder == null ? "None" : highestBidder;
        this.creator = creator;
        this.remainingSeconds = Math.max(0, remainingSeconds);
        this.status = status;
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public double getStartingPrice() { return startingPrice; }
    public synchronized double getCurrentBid() { return currentBid; }
    public synchronized String getHighestBidder() { return highestBidder; }
    public String getCreator() { return creator; }
    public synchronized int getRemainingSeconds() { return remainingSeconds; }
    public synchronized Status getStatus() { return status; }

    public synchronized void updateBid(double newBid, String bidder) {
        this.currentBid = newBid;
        this.highestBidder = bidder;
    }

    public synchronized boolean tickSecond() {
        if (status != Status.OPEN) return false;
        if (remainingSeconds > 0) {
            remainingSeconds--;
        }
        if (remainingSeconds <= 0) {
            status = Status.CLOSED;
            return true; // just closed
        }
        return false;
    }

    public synchronized void close() {
        this.status = Status.CLOSED;
        this.remainingSeconds = 0;
    }

    /** Serializes into protocol payload fields after the command token. */
    public synchronized String toProtocolString(String command) {
        return Protocol.build(
                command,
                String.valueOf(id),
                Protocol.sanitize(title),
                Protocol.sanitize(description),
                String.valueOf((long) startingPrice),
                String.valueOf((long) currentBid),
                Protocol.sanitize(highestBidder),
                Protocol.sanitize(creator),
                String.valueOf(remainingSeconds),
                status.name()
        );
    }

    public static AuctionItem fromProtocolTokens(String[] tokens) {
        if (tokens.length < 10) return null;
        return new AuctionItem(
                Integer.parseInt(tokens[1]),
                tokens[2],
                tokens[3],
                Double.parseDouble(tokens[4]),
                Double.parseDouble(tokens[5]),
                tokens[6],
                tokens[7],
                Integer.parseInt(tokens[8]),
                Status.valueOf(tokens[9])
        );
    }
}
