#!/usr/bin/env bash
cd "$(dirname "$0")"
mkdir -p lib out
if [ ! -f lib/sqlite-jdbc.jar ]; then
  curl -L "https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.45.3.0/sqlite-jdbc-3.45.3.0.jar" -o lib/sqlite-jdbc.jar
fi
javac -cp "lib/sqlite-jdbc.jar" -d out src/campus/*.java
java -cp "out:lib/sqlite-jdbc.jar" campus.Server
