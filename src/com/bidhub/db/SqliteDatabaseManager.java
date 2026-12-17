package com.bidhub.db;

import com.bidhub.shared.AuctionItem;
import com.bidhub.shared.AuctionRepository;
import com.bidhub.shared.BidRecord;
import com.bidhub.shared.ChatMessage;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * JDBC-based SQLite persistence layer for BidHub.
 * Uses only standard java.sql.* APIs at compile time; requires sqlite-jdbc JAR at runtime.
 */
public class SqliteDatabaseManager implements AuctionRepository {
    private final String jdbcUrl;

    public SqliteDatabaseManager(String dbFilePath) {
        this.jdbcUrl = "jdbc:sqlite:" + dbFilePath;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    @Override
    public synchronized void initialize() {
        String createUsers = "CREATE TABLE IF NOT EXISTS users ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "username TEXT UNIQUE NOT NULL, "
                + "password_hash TEXT NOT NULL)";

        String createAuctions = "CREATE TABLE IF NOT EXISTS auctions ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "title TEXT NOT NULL, "
                + "description TEXT NOT NULL, "
                + "starting_price REAL NOT NULL, "
                + "current_bid REAL NOT NULL, "
                + "highest_bidder TEXT NOT NULL, "
                + "creator TEXT NOT NULL, "
                + "remaining_seconds INTEGER NOT NULL, "
                + "status TEXT NOT NULL)";

        String createBids = "CREATE TABLE IF NOT EXISTS bids ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "auction_id INTEGER NOT NULL, "
                + "bidder TEXT NOT NULL, "
                + "amount REAL NOT NULL, "
                + "timestamp TEXT NOT NULL, "
                + "FOREIGN KEY(auction_id) REFERENCES auctions(id))";

        String createChat = "CREATE TABLE IF NOT EXISTS chat_messages ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "sender TEXT NOT NULL, "
                + "content TEXT NOT NULL, "
                + "timestamp TEXT NOT NULL)";

        try (Connection conn = connect(); Statement st = conn.createStatement()) {
            st.execute(createUsers);
            st.execute(createAuctions);
            st.execute(createBids);
            st.execute(createChat);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize SQLite tables: " + e.getMessage(), e);
        }

        seedDefaultDataIfEmpty();
    }

    private void seedDefaultDataIfEmpty() {
        if (getAllAuctions().isEmpty()) {
            createAuction("Mechanical Keyboard Keychron K2",
                    "Hot-swappable RGB wireless mechanical keyboard, mint condition",
                    850000, "admin", 300);
            createAuction("ThinkPad T14 Gen 3 (16GB/512GB)",
                    "Refurbished business laptop ideal for coding & Linux",
                    7500000, "admin", 420);
            createAuction("Sony WH-1000XM5 Headphones",
                    "Active noise cancelling wireless headphones with carry case",
                    3200000, "admin", 360);
        }
    }

    @Override
    public synchronized boolean registerUser(String username, String passwordHash) {
        String sql = "INSERT INTO users(username, password_hash) VALUES(?, ?)";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public synchronized boolean authenticateUser(String username, String passwordHash) {
        String sql = "SELECT password_hash FROM users WHERE username = ?";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && passwordHash.equals(rs.getString("password_hash"));
            }
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public synchronized AuctionItem createAuction(String title, String description,
                                                  double startingPrice, String creator,
                                                  int durationSeconds) {
        String sql = "INSERT INTO auctions(title, description, starting_price, current_bid, "
                + "highest_bidder, creator, remaining_seconds, status) VALUES(?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, title);
            ps.setString(2, description);
            ps.setDouble(3, startingPrice);
            ps.setDouble(4, startingPrice);
            ps.setString(5, "None");
            ps.setString(6, creator);
            ps.setInt(7, durationSeconds);
            ps.setString(8, AuctionItem.Status.OPEN.name());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                int id = keys.next() ? keys.getInt(1) : -1;
                return new AuctionItem(id, title, description, startingPrice, startingPrice,
                        "None", creator, durationSeconds, AuctionItem.Status.OPEN);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create auction: " + e.getMessage(), e);
        }
    }

    @Override
    public synchronized List<AuctionItem> getAllAuctions() {
        List<AuctionItem> list = new ArrayList<>();
        String sql = "SELECT id, title, description, starting_price, current_bid, highest_bidder, "
                + "creator, remaining_seconds, status FROM auctions ORDER BY id ASC";
        try (Connection conn = connect();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new AuctionItem(
                        rs.getInt("id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getDouble("starting_price"),
                        rs.getDouble("current_bid"),
                        rs.getString("highest_bidder"),
                        rs.getString("creator"),
                        rs.getInt("remaining_seconds"),
                        AuctionItem.Status.valueOf(rs.getString("status"))
                ));
            }
        } catch (SQLException e) {
            System.err.println("[SQLite] getAllAuctions error: " + e.getMessage());
        }
        return list;
    }

    @Override
    public synchronized void updateAuctionState(int auctionId, double currentBid,
                                                String highestBidder, int remainingSeconds,
                                                AuctionItem.Status status) {
        String sql = "UPDATE auctions SET current_bid = ?, highest_bidder = ?, "
                + "remaining_seconds = ?, status = ? WHERE id = ?";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, currentBid);
            ps.setString(2, highestBidder);
            ps.setInt(3, remainingSeconds);
            ps.setString(4, status.name());
            ps.setInt(5, auctionId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[SQLite] updateAuctionState error: " + e.getMessage());
        }
    }

    @Override
    public synchronized void recordBid(int auctionId, String bidder, double amount, String timestamp) {
        String sql = "INSERT INTO bids(auction_id, bidder, amount, timestamp) VALUES(?, ?, ?, ?)";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, auctionId);
            ps.setString(2, bidder);
            ps.setDouble(3, amount);
            ps.setString(4, timestamp);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[SQLite] recordBid error: " + e.getMessage());
        }
    }

    @Override
    public synchronized List<BidRecord> getBidHistory(int auctionId) {
        List<BidRecord> list = new ArrayList<>();
        String sql = "SELECT id, auction_id, bidder, amount, timestamp FROM bids "
                + "WHERE auction_id = ? ORDER BY id DESC LIMIT 30";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, auctionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new BidRecord(
                            rs.getInt("id"),
                            rs.getInt("auction_id"),
                            rs.getString("bidder"),
                            rs.getDouble("amount"),
                            rs.getString("timestamp")
                    ));
                }
            }
        } catch (SQLException e) {
            System.err.println("[SQLite] getBidHistory error: " + e.getMessage());
        }
        return list;
    }

    @Override
    public synchronized void saveChatMessage(String sender, String content, String timestamp) {
        String sql = "INSERT INTO chat_messages(sender, content, timestamp) VALUES(?, ?, ?)";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sender);
            ps.setString(2, content);
            ps.setString(3, timestamp);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[SQLite] saveChatMessage error: " + e.getMessage());
        }
    }

    @Override
    public synchronized List<ChatMessage> getRecentChatMessages(int limit) {
        List<ChatMessage> list = new ArrayList<>();
        String sql = "SELECT id, sender, content, timestamp FROM chat_messages "
                + "ORDER BY id DESC LIMIT ?";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new ChatMessage(
                            rs.getInt("id"),
                            rs.getString("sender"),
                            rs.getString("content"),
                            rs.getString("timestamp")
                    ));
                }
            }
        } catch (SQLException e) {
            System.err.println("[SQLite] getRecentChatMessages error: " + e.getMessage());
        }
        Collections.reverse(list);
        return list;
    }

    @Override
    public String getStorageEngineName() {
        return "SQLite JDBC";
    }
}
