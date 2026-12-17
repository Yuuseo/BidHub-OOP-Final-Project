@echo off
if not exist bin mkdir bin
javac -d bin src\com\bidhub\shared\*.java src\com\bidhub\db\*.java src\com\bidhub\server\*.java src\com\bidhub\client\*.java src\com\bidhub\test\*.java
if errorlevel 1 exit /b 1
echo Running BidHub Automated Test Suite...
java -cp "bin;lib\*" com.bidhub.test.CrossComponentTest
java -cp "bin;lib\*" com.bidhub.test.MultithreadedBidTest
java -cp "bin;lib\*" com.bidhub.test.DistributedFaultTest
pause
