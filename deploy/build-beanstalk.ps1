<#
.SYNOPSIS
    Builds the Elastic Beanstalk source bundle: backend\target\healthdekho-beanstalk.zip
    (healthdekho.jar with the React app inside, Procfile, .ebextensions).

.DESCRIPTION
    1. Builds the React app for the CloudFront sub-path (VITE_BASE_PATH = <BasePath>/).
    2. Builds the Spring Boot jar with the bundle-frontend profile, so the jar serves the web app.
    3. Zips the jar with deploy\beanstalk\Procfile and deploy\beanstalk\.ebextensions.

    Tests are skipped here; run .\mvnw.cmd test (backend) and npm test (frontend) before a release.
    Needs JDK 21 and Node 20+ on PATH. Maven comes from the wrapper.

.PARAMETER BasePath
    The CloudFront sub-path, without a trailing slash. Must equal APP_BASE_PATH in
    deploy\beanstalk\.ebextensions\01-app.config. Default: /c4

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File deploy\build-beanstalk.ps1
#>
param(
    [string]$BasePath = '/c4'
)

$ErrorActionPreference = 'Stop'

$repo     = Split-Path -Parent $PSScriptRoot
$frontend = Join-Path $repo 'frontend'
$backend  = Join-Path $repo 'backend'
$target   = Join-Path $backend 'target'
$staging  = Join-Path $target 'beanstalk'
$zip      = Join-Path $target 'healthdekho-beanstalk.zip'
$ebConfig = Join-Path $repo 'deploy\beanstalk\.ebextensions\01-app.config'

function Invoke-Checked([string]$dir, [scriptblock]$command, [string]$what) {
    Push-Location $dir
    try {
        & $command
        if ($LASTEXITCODE -ne 0) { throw "$what failed (exit code $LASTEXITCODE)" }
    } finally {
        Pop-Location
    }
}

# --- 0. The web build and the server must agree on the sub-path -------------------------------
if ($BasePath -notmatch '^/[A-Za-z0-9_-]+$') {
    throw "BasePath must look like /c4 (leading slash, no trailing slash). Got '$BasePath'."
}
$configured = Select-String -Path $ebConfig -Pattern '^\s*APP_BASE_PATH:\s*(\S+)' | Select-Object -First 1
if (-not $configured -or $configured.Matches[0].Groups[1].Value -ne $BasePath) {
    throw "APP_BASE_PATH in $ebConfig does not match '$BasePath'. Fix one of them so the pages and the server agree."
}

# --- 1. React app for <BasePath>/ --------------------------------------------------------------
Write-Host "==> Building the web app for $BasePath/"
$env:VITE_BASE_PATH = "$BasePath/"
try {
    Invoke-Checked $frontend { npm ci } 'npm ci'
    Invoke-Checked $frontend { npm run build } 'npm run build'
} finally {
    Remove-Item Env:VITE_BASE_PATH -ErrorAction SilentlyContinue
}

# --- 2. Jar with the web app inside (clean first: a stale target\ gives "Unable to find a suitable main class")
Write-Host '==> Building the jar (bundle-frontend profile)'
Invoke-Checked $backend { & .\mvnw.cmd -q -B -Pbundle-frontend '-Dmaven.test.skip=true' clean package } 'Maven package'

$jar = Get-ChildItem -Path $target -Filter 'backend-*.jar' | Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1
if (-not $jar) { throw "No backend-*.jar in $target" }

# --- 3. Source bundle --------------------------------------------------------------------------
Write-Host '==> Assembling the Beanstalk bundle'
if (Test-Path $staging) { Remove-Item -Recurse -Force $staging }
New-Item -ItemType Directory -Path $staging | Out-Null
Copy-Item $jar.FullName (Join-Path $staging 'healthdekho.jar')
Copy-Item (Join-Path $repo 'deploy\beanstalk\Procfile') $staging
Copy-Item -Recurse (Join-Path $repo 'deploy\beanstalk\.ebextensions') $staging

# tar.exe (built into Windows 10+) writes '/' in entry names. Compress-Archive in Windows PowerShell 5.1
# writes '\', which Beanstalk on Linux does not treat as folders, so .ebextensions would be ignored.
if (Test-Path $zip) { Remove-Item -Force $zip }
Invoke-Checked $staging { & tar.exe -a -c -f $zip 'healthdekho.jar' 'Procfile' '.ebextensions' } 'Creating the zip'

Write-Host '==> Bundle contents:'
& tar.exe -t -f $zip
Write-Host "Done: $zip"
Write-Host "Upload it in Elastic Beanstalk, then invalidate $BasePath/* in CloudFront."
