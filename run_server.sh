#!/usr/bin/env bash
set -e
mkdir -p bin
echo "[1/2] Compiling BidHub Java sources..."
javac -d bin src/com/bidhub/shared/*.java src/com/bidhub/db/*.java src/com/bidhub/server/*.java src/com/bidhub/client/*.java src/com/bidhub/test/*.java
echo "[2/2] Starting BidHub Server on port 5555..."
java -cp "bin:lib/*" com.bidhub.server.BidHubServer 5555
