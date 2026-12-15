# RailGuard — Railway Reservation System

Core Java console project for **Programming in Java (25CSE0202)**, Chitkara University.

## Structure
- **18 Java classes/interfaces** across `main`, `model`, `service`, `util`, and `exception`.
- **CSV + MySQL JDBC persistence** (`data/*.csv` + `lib/mysql-connector-j-26.10.0.jar`).
- **Multithreading demo** (`BookingSimulation` using `Runnable`, `Thread`, `sleep`, `join`, and `synchronized` booking).

## How to Run (Windows)
```powershell
.\build.ps1          # Compile src\ into out\
.\build.ps1 run      # Compile and run the application
```
Or in Command Prompt: `build.cmd run`

## Default Credentials
- **Admin:** `admin@railguard.edu` / `admin123`
- **Passenger:** `goyalkeshav597@gmail.com` / `keshav123` (or register via Option 1)
