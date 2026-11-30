# Lab 13 - build everything, then produce the evidence for docs/lab13-evidence.md.
# Windows PowerShell 5.1+. Run from anywhere:
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\lab13\run-lab13.ps1
# Needs: JDK 25, Maven (or mvnw), Docker Desktop running, internet for the first build.
# Everything it records goes to docs\lab13\raw\.
# -Part reactive: rebuild only reactive-demo and testing-spring-lab, then measure WebFlux again
param([switch]$SkipBuild, [switch]$SkipBench, [ValidateSet('all', 'reactive')][string]$Part = 'all')

$ErrorActionPreference = 'Continue'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $repo
$raw = 'docs\lab13\raw'
New-Item -ItemType Directory -Force $raw | Out-Null
New-Item -ItemType Directory -Force '.tools' | Out-Null
$runLog = Join-Path $raw $(if ($Part -eq 'all') { 'run.log' } else { "run-$Part.log" })
Set-Content -Path $runLog -Value "lab13 run $(Get-Date -Format o)"

function Say([string]$m) {
    $line = '[{0:HH:mm:ss}] {1}' -f (Get-Date), $m
    Write-Host $line
    Add-Content -Path $runLog -Value $line
}
function Native([string]$cmdline) {
    # cmd keeps stdout/stderr of native tools byte-exact; paths are relative to the repo
    cmd /c $cmdline
    return $LASTEXITCODE
}

# ---------------------------------------------------------------- tools
$jdk = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot'
if (Test-Path "$jdk\bin\java.exe") { $env:JAVA_HOME = $jdk; $env:Path = "$jdk\bin;$env:Path" }
$mvn = 'C:\apache-maven-3.9.16\bin\mvn.cmd'
if (-not (Test-Path $mvn)) { $mvn = 'mvnw.cmd' }
if (-not $env:SPRINGLAB_DB_PASSWORD) { $env:SPRINGLAB_DB_PASSWORD = 'springlab-lab13' }
$env:SPRINGLAB_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/springlab'
$env:SPRINGLAB_DB_USER = 'springlab'
$compose = 'docker compose -p lab13'

Say "repo: $repo"
Native "java -version > $raw\env.txt 2>&1" | Out-Null
Native "`"$mvn`" -v >> $raw\env.txt 2>&1" | Out-Null
Native "docker version --format `"docker {{.Server.Version}}`" >> $raw\env.txt 2>&1" | Out-Null
$cpu = (Get-CimInstance Win32_Processor | Select-Object -First 1)
Add-Content "$raw\env.txt" "CPU: $($cpu.Name); cores $($cpu.NumberOfCores); logical $env:NUMBER_OF_PROCESSORS"
Add-Content "$raw\env.txt" "RAM GB: $([math]::Round((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB, 1))"
Get-Content "$raw\env.txt" | ForEach-Object { Say "  $_" }

# ---------------------------------------------------------------- PostgreSQL + Redis
# With a working Docker: PostgreSQL 16 and Redis 7 from compose.yaml (project lab13).
# Without Docker: the portable PostgreSQL in ..\pg (port 15432, trust auth, used since lab 10)
# and an in-memory cache instead of Redis - the run log says which mode was used.
Native "docker info > $raw\docker-info.log 2>&1" | Out-Null
$useDocker = ($LASTEXITCODE -eq 0)
$appExtra = ''
if ($useDocker) {
    Say 'docker compose up db redis (project lab13)'
    Native "$compose up -d db redis > $raw\docker-up.log 2>&1" | Out-Null
    $pgReady = $false
    for ($i = 0; $i -lt 60; $i++) {
        Native "$compose exec -T db pg_isready -U springlab -d springlab > NUL 2>&1" | Out-Null
        if ($LASTEXITCODE -eq 0) { $pgReady = $true; break }
        Start-Sleep -Seconds 2
    }
    Say "PostgreSQL (docker) ready: $pgReady"
    Native "docker ps --format `"{{.Names}} {{.Image}} {{.Ports}}`" > $raw\docker-ps.txt 2>&1" | Out-Null
} else {
    Say 'Docker engine is not available: using the portable PostgreSQL in ..\pg and an in-memory cache'
    # through cmd with output to NUL: postgres.exe must not inherit a PowerShell pipe,
    # or PowerShell would wait for it forever
    $pgCtl = '..\pg\runtime\bin\pg_ctl.exe'
    $st = Native "$pgCtl status -D ..\pg\data > NUL 2>&1"
    if ($st -ne 0) {
        # Start-Process: no handles of this script are inherited by postgres.exe
        Start-Process -FilePath (Resolve-Path $pgCtl).Path -WindowStyle Hidden -ArgumentList `
            'start -D ..\pg\data -l ..\pg\postgres-lab13.log -o "-p 15432 -c listen_addresses=127.0.0.1"' | Out-Null
        for ($i = 0; $i -lt 30; $i++) {
            Start-Sleep -Seconds 1
            $st = Native "$pgCtl status -D ..\pg\data > NUL 2>&1"
            if ($st -eq 0) { break }
        }
    }
    $st = Native "$pgCtl status -D ..\pg\data > NUL 2>&1"
    Say "PostgreSQL (portable, port 15432) running: $($st -eq 0)"
    $env:SPRINGLAB_DB_URL = 'jdbc:postgresql://127.0.0.1:15432/springlab'
    $env:SPRINGLAB_DB_USER = 'postgres'
    $env:SPRINGLAB_DB_PASSWORD = ''
    $appExtra = ' --spring.cache.type=simple --management.health.redis.enabled=false'
}
Add-Content "$raw\env.txt" "Docker engine available: $useDocker; datasource $env:SPRINGLAB_DB_URL; cache $(if ($useDocker) { 'redis' } else { 'simple (in-memory)' })"

# ---------------------------------------------------------------- build and tests
if (-not $SkipBuild) {
    $rc = 0
    if ($Part -eq 'all') {
        Say 'build: catalogue (mvn clean verify)'
        $rc = Native "`"$mvn`" -B clean verify > $raw\build-catalogue.log 2>&1"
        Say "  catalogue exit code $rc"
    }
    Say 'build: reactive-demo'
    $rc2 = Native "`"$mvn`" -B -f reactive-demo\pom.xml clean verify > $raw\build-reactive-demo.log 2>&1"
    Say "  reactive-demo exit code $rc2"
    Say 'build: lab12 testing-spring-lab (Testcontainers needs Docker)'
    $rc3 = Native "`"$mvn`" -B -f testing-spring-lab\pom.xml clean verify > $raw\build-lab12.log 2>&1"
    Say "  testing-spring-lab exit code $rc3"
    foreach ($f in 'build-catalogue.log', 'build-reactive-demo.log', 'build-lab12.log') {
        if (-not (Test-Path "$raw\$f")) { continue }
        Select-String -Path "$raw\$f" -Pattern 'Tests run:.*Fail', 'BUILD SUCCESS', 'BUILD FAILURE', '\[ERROR\]' |
            Select-Object -First 15 | ForEach-Object { Say "  $f : $($_.Line)" }
    }
    if ($rc -ne 0) { Say 'catalogue build failed - benchmarks skipped'; $SkipBench = $true }
}
if ($SkipBench) { Say 'done (no benchmarks)'; exit }

# ---------------------------------------------------------------- oha
$oha = '.tools\oha.exe'
if (-not (Test-Path $oha)) {
    Say 'downloading oha (load generator) from github.com/hatoo/oha'
    Native "curl.exe -sSL -o $oha https://github.com/hatoo/oha/releases/latest/download/oha-windows-amd64.exe" | Out-Null
}
Native "$oha --version > $raw\oha-version.txt 2>&1" | Out-Null
Say "oha: $(Get-Content $raw\oha-version.txt -Raw)"

$catalogueJar = 'target\spring-lab-01-0.0.1-SNAPSHOT.jar'
$reactiveJar = 'reactive-demo\target\reactive-demo-0.0.1-SNAPSHOT.jar'

function Start-App([string]$name, [string]$arguments) {
    Say "start $name : java $arguments"
    return Start-Process -FilePath 'java' -ArgumentList $arguments -WorkingDirectory $repo `
        -RedirectStandardOutput "$raw\app-$name.log" -RedirectStandardError "$raw\app-$name.err.log" `
        -WindowStyle Hidden -PassThru
}
function Wait-Http([string]$url, [int]$seconds) {
    $deadline = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $deadline) {
        try { Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 5 | Out-Null; return $true }
        catch { if ($_.Exception.Response) { return $true } }
        Start-Sleep -Seconds 1
    }
    return $false
}
function Stop-App($process) {
    if ($process -and -not $process.HasExited) { Stop-Process -Id $process.Id -Force }
    Start-Sleep -Seconds 2
}
function Measure-Oha([string]$name, [string]$url) {
    # variant 12: warm-up 500 requests at concurrency 50 (discarded), then 2000 at concurrency 100
    try { (Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 30).Content | Set-Content "$raw\$name-response.json" } catch { }
    Say "  warm-up $name"
    Native "$oha -n 500 -c 50 --no-tui $url > $raw\$name-warmup.txt 2>&1" | Out-Null
    Say "  measure $name : oha -n 2000 -c 100 $url"
    Native "$oha -n 2000 -c 100 --no-tui $url > $raw\$name.txt 2>&1" | Out-Null
    Select-String -Path "$raw\$name.txt" -Pattern 'Requests/sec', 'Success rate', ' 50(\.00)?% in', ' 99(\.00)?% in' |
        ForEach-Object { Say "    $($_.Line.Trim())" }
}

if ($Part -eq 'all') {
# ---------------------------------------------------------------- task 4: MVC, platform vs virtual threads
Say 'task 4 ceiling (Little): 20 threads / 0.300 s = 66.7 req/s; latency at c=100 ~ 100/66.7 = 1.5 s'
$p = Start-App 'perf-platform' "-jar $catalogueJar --spring.profiles.active=perf$appExtra"
if (Wait-Http 'http://127.0.0.1:8080/api/slow' 120) { Measure-Oha 'mvc-platform' 'http://127.0.0.1:8080/api/slow' } else { Say 'perf-platform did not start' }
Stop-App $p
$p = Start-App 'perf-virtual' "-jar $catalogueJar --spring.profiles.active=perf --spring.threads.virtual.enabled=true$appExtra"
if (Wait-Http 'http://127.0.0.1:8080/api/slow' 120) { Measure-Oha 'mvc-virtual' 'http://127.0.0.1:8080/api/slow' } else { Say 'perf-virtual did not start' }
Stop-App $p

# ---------------------------------------------------------------- tasks 1-3: cache, @Async, @Scheduled
$base = 'http://127.0.0.1:8080'
$p = Start-App 'features' "-jar $catalogueJar --logging.level.org.hibernate.SQL=debug `"--app.stats.cron=0/20 * * * * *`"$appExtra"
if (Wait-Http "$base/actuator/health" 120) {
    function Get-Csrf([string]$html) {
        $tag = [regex]::Match($html, '<input[^>]*name="_csrf"[^>]*>').Value
        return [regex]::Match($tag, 'value="([^"]+)"').Groups[1].Value
    }
    $s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $login = Invoke-WebRequest -Uri "$base/login" -WebSession $s -UseBasicParsing
    try {
        Invoke-WebRequest -Uri "$base/login" -Method Post -WebSession $s -UseBasicParsing `
            -Body @{ username = 'admin'; password = 'admin123'; _csrf = (Get-Csrf $login.Content) } | Out-Null
    } catch { Say "login: $($_.Exception.Message)" }
    $csrf = Get-Csrf (Invoke-WebRequest -Uri "$base/books/new" -WebSession $s -UseBasicParsing).Content
    $sid = $s.Cookies.GetCookies([Uri]$base)['JSESSIONID'].Value
    Say "logged in as admin: csrf token $(if ($csrf) { 'found' } else { 'MISSING' })"

    function Call([string]$method, [string]$path, [string]$body) {
        $h = @{ 'X-CSRF-TOKEN' = $csrf }
        try {
            if ($body) {
                $r = Invoke-WebRequest -Uri "$base$path" -Method $method -WebSession $s -UseBasicParsing -Headers $h -ContentType 'application/json' -Body $body
            } else {
                $r = Invoke-WebRequest -Uri "$base$path" -Method $method -WebSession $s -UseBasicParsing -Headers $h
            }
            return "$([int]$r.StatusCode) $($r.Content)"
        } catch {
            if ($_.Exception.Response) { return "$([int]$_.Exception.Response.StatusCode) (error)" }
            return "ERR $($_.Exception.Message)"
        }
    }
    function Step([string]$text) {
        Say "STEP $text"
        Add-Content "$raw\features-steps.txt" "[$(Get-Date -Format 'HH:mm:ss.fff')] $text"
    }
    Set-Content "$raw\features-steps.txt" 'cache / async / scheduled walkthrough'
    if ($useDocker) { Native "$compose exec -T redis redis-cli FLUSHALL > NUL 2>&1" | Out-Null }

    Step 'task 1.1 first read of shelf A1 (expect cache miss + select)'
    Add-Content "$raw\features-steps.txt" (Call 'GET' '/api/shelves/A1')
    Start-Sleep -Milliseconds 500
    Step 'task 1.1 second identical read (expect no SQL)'
    Add-Content "$raw\features-steps.txt" (Call 'GET' '/api/shelves/A1')
    Start-Sleep -Milliseconds 500
    Step 'task 1.3 redis-cli KEYS and TTL'
    if ($useDocker) { Native "$compose exec -T redis redis-cli KEYS `"shelves*`" >> $raw\features-steps.txt 2>&1" | Out-Null }
    if ($useDocker) { Native "$compose exec -T redis redis-cli TTL `"shelves::A1`" >> $raw\features-steps.txt 2>&1" | Out-Null }
    Step 'task 1.3 GET /actuator/caches'
    Add-Content "$raw\features-steps.txt" (Call 'GET' '/actuator/caches')
    Step 'task 1.2 update: relocate shelf A1 (evicts)'
    Add-Content "$raw\features-steps.txt" (Call 'PUT' '/api/shelves/A1/location' '{"location":"Reading hall, row A (moved)"}')
    if ($useDocker) { Native "$compose exec -T redis redis-cli KEYS `"shelves*`" >> $raw\features-steps.txt 2>&1" | Out-Null }
    Start-Sleep -Milliseconds 500
    Step 'task 1.2 read after update (expect cache miss + select again)'
    Add-Content "$raw\features-steps.txt" (Call 'GET' '/api/shelves/A1')
    Start-Sleep -Milliseconds 500

    foreach ($mode in 'proxy', 'self', 'proxy', 'self', 'proxy', 'self') {
        Step "task 2 POST alert mode=$mode (curl time_total)"
        $t = & curl.exe -s -o "$raw\alert-$mode.json" -w '%{time_total}' -X POST -H "X-CSRF-TOKEN: $csrf" -b "JSESSIONID=$sid" "$base/api/shelves/A1/slots/3/alert?mode=$mode"
        Add-Content "$raw\features-steps.txt" "time_total=$t s; body=$(Get-Content "$raw\alert-$mode.json" -Raw)"
        Add-Content "$raw\async-timings.csv" "$mode,$t"
        Start-Sleep -Seconds 3
    }
    Step 'task 2 stock update that drops slot 1 below its minimum (alert must not delay the response)'
    $t = & curl.exe -s -o NUL -w '%{http_code} %{time_total}' -X PUT -H "X-CSRF-TOKEN: $csrf" -H 'Content-Type: application/json' -b "JSESSIONID=$sid" --data '{\"quantity\":1}' "$base/api/shelves/A1/slots/1/quantity"
    Add-Content "$raw\features-steps.txt" "status and time_total: $t"
    Step 'task 3 waiting 45 s for the scheduled job (cron 0/20 * * * * *, zone Asia/Almaty)'
    Start-Sleep -Seconds 45
    Step 'end of walkthrough'
} else { Say 'features app did not start' }
Stop-App $p

}

# ---------------------------------------------------------------- task 5: WebFlux
$p = Start-App 'reactive' "-jar $reactiveJar"
if (Wait-Http 'http://127.0.0.1:8081/info' 90) {
    (Invoke-WebRequest -Uri 'http://127.0.0.1:8081/info' -UseBasicParsing).Content | Set-Content "$raw\reactive-info.json"
    Say "reactive-demo info: $(Get-Content $raw\reactive-info.json -Raw)"
    Measure-Oha 'webflux-delay' 'http://127.0.0.1:8081/slow'
    Measure-Oha 'webflux-blocking' 'http://127.0.0.1:8081/blocking'
    Measure-Oha 'webflux-bounded-elastic' 'http://127.0.0.1:8081/blocking-fixed'
} else { Say 'reactive-demo did not start' }
Stop-App $p

Say 'all done - results are in docs\lab13\raw'
