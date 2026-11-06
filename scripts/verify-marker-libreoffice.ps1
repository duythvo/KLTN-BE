$ErrorActionPreference = 'Stop'
$markerInput = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../target/marker-fill'))
$markerOutput = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../target/marker-libreoffice'))
$markerFonts = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../target/marker-fonts'))
$markerReference = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../src/test/resources/docx-marker/mau02'))
New-Item -ItemType Directory -Force -Path $markerOutput | Out-Null
New-Item -ItemType Directory -Force -Path $markerFonts | Out-Null
# Test with this machine's installed Times New Roman; copies stay in ignored target/.
foreach ($markerFont in @('times.ttf', 'timesbd.ttf', 'timesi.ttf', 'timesbi.ttf')) {
    $markerSystemFont = Join-Path $env:WINDIR "Fonts/$markerFont"
    if (-not (Test-Path -LiteralPath $markerSystemFont)) { throw "Missing installed font $markerSystemFont" }
    Copy-Item -LiteralPath $markerSystemFont -Destination (Join-Path $markerFonts $markerFont) -Force
}
# A disposable CLI container; no editor server, ports or application data.
$markerPreviousPreference = $ErrorActionPreference
try {
    # Windows PowerShell treats native stderr warnings as terminating errors under Stop.
    # Check the actual process exit code instead (Writer may warn about optional Java).
    $ErrorActionPreference = 'Continue'
    docker run --rm --mount "type=bind,source=$markerInput,target=/input,readonly" --mount "type=bind,source=$markerReference,target=/reference,readonly" --mount "type=bind,source=$markerOutput,target=/output" --mount "type=bind,source=$markerFonts,target=/usr/local/share/fonts/marker,readonly" debian:bookworm-slim sh -c 'apt-get update -qq && apt-get install -y -qq --no-install-recommends libreoffice-writer fonts-liberation >/tmp/install.log 2>&1 && fc-cache -f && libreoffice -env:UserInstallation=file:///tmp/marker-lo --headless --convert-to pdf --outdir /output /input/*.docx /reference/original.docx /reference/compiled.docx'
    $markerExitCode = $LASTEXITCODE
} finally { $ErrorActionPreference = $markerPreviousPreference }
if ($markerExitCode -ne 0) { throw 'LibreOffice conversion failed' }
foreach ($markerName in @('baseline', 'expanded', 'mau02-filled', 'browser-output')) {
    $markerPdf = Join-Path $markerOutput "$markerName.pdf"
    if (-not (Test-Path -LiteralPath $markerPdf) -or (Get-Item -LiteralPath $markerPdf).Length -lt 1000) { throw "Missing or empty LibreOffice output: $markerName" }
    Write-Output "PASS LibreOffice opens and renders $markerName"
}
