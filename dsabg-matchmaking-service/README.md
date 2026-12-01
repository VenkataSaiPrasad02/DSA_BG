# DSABG Matchmaking Service

Minimal Spring Boot starter service for DSABG matchmaking.

## Included
- Spring Boot application entry point
- Eureka client registration
- Config Server client
- Redis dependency and local connection settings
- Minimal REST endpoints:
  - `POST /matchmaking/queue`
  - `DELETE /matchmaking/queue/{userId}`
- Basic request DTO and service skeleton

## Requirements
- Java 21
- Maven
- Existing DSABG Eureka Server at `localhost:8761`
- Existing Config Server at `localhost:8888` (optional for local startup)
- Redis at `localhost:6379`

## Run
From this project folder:

```bash
mvn spring-boot:run
```

Health check:

```text
http://localhost:8089/actuator/health
```

## Important
This is only the minimal service skeleton. Redis queue storage, progressive level-range matching,
match reservation, room creation, battle creation, and STOMP match-found notifications are not
implemented yet. We will add them step by step and connect to your existing DSABG services.
