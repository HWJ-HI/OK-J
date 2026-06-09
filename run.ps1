# OKJ Project Tracker launcher
Set-Location $PSScriptRoot

Write-Host "========================================"
Write-Host "  OKJ Project Tracker"
Write-Host "  Starting (no package build needed)"
Write-Host "========================================"
Write-Host ""

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    Write-Host "[ERROR] Maven not found. Install Maven and add to PATH."
    Read-Host "Press Enter to exit"
    exit 1
}

if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    Write-Host "[ERROR] Java not found. Install JDK 21 and add to PATH."
    Read-Host "Press Enter to exit"
    exit 1
}

$lines = netstat -ano | Select-String ":8080" | Select-String "LISTENING"
foreach ($line in $lines) {
    $procId = ($line -split '\s+')[-1]
    if ($procId -match '^\d+$') {
        Write-Host "[INFO] Stopping process on port 8080, PID: $procId"
        taskkill /F /PID $procId 2>$null | Out-Null
        Start-Sleep -Seconds 2
        break
    }
}

Write-Host "URL: http://localhost:8080"
Write-Host "Press Ctrl+C to stop"
Write-Host ""

mvn spring-boot:run -DskipTests

if ($LASTEXITCODE -ne 0) {
    Write-Host ""
    Write-Host "[ERROR] Startup failed."
    Write-Host "If database is locked, close other running instances first."
    Read-Host "Press Enter to exit"
    exit 1
}
