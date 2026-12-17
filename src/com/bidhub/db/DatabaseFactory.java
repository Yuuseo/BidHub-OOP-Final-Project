package com.bidhub.db;

import com.bidhub.shared.AuctionRepository;

/**
 * Factory that creates the SQLite JDBC repository when sqlite-jdbc is available on the classpath,
 * or transparently falls back to FileDatabaseManager so the application remains runnable anywhere.
 */
public final class DatabaseFactory {
    private DatabaseFactory() {}

    public static AuctionRepository createRepository(String dbPath) {
        try {
            Class.forName("org.sqlite.JDBC");
            SqliteDatabaseManager sqlite = new SqliteDatabaseManager(dbPath);
            sqlite.initialize();
            System.out.println("[DB] Connected using SQLite JDBC (" + dbPath + ")");
            return sqlite;
        } catch (ClassNotFoundException e) {
            System.out.println("[DB] sqlite-jdbc JAR not found on classpath. "
                    + "Falling back to built-in FileDatabaseManager (data/).");
            FileDatabaseManager fallback = new FileDatabaseManager("data");
            fallback.initialize();
            return fallback;
        } catch (Exception e) {
            System.err.println("[DB] SQLite initialization failed (" + e.getMessage()
                    + "). Falling back to FileDatabaseManager.");
            FileDatabaseManager fallback = new FileDatabaseManager("data");
            fallback.initialize();
            return fallback;
        }
    }
}
