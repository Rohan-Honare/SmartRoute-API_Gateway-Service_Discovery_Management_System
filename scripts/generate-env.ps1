# Creates ".env" from ".env.example" and replaces every CHANGE_ME with a random secret.
# Usage (PowerShell, from anywhere):  powershell -ExecutionPolicy Bypass -File scripts\generate-env.ps1
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

if (Test-Path ".env") {
    Write-Error ".env already exists. Delete it first if you want a fresh one."
    exit 1
}

$alphabet = [char[]]((65..90) + (97..122) + (48..57))
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()

function New-Secret([int]$Length) {
    $bytes = New-Object byte[] $Length
    $rng.GetBytes($bytes)
    return -join ($bytes | ForEach-Object { $alphabet[$_ % $alphabet.Length] })
}

# A letter and a digit are appended so the password always satisfies the user-service rules.
$adminPassword = (New-Secret 16) + "Aa1"

$lines = foreach ($line in Get-Content ".env.example") {
    if ($line -eq "ADMIN_PASSWORD=CHANGE_ME") {
        "ADMIN_PASSWORD=$adminPassword"
    }
    elseif ($line -eq "JWT_SECRET=CHANGE_ME") {
        "JWT_SECRET=" + (New-Secret 64)
    }
    elseif ($line -like "*=CHANGE_ME") {
        ($line -split "=", 2)[0] + "=" + (New-Secret 24)
    }
    else {
        $line
    }
}

Set-Content -Path ".env" -Value $lines -Encoding ascii

$adminEmail = ((Get-Content ".env" | Where-Object { $_ -like "ADMIN_EMAIL=*" }) -split "=", 2)[1]
Write-Host "Created .env with generated secrets."
Write-Host "Admin login for the dashboard:  $adminEmail  /  $adminPassword"
