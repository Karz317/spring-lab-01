@echo off
rem Laboratory work 12: runs the test suite twice and keeps both JaCoCo reports.
rem   1) initial: without tests tagged "coverage-gap"  -> docs\jacoco-initial
rem   2) final:   full suite                           -> docs\jacoco-final
chcp 65001 >nul
cd /d "%~dp0"

if exist "C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\java.exe" (
  set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot"
)
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
set "MVN=mvnw.cmd"
if exist "C:\apache-maven-3.9.16\bin\mvn.cmd" set "MVN=C:\apache-maven-3.9.16\bin\mvn.cmd"

if not exist logs mkdir logs
del /q logs\*.* >nul 2>&1

echo ===== java / maven / docker =====
java -version > logs\00-env.log 2>&1
call "%MVN%" -v >> logs\00-env.log 2>&1
docker info --format "Docker server {{.ServerVersion}}" >> logs\00-env.log 2>&1
type logs\00-env.log

echo.
echo ===== [1/2] Initial coverage (coverage-gap tests excluded) =====
call "%MVN%" -B clean test jacoco:report -DexcludedGroups=coverage-gap -Dmaven.test.failure.ignore=true > logs\01-initial.log 2>&1
if exist docs\jacoco-initial rmdir /s /q docs\jacoco-initial
if exist target\site\jacoco xcopy /e /i /q /y target\site\jacoco docs\jacoco-initial >nul
findstr /c:"Tests run:" /c:"BUILD" /c:"ERROR" logs\01-initial.log

echo.
echo ===== [2/2] Full suite and final coverage =====
call "%MVN%" -B clean test jacoco:report -Dmaven.test.failure.ignore=true > logs\02-final.log 2>&1
if exist docs\jacoco-final rmdir /s /q docs\jacoco-final
if exist target\site\jacoco xcopy /e /i /q /y target\site\jacoco docs\jacoco-final >nul
findstr /c:"Tests run:" /c:"BUILD" /c:"ERROR" logs\02-final.log

echo finished %date% %time% > logs\done.txt
echo.
echo Done. Logs: logs\   Coverage: docs\jacoco-final\index.html
pause
