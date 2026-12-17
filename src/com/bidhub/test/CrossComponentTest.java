package com.bidhub.test;

import com.bidhub.server.AuctionEngine;
import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.Protocol;

/**
 * Interface & Cross-Component Test Suite:
 * - Module A (Engine) tested against Module B (MockAuctionRepository Stub)
 * - Protocol serialization/deserialization boundary verification
 */
public class CrossComponentTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  [PASS] " + name);
        } else {
            failed++;
            System.err.println("  [FAIL] " + name);
        }
    }

    public static void main(String[] args) {
        System.out.println("=== 1. Cross-Component & Stub Interface Tests ===");
        MockAuctionRepository stubDb = new MockAuctionRepository();
        AuctionEngine engine = new AuctionEngine(stubDb);

        // User registration & duplicate rejection
        check("Register new user 'bayu'", "OK".equals(engine.register("bayu", "secret123")));
        check("Reject duplicate username 'bayu'", engine.register("bayu", "otherpass").startsWith("ERROR"));
        check("Authenticate valid credentials", "OK".equals(engine.login("bayu", "secret123")));
        check("Reject invalid password", engine.login("bayu", "wrong").startsWith("ERROR"));

        // Auction creation & bid validation rules
        AuctionItem lot = engine.createAuction("Laptop Gaming", "RTX 4060", 10000000, "bayu", 120);
        check("Auction created with OPEN status", lot.getStatus() == AuctionItem.Status.OPEN);
        check("Reject bid lower than starting price",
                engine.placeBid(lot.getId(), "alice", 9500000).startsWith("ERROR"));
        check("Accept valid higher bid by 'alice'",
                engine.placeBid(lot.getId(), "alice", 10500000).startsWith("OK|"));
        check("Reject consecutive self-outbid by 'alice'",
                engine.placeBid(lot.getId(), "alice", 11000000).startsWith("ERROR"));
        check("Accept outbid by 'charlie'",
                engine.placeBid(lot.getId(), "charlie", 11200000).startsWith("OK|"));
        check("Stub DB recorded exactly 2 bids", engine.getBidHistory(lot.getId()).size() == 2);

        // Protocol round-trip test
        String wire = lot.toProtocolString(Protocol.RESP_AUCTION_UPDATE);
        AuctionItem decoded = AuctionItem.fromProtocolTokens(Protocol.parse(wire));
        check("Protocol round-trip preserves ID & bid",
                decoded != null && decoded.getId() == lot.getId()
                        && (long) decoded.getCurrentBid() == 11200000L);

        System.out.println("Result: " + passed + " passed, " + failed + " failed.\n");
        if (failed > 0) System.exit(1);
    }
}
