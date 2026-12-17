# BidHub — Real-Time Live Auction & Chat System

**EF234302 Object-Oriented Programming (Class D) — Final Exam Project**
- **Author:** Bayu Setyo Nugroho (NRP: `5025251061`)
- **Contribution:** 100% (Solo — Server, Client, DB & DB Connectivity, GUI, Testing & Documentation)
- **Tech Stack:** Java 17+, Java Swing GUI, TCP Sockets (`java.net.Socket` / `ServerSocket`), SQLite JDBC (with automatic FileDB fallback)

## Features
- **Multithreaded TCP Client-Server Architecture:** Handles multiple concurrent bidders via `ExecutorService` and per-client `ClientHandler` threads.
- **Thread-Safe Bidding Engine:** Uses `synchronized` atomic validation in `AuctionEngine` to prevent race conditions when concurrent bids arrive simultaneously.
- **Real-Time Live Chat & Online Presence:** Broadcasts chat messages, bid alerts, auction countdowns, and active user lists to all connected clients.
- **Database Persistence (Repository Pattern):** Connects to SQLite via `java.sql.*` (`SqliteDatabaseManager`) with zero-dependency fallback (`FileDatabaseManager`) if `sqlite-jdbc.jar` is not present.
- **Fault Tolerance & Exception Handling:**
  - **Client Down Detection:** Server enforces socket read timeout (`15s`) + `PING/PONG` heartbeat (`5s`) and catches `EOF`/`SocketException` to clean up dead sessions and notify remaining users.
  - **Server Down Detection:** Client listener detects broken pipes / `EOF` / `ConnectException`, updates the GUI status badge to **SERVER DOWN**, disables bidding controls safely, and enables one-click **Reconnect**.

## Project Structure
```text
BidHub/
├── src/com/bidhub/
│   ├── shared/   # Protocol, Models (User, AuctionItem, BidRecord, ChatMessage), Interfaces
│   ├── db/       # DatabaseFactory, SqliteDatabaseManager (JDBC), FileDatabaseManager
│   ├── server/   # BidHubServer, AuctionEngine, ClientHandler
│   ├── client/   # BidHubClient (Socket + Heartbeat), BidHubGUI (Java Swing)
│   └── test/     # Stubs, CrossComponentTest, MultithreadedBidTest, DistributedFaultTest
├── lib/          # Place optional sqlite-jdbc-*.jar here
├── run_server.bat / run_server.sh
├── run_client.bat / run_client.sh
├── run_tests.bat  / run_tests.sh
└── pom.xml
```

## Quick Start

### Windows
1. Double-click `run_server.bat` (or run in Command Prompt) to compile and start the server on port `5555`.
2. Double-click `run_client.bat` twice to open two client windows, register two accounts, and test live bidding & chat.
3. Run `run_tests.bat` to execute the automated Cross-Component, Multithreaded (20 threads), and Distributed Fault tests.

### Linux / macOS
```bash
chmod +x run_server.sh run_client.sh run_tests.sh
./run_server.sh
# In another terminal:
./run_client.sh
# Run automated tests:
./run_tests.sh
```

### Distributed (LAN) Testing
Start the server on PC A, check PC A's local IP (`ipconfig` / `ip addr`), then enter PC A's IP address and port `5555` in the BidHub Client login dialog on PC B.
