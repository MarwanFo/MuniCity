# Génère un fichier .env local de démonstration avec des secrets aléatoires (jamais versionnés).
# Usage : powershell -ExecutionPolicy Bypass -File infra/demo/bootstrap-demo.ps1

$ErrorActionPreference = "Stop"

function New-RandomSecret([int]$Bytes = 24) {
    $buf = New-Object byte[] $Bytes
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($buf)
    return ([System.BitConverter]::ToString($buf) -replace '-', '').ToLowerInvariant()
}

if (-not (Test-Path ".env.example")) {
    throw ".env.example introuvable à la racine du dépôt."
}

if (-not (Test-Path ".env")) {
    $dbPass = New-RandomSecret
    $brokerPass = New-RandomSecret
    $content = Get-Content -Raw ".env.example"
    $content = $content -replace 'CHANGE_ME_DEMO_DB_PASSWORD', $dbPass
    $content = $content -replace 'CHANGE_ME_DEMO_BROKER_PASSWORD', $brokerPass
    $content += "`nNOTIFICATION_DB_PASSWORD=$(New-RandomSecret)`nTAX_DB_PASSWORD=$(New-RandomSecret)`nPAYMENT_DB_PASSWORD=$(New-RandomSecret)`nGRAFANA_ADMIN_PASSWORD=$(New-RandomSecret)`n"
    Set-Content -Path ".env" -Value $content -Encoding UTF8
    Write-Output "OK: .env généré avec des secrets aléatoires locaux."
} else {
    Write-Output "INFO: .env déjà présent (conservé sans écrasement)."
}
