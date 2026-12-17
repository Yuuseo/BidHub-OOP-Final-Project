package com.bidhub.test;

import com.bidhub.server.AuctionEngine;
import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.BidRecord;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Multithreaded Concurrency Test:
 * Spawns 20 threads simultaneously placing bids on the same auction lot
 * to verify thread-safety (synchronized) and absence of race conditions.
 */
public class MultithreadedBidTest {
    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== 2. Multithreaded Concurrent Bidding Test (20 Threads) ===");
        MockAuctionRepository stubDb = new MockAuctionRepository();
        AuctionEngine engine = new AuctionEngine(stubDb);
        AuctionItem lot = engine.createAuction("Limited GPU RTX 5090", "Concurrency Stress Lot",
                1000000, "admin", 300);

        int numThreads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(numThreads);
        CountDownLatch ready = new CountDownLatch(numThreads);
        CountDownLatch startGun = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(numThreads);
        AtomicInteger acceptedCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        for (int i = 1; i <= numThreads; i++) {
            final String bidder = "bidder_" + i;
            final double bidAmount = 1000000 + (i * 50000);
            pool.submit(() -> {
                ready.countDown();
                try {
                    startGun.await();
                    String res = engine.placeBid(lot.getId(), bidder, bidAmount);
                    if (res.startsWith("OK|")) {
                        acceptedCount.incrementAndGet();
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                } finally {
                    done.countDown();
                }
            });
        }

        ready.await();
        long t0 = System.nanoTime();
        startGun.countDown();
        done.await();
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000;
        pool.shutdown();

        List<BidRecord> history = engine.getBidHistory(lot.getId());
        boolean strictlyIncreasing = true;
        double prev = 0;
        for (BidRecord rec : history) {
            if (rec.getAmount() <= prev) strictlyIncreasing = false;
            prev = rec.getAmount();
        }

        boolean maxBidReached = (long) lot.getCurrentBid() == 2000000L;
        boolean countMatches = history.size() == acceptedCount.get();

        System.out.println("  Elapsed time     : " + elapsedMs + " ms");
        System.out.println("  Accepted bids    : " + acceptedCount.get() + " | Rejected: " + rejectedCount.get());
        System.out.println("  Final highest bid: Rp " + (long) lot.getCurrentBid() + " by " + lot.getHighestBidder());
        System.out.println("  [" + (strictlyIncreasing ? "PASS" : "FAIL") + "] Strictly monotonic bid sequence");
        System.out.println("  [" + (maxBidReached ? "PASS" : "FAIL") + "] Highest concurrent bid (Rp 2000000) won");
        System.out.println("  [" + (countMatches ? "PASS" : "FAIL") + "] Repository record count matches accepted bids\n");

        if (!strictlyIncreasing || !maxBidReached || !countMatches) {
            System.exit(1);
        }
    }
}
