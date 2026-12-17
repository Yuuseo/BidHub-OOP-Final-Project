Optional SQLite JDBC Driver Instructions:
-----------------------------------------
BidHub compiles with ZERO external JARs (using standard java.sql.*).
To enable real SQLite database persistence (bidhub.db) at runtime:

1. Download sqlite-jdbc (e.g., sqlite-jdbc-3.46.1.0.jar) from Maven Central:
   https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.46.1.0/sqlite-jdbc-3.46.1.0.jar
2. Place the JAR file inside this `lib/` folder.
3. Run `run_server.bat` (Windows) or `./run_server.sh` (Linux/macOS).

Note: If no JAR is placed here, BidHub automatically falls back to its built-in
FileDatabaseManager (`data/*.db`) so the application always runs out of the box.
