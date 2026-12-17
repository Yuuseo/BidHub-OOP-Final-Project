#!/usr/bin/env bash
set -e
mkdir -p bin
javac -d bin src/com/bidhub/shared/*.java src/com/bidhub/db/*.java src/com/bidhub/server/*.java src/com/bidhub/client/*.java src/com/bidhub/test/*.java
echo "Running BidHub Automated Test Suite..."
java -cp "bin:lib/*" com.bidhub.test.CrossComponentTest
java -cp "bin:lib/*" com.bidhub.test.MultithreadedBidTest
java -cp "bin:lib/*" com.bidhub.test.DistributedFaultTest
