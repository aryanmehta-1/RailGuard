# Compile all sources into out\ and optionally run.
# Usage:  .\build.ps1            -> compile only
#         .\build.ps1 run        -> compile and run the application
param([string]$Mode = "")
New-Item -ItemType Directory -Force out | Out-Null
$files = Get-ChildItem -Recurse "src" -Filter *.java -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }
if (-not $files) { Write-Host "No .java files found."; exit 0 }
javac -cp "lib\*" -d out $files
if ($LASTEXITCODE -ne 0) { Write-Host "COMPILATION FAILED"; exit 1 }
Write-Host "Compilation OK"
if ($Mode -eq "run") { java -cp "out;lib\*" main.RailGuardApplication }
