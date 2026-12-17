package com.bidhub.test;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ClientCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Stub implementation of ClientCallback used to test server/client network behavior without a GUI.
 */
public class MockClientCallback implements ClientCallback {
    public final List<String> events = new ArrayList<>();
    public volatile boolean serverDownDetected = false;
    public volatile String serverDownReason = "";
    public volatile boolean loggedIn = false;
    public final CountDownLatch loginLatch = new CountDownLatch(1);
    public final CountDownLatch disconnectLatch = new CountDownLatch(1);
    public final CountDownLatch bidLatch = new CountDownLatch(1);

    @Override
    public synchronized void onConnected(String host, int port) {
        events.add("CONNECTED:" + host + ":" + port);
    }

    @Override
    public synchronized void onAuthSuccess(String action, String username) {
        events.add("AUTH_OK:" + action + ":" + username);
        if ("LOGIN".equals(action)) {
            loggedIn = true;
            loginLatch.countDown();
        }
    }

    @Override
    public synchronized void onAuthError(String reason) {
        events.add("AUTH_ERR:" + reason);
    }

    @Override
    public synchronized void onAuctionUpdate(AuctionItem item) {
        events.add("AUCTION_UPDATE:#" + item.getId() + ":" + (long) item.getCurrentBid());
    }

    @Override
    public synchronized void onAuctionClosed(int auctionId, String winner, double finalPrice) {
        events.add("CLOSED:#" + auctionId + ":" + winner);
    }

    @Override
    public synchronized void onBidAccepted(int auctionId, String bidder, double amount, String timestamp) {
        events.add("BID_OK:#" + auctionId + ":" + bidder + ":" + (long) amount);
        bidLatch.countDown();
    }

    @Override
    public synchronized void onBidRejected(int auctionId, String reason) {
        events.add("BID_REJECTED:#" + auctionId + ":" + reason);
    }

    @Override
    public synchronized void onBidHistoryReceived(int auctionId, List<BidRecord> records) {
        events.add("HISTORY:#" + auctionId + ":" + records.size());
    }

    @Override
    public synchronized void onChatMessage(String timestamp, String sender, String message) {
        events.add("CHAT:" + sender + ":" + message);
    }

    @Override
    public synchronized void onUserListUpdated(List<String> users) {
        events.add("USERS:" + users.size());
    }

    @Override
    public synchronized void onSystemMessage(String message) {
        events.add("SYS:" + message);
    }

    @Override
    public synchronized void onServerDisconnected(String reason) {
        serverDownDetected = true;
        serverDownReason = reason;
        events.add("SERVER_DOWN:" + reason);
        disconnectLatch.countDown();
    }

    public boolean awaitLogin(long timeoutMs) throws InterruptedException {
        return loginLatch.await(timeoutMs, TimeUnit.MILLISECONDS);
    }

    public boolean awaitDisconnect(long timeoutMs) throws InterruptedException {
        return disconnectLatch.await(timeoutMs, TimeUnit.MILLISECONDS);
    }
}
