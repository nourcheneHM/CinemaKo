# Starts everything for local use: Docker (database and Mailpit), then the backend, the Stripe webhooks and the
# frontend, each in a window of its own. Close a window to stop that part.
#   .\start.ps1         start
#   .\start.ps1 -Seed   start, and first fill the next 14 days and the demo customer. Can be repeated at any time.
param([switch]$Seed)

$root = $PSScriptRoot
Set-Location $root

if (-not (Test-Path .env)) {
    Write-Host 'There is no .env yet. Copy .env.example to .env and fill it in, see README.md.' -ForegroundColor Red
    exit 1
}
foreach ($tool in 'docker', 'java', 'npm', 'stripe') {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        Write-Host "$tool isn't installed or isn't on the PATH, see README.md." -ForegroundColor Red
        exit 1
    }
}

# Through cmd, because Windows PowerShell turns what docker writes to stderr into errors
cmd /c 'docker info >nul 2>&1'
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Starting Docker Desktop...'
    docker desktop start
}
docker compose up -d --wait
if ($LASTEXITCODE -ne 0) {
    Write-Host 'The database did not start. Is Docker Desktop running?' -ForegroundColor Red
    exit 1
}

if (-not (Test-Path frontend\node_modules)) {
    npm.cmd install --prefix frontend
    if ($LASTEXITCODE -ne 0) { exit 1 }
}

function Start-Window($title, $folder, $command) {
    Start-Process powershell -WorkingDirectory (Join-Path $root $folder) -ArgumentList '-NoExit', '-Command',
        "`$Host.UI.RawUI.WindowTitle = '$title'; $command"
}

$profiles = if ($Seed) { ' ''-Dspring-boot.run.profiles=seed''' } else { '' }
Start-Window 'CinemaKo backend' 'backend' ".\mvnw.cmd spring-boot:run$profiles"
Start-Window 'CinemaKo Stripe' '.' 'stripe listen --events checkout.session.completed,checkout.session.expired,payment_intent.payment_failed --forward-to localhost:8080/api/stripe/webhook'
Start-Window 'CinemaKo frontend' 'frontend' 'npm.cmd run dev'

Write-Host ''
Write-Host 'Website  http://localhost:5173  (the backend needs about half a minute)'
Write-Host 'Emails   http://localhost:8025'
