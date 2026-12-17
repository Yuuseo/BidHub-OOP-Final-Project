@echo off
if not exist bin (
    mkdir bin
    javac -d bin src\com\bidhub\shared\*.java src\com\bidhub\db\*.java src\com\bidhub\server\*.java src\com\bidhub\client\*.java src\com\bidhub\test\*.java
)
echo Launching BidHub Client GUI...
java -cp "bin;lib\*" com.bidhub.client.BidHubGUI
