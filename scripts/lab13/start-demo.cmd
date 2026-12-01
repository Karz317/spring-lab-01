@echo off
rem Lab 13 demo: catalogue on http://127.0.0.1:8080 (SQL log on, statistics job every 20 s)
rem and reactive-demo on http://127.0.0.1:8081 in a second window. Ctrl+C stops the catalogue.
chcp 65001 >nul
cd /d "%~dp0..\.."
set "JDK=C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot"
if exist "%JDK%\bin\java.exe" set "PATH=%JDK%\bin;%PATH%"
set "MVN=mvnw.cmd"
if exist "C:\apache-maven-3.9.16\bin\mvn.cmd" set "MVN=C:\apache-maven-3.9.16\bin\mvn.cmd"
set "EXTRA="

docker info >nul 2>&1
if errorlevel 1 goto nodocker
echo Docker is running: PostgreSQL 16 and Redis from compose.yaml
if not defined SPRINGLAB_DB_PASSWORD set "SPRINGLAB_DB_PASSWORD=springlab-lab13"
docker compose -p lab13 up -d db redis
set "SPRINGLAB_DB_URL=jdbc:postgresql://127.0.0.1:5432/springlab"
set "SPRINGLAB_DB_USER=springlab"
timeout /t 5 >nul
goto jars

:nodocker
echo Docker is not running: portable PostgreSQL (..\pg, port 15432) and an in-memory cache instead of Redis
"..\pg\runtime\bin\pg_ctl.exe" status -D "..\pg\data" >nul 2>&1
if errorlevel 1 (
  start "PostgreSQL" /min "..\pg\runtime\bin\pg_ctl.exe" start -D "..\pg\data" -l "..\pg\postgres-lab13.log" -o "-p 15432 -c listen_addresses=127.0.0.1"
  timeout /t 5 >nul
)
set "SPRINGLAB_DB_URL=jdbc:postgresql://127.0.0.1:15432/springlab"
set "SPRINGLAB_DB_USER=postgres"
set "SPRINGLAB_DB_PASSWORD="
set "EXTRA=--spring.cache.type=simple --management.health.redis.enabled=false"

:jars
if not exist "target\spring-lab-01-0.0.1-SNAPSHOT.jar" call "%MVN%" -B -q -DskipTests package
if not exist "reactive-demo\target\reactive-demo-0.0.1-SNAPSHOT.jar" call "%MVN%" -B -q -DskipTests -f reactive-demo\pom.xml package

start "reactive-demo :8081" java -jar "reactive-demo\target\reactive-demo-0.0.1-SNAPSHOT.jar"
start "" /b powershell -NoProfile -WindowStyle Hidden -Command "for($i=0;$i -lt 120;$i++){try{$c=New-Object Net.Sockets.TcpClient('127.0.0.1',8080);$c.Close();Start-Process 'http://127.0.0.1:8080/books';break}catch{Start-Sleep -Seconds 1}}"

echo.
echo Catalogue:     http://127.0.0.1:8080/books        (user/user123, admin/admin123)
echo Shelf layout:  http://127.0.0.1:8080/api/shelves/A1
echo Health:        http://127.0.0.1:8080/actuator/health
echo reactive-demo: http://127.0.0.1:8081/slow   /blocking   /blocking-fixed   /info
echo.
java -jar "target\spring-lab-01-0.0.1-SNAPSHOT.jar" --logging.level.org.hibernate.SQL=debug "--app.stats.cron=0/20 * * * * *" %EXTRA%
pause
