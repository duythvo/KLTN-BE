# One-shot demo data setup after cloning. Needs: Docker, Java 21, Python (psycopg2, minio, urllib3).
# Run from KLTN-BE:  .\scripts\demo-setup.ps1
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
python -m pip install --quiet psycopg2-binary minio urllib3
python scripts/seed_dashboard_demo.py bootstrap
