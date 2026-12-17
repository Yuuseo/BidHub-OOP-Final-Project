package com.bidhub.shared;

import java.util.List;

/**
 * Client-side callback interface decouples network socket layer (BidHubClient)
 * from the Swing GUI (BidHubGUI) and enables automated stub-based testing.
 */
public interface ClientCallback {
    void onConnected(String host, int port);
    void onAuthSuccess(String action, String username);
    void onAuthError(String reason);
    void onAuctionUpdate(AuctionItem item);
    void onAuctionClosed(int auctionId, String winner, double finalPrice);
    void onBidAccepted(int auctionId, String bidder, double amount, String timestamp);
    void onBidRejected(int auctionId, String reason);
    void onBidHistoryReceived(int auctionId, List<BidRecord> records);
    void onChatMessage(String timestamp, String sender, String message);
    void onUserListUpdated(List<String> users);
    void onSystemMessage(String message);
    void onServerDisconnected(String reason);
}
