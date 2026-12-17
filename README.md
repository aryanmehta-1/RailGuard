# RailGuard — Railway Reservation System

Core Java console project for **Programming in Java (25CSE0202)**, Chitkara University.

## Structure
- **17 Java classes/interfaces** across `main`, `model`, `service`, `util`, and `exception`.
- **MySQL JDBC persistence** (`railguard` database + `lib/mysql-connector-j-26.10.0.jar`).
- **Multithreading demo** (`BookingSimulation` using `Runnable`, `Thread`, `sleep`, `join`, and `synchronized` booking).

## Key Features
- **User & Role Management:** Passenger registration/login/profile updates and Admin operations (`User`, `Passenger`, `Admin`).
- **Seat & Berth Allocation:** 2D coach-seat matrix across `SL`, `3A`, and `2A` with berth preferences (`LB`, `MB`, `UB`, `SL`, `SU`) and senior citizen (`60+`) lower-berth priority.
- **RAC / Waitlist & Refunds:** Automatic RAC/WL queuing, promotion upon cancellation, and tiered refund tracking.
- **Dynamic Fare & Search:** Route-based train search sorted by departure time with live availability and fare breakdowns.

## How to Run (Windows)
```powershell
.\build.ps1          # Compile src\ into out\
.\build.ps1 run      # Compile and run the application
```
Or in Command Prompt: `build.cmd` (compile only) or `build.cmd run` (compile and run).

## Default Credentials
- **Admin:** `admin@railguard.edu` / `admin123`
- **Passenger:** `goyalkeshav597@gmail.com` / `keshav123` (or register via Option 1)
