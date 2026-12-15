@echo off
REM Usage: build.cmd [run]
if not exist out mkdir out
if exist sources.txt del sources.txt
dir /s /b src\*.java > sources.txt 2>nul
for %%A in (sources.txt) do if %%~zA==0 (echo No .java files found. & exit /b 0)
javac -cp "lib\*" -d out @sources.txt
if errorlevel 1 (echo COMPILATION FAILED & exit /b 1)
echo Compilation OK
if "%1"=="run" java -cp "out;lib\*" main.RailGuardApplication
