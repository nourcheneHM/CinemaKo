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
# Without one of these lines the backend stops at once, in its own window. The value may be empty.
$names = foreach ($file in '.env.example', '.env') { , @(Select-String '^\w+(?==)' $file | ForEach-Object { $_.Matches[0].Value }) }
$missing = $names[0] | Where-Object { $_ -notin $names[1] }
if ($missing) {
    Write-Host "Missing in .env: $($missing -join ', '). Copy the lines from .env.example." -ForegroundColor Red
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

# By default a click in a window selects text, and that freezes the program in it. 0x87 is the normal mode without that.
$noPause = @'
Add-Type -Namespace Win -Name Console -MemberDefinition '[DllImport("kernel32.dll")] public static extern IntPtr GetStdHandle(int n); [DllImport("kernel32.dll")] public static extern bool SetConsoleMode(IntPtr h, int mode);'
[void][Win.Console]::SetConsoleMode([Win.Console]::GetStdHandle(-10), 0x87)
'@
function Start-Window($title, $folder, $command) {
    $script = "`$Host.UI.RawUI.WindowTitle = '$title'; $noPause; $command"
    # Encoded, because Start-Process loses the double quotes
    Start-Process powershell -WorkingDirectory (Join-Path $root $folder) -ArgumentList '-NoExit', '-EncodedCommand',
        ([Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($script)))
}

$profiles = if ($Seed) { ' ''-Dspring-boot.run.profiles=seed''' } else { '' }
Start-Window 'CinemaKo backend' 'backend' ".\mvnw.cmd spring-boot:run$profiles"
# Starts again if it ever stops: without it, payments never become tickets
Start-Window 'CinemaKo Stripe' '.' 'while ($true) { stripe listen --events checkout.session.completed,checkout.session.expired,payment_intent.payment_failed --forward-to localhost:8080/api/stripe/webhook; Start-Sleep 3 }'
Start-Window 'CinemaKo frontend' 'frontend' 'npm.cmd run dev'

Write-Host ''
Write-Host 'Website  http://localhost:5173  (the backend needs about half a minute)'
Write-Host 'Emails   http://localhost:8025'
