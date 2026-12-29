param(
    [ValidateSet('status', 'server', 'android', 'usb', 'mp-dev', 'mp-stop', 'dev')]
    [string]$Action = 'status',
    [string]$Serial,
    [int]$BackendPort = 8081
)

$ErrorActionPreference = 'Stop'
trap {
    [Console]::Error.WriteLine($_.Exception.Message)
    exit 1
}

$projectRoot = Split-Path -Parent $PSScriptRoot
$miniappDir = Join-Path $projectRoot 'mealwise-miniapp'
$uniBin = Join-Path $miniappDir 'node_modules\@dcloudio\vite-plugin-uni\bin\uni.js'
$mpDevDir = Join-Path $miniappDir 'dist\dev\mp-weixin'
$logDir = Join-Path $projectRoot '.local\logs'
$pidFile = Join-Path $logDir 'mp-weixin-dev.pid'
$backendProbeUrl = "http://127.0.0.1:$BackendPort/api/v1/inventory"

function Resolve-MealwiseAdb {
    $candidate = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, 'D:\AndroidSdk') |
        Where-Object { $_ } |
        ForEach-Object { Join-Path $_ 'platform-tools\adb.exe' } |
        Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } |
        Select-Object -First 1
    if ($candidate) { return $candidate }
    $fromPath = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($fromPath) { return $fromPath.Source }
    throw 'Cannot find adb.exe. Set ANDROID_HOME or install Android SDK platform-tools at D:\AndroidSdk.'
}

function Test-MealwiseBackend {
    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri $backendProbeUrl -TimeoutSec 2
        return ($response.StatusCode -ge 200 -and $response.StatusCode -lt 500)
    } catch {
        $webResponse = $_.Exception.Response
        if ($null -ne $webResponse) {
            $statusCode = [int]$webResponse.StatusCode
            return ($statusCode -eq 401 -or $statusCode -eq 403)
        }
        return $false
    }
}

function Get-MiniappDevProcess {
    if (Test-Path -LiteralPath $pidFile -PathType Leaf) {
        $rawPid = (Get-Content -LiteralPath $pidFile -ErrorAction SilentlyContinue | Select-Object -First 1)
        $parsedPid = 0
        if ($rawPid -and [int]::TryParse($rawPid.Trim(), [ref]$parsedPid)) {
            $proc = Get-Process -Id $parsedPid -ErrorAction SilentlyContinue
            if ($proc -and $proc.ProcessName -eq 'node') {
                return @([pscustomobject]@{ ProcessId = $proc.Id })
            }
        }
        Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue
    }
    try {
        $escapedBin = [regex]::Escape($uniBin)
        return @(Get-CimInstance Win32_Process -Filter "Name='node.exe'" -ErrorAction Stop |
            Where-Object { $_.CommandLine -match $escapedBin -and $_.CommandLine -match '-p\s+mp-weixin' })
    } catch {
        return @()
    }
}

function Invoke-MealwiseAdb {
    param(
        [string]$AdbPath,
        [string[]]$TargetArgs,
        [string[]]$CommandArgs
    )
    & $AdbPath @TargetArgs @CommandArgs
    if ($LASTEXITCODE -ne 0) {
        throw 'ADB failed. Check USB debugging, the phone prompt, and the USB data cable.'
    }
}

function Connect-MealwiseAndroid {
    $adbPath = Resolve-MealwiseAdb
    $devices = & $adbPath devices -l
    if ($LASTEXITCODE -ne 0) { throw 'Cannot list ADB devices.' }
    $devices | Write-Output

    if ($Serial) {
        $targetArgs = @('-s', $Serial)
        $phones = @($devices -match ('^' + [regex]::Escape($Serial) + '\s+(device|unauthorized|offline)\b'))
        if (-not $phones) { throw "Selected Android device '$Serial' is not connected. Check adb devices -l." }
    } else {
        $targetArgs = @('-d')
        $phones = @($devices -match '^(?!emulator-)\S+\s+(device|unauthorized|offline)\b')
        if (-not $phones) {
            throw 'No USB phone found. Connect a USB data cable, unlock the phone, and enable USB debugging.'
        }
    }

    if (($phones -match '^\S+\s+unauthorized\b') -and -not ($phones -match '^\S+\s+device\b')) {
        throw 'Unlock the phone, allow USB debugging for this computer, then run the command again.'
    }

    $deviceState = Invoke-MealwiseAdb -AdbPath $adbPath -TargetArgs $targetArgs -CommandArgs @('get-state')
    if ($deviceState -ne 'device') {
        throw 'Unlock one USB phone and allow USB debugging.'
    }

    if (-not (Test-MealwiseBackend)) {
        throw "Mealwise backend is not reachable at http://127.0.0.1:$BackendPort. Start mealwise-server first."
    }

    $null = Invoke-MealwiseAdb -AdbPath $adbPath -TargetArgs $targetArgs -CommandArgs @('reverse', "tcp:$BackendPort", "tcp:$BackendPort")
    Write-Output "USB reverse ready: phone localhost:$BackendPort -> host 127.0.0.1:$BackendPort"
    Invoke-MealwiseAdb -AdbPath $adbPath -TargetArgs $targetArgs -CommandArgs @('reverse', '--list')
}

function Start-MiniappDev {
    if (-not (Test-Path -LiteralPath $uniBin -PathType Leaf)) {
        throw "Missing uni CLI at $uniBin. Run npm install in mealwise-miniapp first."
    }

    $existing = @(Get-MiniappDevProcess)
    if ($existing.Count -gt 0) {
        $pids = ($existing | ForEach-Object { $_.ProcessId }) -join ', '
        Write-Output "Miniapp dev:mp-weixin is already running (PID: $pids)."
        Write-Output "WeChat DevTools dir: $mpDevDir"
        return
    }

    New-Item -ItemType Directory -Path $logDir -Force | Out-Null
    $outLog = Join-Path $logDir 'mp-weixin-dev.log'
    $errLog = Join-Path $logDir 'mp-weixin-dev-error.log'
    $nodePath = (Get-Command node.exe -ErrorAction Stop).Source
    $argString = "`"$uniBin`" -p mp-weixin"
    $savedPath = $env:Path
    [Environment]::SetEnvironmentVariable('PATH', $null)
    [Environment]::SetEnvironmentVariable('Path', $null)
    [Environment]::SetEnvironmentVariable('Path', $savedPath)

    $proc = Start-Process -FilePath $nodePath -ArgumentList $argString `
        -WorkingDirectory $miniappDir -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $outLog -RedirectStandardError $errLog
    Set-Content -LiteralPath $pidFile -Value $proc.Id -Encoding Ascii

    $projectConfig = Join-Path $mpDevDir 'project.config.json'
    $appJson = Join-Path $mpDevDir 'app.json'
    $deadline = (Get-Date).AddSeconds(60)
    while (-not $proc.HasExited -and (Get-Date) -lt $deadline) {
        $logReady = (Test-Path -LiteralPath $outLog -PathType Leaf) -and
            [bool](Select-String -LiteralPath $outLog -Pattern 'Build complete' -Quiet -ErrorAction SilentlyContinue)
        if ($logReady -and (Test-Path -LiteralPath $projectConfig -PathType Leaf) -and (Test-Path -LiteralPath $appJson -PathType Leaf)) {
            Write-Output "Miniapp dev:mp-weixin started (PID $($proc.Id))."
            Write-Output "WeChat DevTools dir: $mpDevDir"
            Write-Output "Logs: $outLog"
            return
        }
        Start-Sleep -Milliseconds 500
    }

    if ($proc.HasExited) {
        Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue
        throw "Miniapp dev:mp-weixin exited early (code $($proc.ExitCode)). Check $errLog"
    }
    throw "Timed out waiting for $projectConfig. Check $outLog and $errLog"
}

function Stop-MiniappDev {
    $existing = @(Get-MiniappDevProcess)
    if ($existing.Count -eq 0) {
        Write-Output 'Miniapp dev:mp-weixin is not running.'
        return
    }
    foreach ($item in $existing) {
        Stop-Process -Id $item.ProcessId -Force
        Write-Output "Stopped miniapp dev:mp-weixin PID $($item.ProcessId)."
    }
    Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue
}

function Show-MealwiseStatus {
    $backendOk = Test-MealwiseBackend
    Write-Output "Backend HTTP (127.0.0.1:$BackendPort): $(if ($backendOk) { 'UP' } else { 'DOWN' })"
    if (Get-Command docker -ErrorAction SilentlyContinue) {
        & docker compose --project-directory $projectRoot ps -a --format '{{.Service}}: {{.State}} {{.Health}}' mysql redis minio
    }

    $miniappProcs = @(Get-MiniappDevProcess)
    if ($miniappProcs.Count -gt 0) {
        $pids = ($miniappProcs | ForEach-Object { $_.ProcessId }) -join ', '
        Write-Output "Miniapp dev:mp-weixin: RUNNING (PID: $pids)"
    } else {
        Write-Output 'Miniapp dev:mp-weixin: STOPPED'
    }
    Write-Output "WeChat DevTools dev dir: $mpDevDir (exists: $(Test-Path -LiteralPath (Join-Path $mpDevDir 'project.config.json')))"

    try {
        $adbPath = Resolve-MealwiseAdb
        Write-Output "ADB: $adbPath"
        $devices = & $adbPath devices -l
        $devices | Write-Output
        $hasOnlineDevice = @($devices -match '^(?!emulator-)\S+\s+device\b').Count -gt 0
        if ($Serial) {
            $hasOnlineDevice = @($devices -match ('^' + [regex]::Escape($Serial) + '\s+device\b')).Count -gt 0
        }
        if ($hasOnlineDevice) {
            if ($Serial) { $targetArgs = @('-s', $Serial) } else { $targetArgs = @('-d') }
            $reverseList = & $adbPath @targetArgs reverse --list
            if ($LASTEXITCODE -eq 0 -and $reverseList) {
                Write-Output 'Active USB reverse:'
                $reverseList | Write-Output
            }
            if ($LASTEXITCODE -eq 0 -and -not ($reverseList -match ("\btcp:" + $BackendPort + "\s+tcp:" + $BackendPort + "\b"))) {
                Write-Output "USB reverse for port ${BackendPort}: MISSING. Run .\mealwise.bat android after reconnecting the phone."
            }
        }
    } catch {
        Write-Output "ADB: $($_.Exception.Message)"
    }
}

function Start-MealwiseBackend {
    & docker compose --project-directory $projectRoot start mysql redis minio
    if ($LASTEXITCODE -ne 0) { throw 'Start the MySQL, Redis and MinIO containers first. See README.md.' }
    $deadline = (Get-Date).AddSeconds(45)
    do {
        $ready = @(& docker compose --project-directory $projectRoot ps --format '{{.Service}}:{{.State}}:{{.Health}}' mysql redis minio)
        if ($ready -contains 'mysql:running:healthy' -and $ready -contains 'redis:running:healthy' -and $ready -match '^minio:running:') { break }
        if ((Get-Date) -ge $deadline) { throw "Mealwise dependencies are not ready. Check docker compose ps -a. $ready" }
        Start-Sleep -Seconds 1
    } while ($true)
    if (Test-MealwiseBackend) {
        Write-Output "Backend already running at http://127.0.0.1:$BackendPort"
        return
    }
    $jar = Join-Path $projectRoot 'mealwise-server\mealwise-app\target\mealwise-app-0.1.0-SNAPSHOT.jar'
    if (-not (Test-Path -LiteralPath $jar -PathType Leaf)) {
        throw 'Build mealwise-server with JDK 21 and Maven before starting the backend.'
    }
    $javaCandidates = @('D:\jdk21\bin\java.exe')
    if ($env:JAVA_HOME) { $javaCandidates = @((Join-Path $env:JAVA_HOME 'bin\java.exe')) + $javaCandidates }
    $javaPath = $null
    foreach ($candidate in $javaCandidates) {
        if (-not (Test-Path -LiteralPath $candidate -PathType Leaf)) { continue }
        $release = Join-Path (Split-Path -Parent (Split-Path -Parent $candidate)) 'release'
        if ((Test-Path -LiteralPath $release) -and
            ((Get-Content -LiteralPath $release) -match '^JAVA_VERSION="21\.')) {
            $javaPath = $candidate
            break
        }
    }
    if (-not $javaPath) { throw 'Set JAVA_HOME to a JDK 21 installation.' }
    New-Item -ItemType Directory -Path $logDir -Force | Out-Null
    $arguments = @('-jar', ('"' + $jar + '"'), '--spring.profiles.active=dev,local-vision',
        "--server.port=$BackendPort", '--server.address=127.0.0.1')
    $proc = Start-Process -FilePath $javaPath -ArgumentList $arguments -WorkingDirectory $projectRoot `
        -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $logDir 'server-8081.log') `
        -RedirectStandardError (Join-Path $logDir 'server-8081.err')
    $deadline = (Get-Date).AddSeconds(45)
    while ((Get-Date) -lt $deadline) {
        if (Test-MealwiseBackend) { Write-Output "Backend started (PID $($proc.Id), port $BackendPort)."; return }
        if ($proc.HasExited) { throw 'Backend exited. Check .local/logs/server-8081.log.' }
        Start-Sleep -Milliseconds 500
    }
    throw 'Backend startup timed out. Check .local/logs/server-8081.log.'
}

function Start-MealwiseVision {
    $connection = New-Object System.Net.Sockets.TcpClient
    try {
        $probe = $connection.ConnectAsync('127.0.0.1', 19020)
        if ($probe.Wait(500) -and $connection.Connected) { return }
    } catch {} finally { $connection.Dispose() }
    $visionPackages = Join-Path $projectRoot '.local\vision'
    $python = Get-Command python.exe -ErrorAction SilentlyContinue
    if (-not $python -or -not (Test-Path -LiteralPath $visionPackages -PathType Container)) {
        Write-Output 'Local vision dependencies are missing. Manual entry remains available. See README.md.'
        return
    }
    $savedPythonPath = $env:PYTHONPATH
    New-Item -ItemType Directory -Path $logDir -Force | Out-Null
    try {
        $env:PYTHONPATH = $visionPackages
        $proc = Start-Process -FilePath $python.Source -ArgumentList '-B','tools/local_vision.py' `
            -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru `
            -RedirectStandardOutput (Join-Path $logDir 'vision.log') `
            -RedirectStandardError (Join-Path $logDir 'vision.err')
        Write-Output "Local vision starting (PID $($proc.Id), port 19020)."
    } finally { $env:PYTHONPATH = $savedPythonPath }
}

$normalizedAction = $Action.ToLowerInvariant()
switch ($normalizedAction) {
    'status' { Show-MealwiseStatus }
    'server' {
        Start-MealwiseBackend
        Start-MealwiseVision
    }
    'android' { Connect-MealwiseAndroid }
    'usb' { Connect-MealwiseAndroid }
    'mp-dev' { Start-MiniappDev }
    'mp-stop' { Stop-MiniappDev }
    'dev' {
        Start-MealwiseBackend
        Start-MealwiseVision
        Connect-MealwiseAndroid
        Start-MiniappDev
    }
}
