@echo off
if not exist bin mkdir bin
echo [1/2] Compiling BidHub Java sources...
javac -d bin src\com\bidhub\shared\*.java src\com\bidhub\db\*.java src\com\bidhub\server\*.java src\com\bidhub\client\*.java src\com\bidhub\test\*.java
if errorlevel 1 (
    echo Compilation failed! Make sure JDK 17+ is installed.
    pause
    exit /b 1
)
echo [2/2] Starting BidHub Server on port 5555...
java -cp "bin;lib\*" com.bidhub.server.BidHubServer 5555
pause
