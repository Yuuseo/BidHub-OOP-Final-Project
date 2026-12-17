package com.bidhub.test;

import com.bidhub.client.BidHubClient;
import com.bidhub.server.BidHubServer;

import java.io.IOException;

/**
 * Distributed Socket & Fault-Tolerance Test:
 * 1. Client connects to real TCP ServerSocket -> authenticates -> client disconnects -> server detects it.
 * 2. Server shuts down unexpectedly -> connected client detects SERVER DOWN without crashing.
 * 3. Client attempts connection to dead server -> clean IOException handled.
 */
public class DistributedFaultTest {
    public static void main(String[] args) throws Exception {
        System.out.println("=== 3. Distributed Socket & Fault-Tolerance Tests ===");
        int testPort = 5678;
        MockAuctionRepository stubDb = new MockAuctionRepository();
        BidHubServer server = new BidHubServer(testPort, stubDb);
        server.startAsync();
        Thread.sleep(200);

        // Scenario A: Client connects, registers, logs in, then drops -> Server detects Client Down
        MockClientCallback cbA = new MockClientCallback();
        BidHubClient clientA = new BidHubClient(cbA);
        clientA.connect("127.0.0.1", testPort);
        clientA.register("testerA", "pass1234");
        Thread.sleep(150);
        clientA.login("testerA", "pass1234");
        boolean loggedInA = cbA.awaitLogin(2000);
        System.out.println("  [" + (loggedInA ? "PASS" : "FAIL") + "] Client A connected & authenticated over TCP");

        // Force abrupt client socket close (simulating client crash)
        clientA.disconnectQuietly();
        Thread.sleep(300);
        boolean serverDetectedClientDown = server.getConnectedClientCount() == 0;
        System.out.println("  [" + (serverDetectedClientDown ? "PASS" : "FAIL")
                + "] Server detected abrupt Client Down (active clients = " + server.getConnectedClientCount() + ")");

        // Scenario B: Client B connected -> Server stops abruptly -> Client B detects Server Down
        MockClientCallback cbB = new MockClientCallback();
        BidHubClient clientB = new BidHubClient(cbB);
        clientB.connect("127.0.0.1", testPort);
        clientB.register("testerB", "pass1234");
        Thread.sleep(150);
        clientB.login("testerB", "pass1234");
        cbB.awaitLogin(2000);

        server.stop();
        boolean clientDetectedServerDown = cbB.awaitDisconnect(3000) && cbB.serverDownDetected;
        System.out.println("  [" + (clientDetectedServerDown ? "PASS" : "FAIL")
                + "] Client B detected Server Down (" + cbB.serverDownReason + ")");

        // Scenario C: Connecting while server is down raises clean IOException
        boolean caughtConnectError = false;
        try {
            BidHubClient clientC = new BidHubClient(new MockClientCallback());
            clientC.connect("127.0.0.1", testPort);
        } catch (IOException e) {
            caughtConnectError = true;
            System.out.println("  [PASS] Connection error handled cleanly when server is down (" + e.getMessage() + ")");
        }
        if (!caughtConnectError) {
            System.err.println("  [FAIL] Expected IOException when connecting to stopped server");
        }

        System.out.println();
        if (!loggedInA || !serverDetectedClientDown || !clientDetectedServerDown || !caughtConnectError) {
            System.exit(1);
        }
    }
}
