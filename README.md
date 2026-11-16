# RailGuard — Intelligent Railway Reservation & Passenger Management System

Core Java console application for **Programming in Java (25CSE0202)**, Chitkara University.
Educational offline simulation: not connected to IRCTC or Indian Railways; payments, delays, and boarding are simulated.

## Project Size & Compliance
- **34 Java classes + 4 interfaces = 38 source types** across 7 packages (`main`, `model`, `service`, `dao`, `thread`, `util`, `exception`).
- **10 persistent data files** inside `data/` (9 CSV files with `RG1` headers + `audit_log.txt`).
- **Zero external dependencies** (no JDBC, no MySQL, no Maven/Gradle, no Swing/JavaFX, no `java.time`).
- **10 automated Core Java test suites** in `test/RailGuardTestRunner.java`.

## Quick Start (Windows)
Run from inside the `RailGuard` directory:

### PowerShell
```powershell
.\build.ps1          # Compile src\ into out\
.\build.ps1 test     # Compile and run all 10 test suites
.\build.ps1 run      # Compile and start the console application
```
*(If scripts are restricted: `powershell -ExecutionPolicy Bypass -File .\build.ps1 run`)*

### Command Prompt (CMD)
```cmd
build.cmd
build.cmd test
build.cmd run
```

## Demo Credentials
- **Admin Login:** `admin@railguard.edu` / `admin123` (seeded automatically on first launch; classroom simulation only).
- **Passenger:** Register a new passenger from Main Menu option 1.

## Documentation
- `docs/Architecture.md` — Final v2 architecture and Mermaid diagrams.
- `docs/Project_Report.md` — Complete report ready for Google Docs.
- `docs/Syllabus_Mapping.md` — Lecture-by-lecture syllabus mapping.
- `docs/Implemented_Class_Method_Signatures.md` — Frozen signatures for all 38 types.
- `docs/Viva_Questions_and_Answers.md` — Code-grounded viva preparation guide.
