
@echo off
setlocal
cd /d "%~dp0"

if not exist "lib" mkdir "lib"

if not exist "lib\sqlite-jdbc.jar" (
    echo Downloading SQLite JDBC driver - one-time setup...
    powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.45.3.0/sqlite-jdbc-3.45.3.0.jar' -OutFile 'lib\sqlite-jdbc.jar'"
    if errorlevel 1 goto download_error
)

if not exist "lib\slf4j-api.jar" (
    echo Downloading SLF4J API - one-time setup...
    powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.12/slf4j-api-2.0.12.jar' -OutFile 'lib\slf4j-api.jar'"
    if errorlevel 1 goto download_error
)

if not exist "lib\slf4j-nop.jar" (
    echo Downloading SLF4J binding - one-time setup...
    powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/slf4j/slf4j-nop/2.0.12/slf4j-nop-2.0.12.jar' -OutFile 'lib\slf4j-nop.jar'"
    if errorlevel 1 goto download_error
)

if not exist "out" mkdir "out"

echo Compiling Smart Campus ERP...
javac -cp "lib\*" -d out src\campus\*.java

if errorlevel 1 (
    echo Compilation failed. Check Java version and source files.
    pause
    exit /b 1
)

echo Starting Smart Campus ERP...
echo Open http://127.0.0.1:8080 in your browser.

java -cp "out;lib\*" campus.Server

pause
exit /b 0

:download_error
echo Could not download required Java libraries.
echo Check your internet connection and try again.
pause
exit /b 1
