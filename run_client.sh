#!/usr/bin/env bash
set -e
if [ ! -d bin ]; then
  mkdir -p bin
  javac -d bin src/com/bidhub/shared/*.java src/com/bidhub/db/*.java src/com/bidhub/server/*.java src/com/bidhub/client/*.java src/com/bidhub/test/*.java
fi
echo "Launching BidHub Client GUI..."
java -cp "bin:lib/*" com.bidhub.client.BidHubGUI
