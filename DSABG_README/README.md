# DSA Battle Grounds (DSABG)

DSA Battle Grounds is a coding practice and competition platform designed to make learning data structures and algorithms more engaging through friendly competition.

## Why I Built It

Multiplayer games such as Free Fire and PUBG are engaging in part because people can play with friends. That inspired me to bring a social and competitive experience to DSA practice.

## Features

- Account registration, login, Google sign-in, and password recovery
- Browse DSA problem-solving patterns and practice problems
- Player profiles and statistics
- Find and connect with players using their User ID
- 1v1 matchmaking with an availability-based queue
- Create or join custom rooms with an optional password
- Team A / Team B lobby with host controls

## Screenshots

### Authentication

| Login | Registration |
|---|---|
| ![Login](docs/screenshots/login.png) | ![Registration](docs/screenshots/register.png) |

![Forgot password](docs/screenshots/forgot-password.png)

### Practice

![Practice patterns](docs/screenshots/practice-patterns.png)

![Prefix Sum problems](docs/screenshots/prefix-sum-problems.png)

### Players

![Player profile](docs/screenshots/player-profile.png)

![Friends](docs/screenshots/friends.png)

### Competition

![Matchmaking](docs/screenshots/matchmaking.png)

![Custom rooms](docs/screenshots/custom-rooms.png)

![Custom room lobby](docs/screenshots/custom-room-lobby.png)

## Technology Stack

- **Backend:** Java, Spring Boot, Spring Cloud
- **Frontend:** React, Vite
- **Service discovery:** Eureka
- **Central configuration:** Spring Cloud Config Server
- **Database:** MySQL
- **Caching and matchmaking queue:** Redis
- **Messaging:** RabbitMQ
- **Code execution:** Judge Service integrated with Judge0

## Architecture

```mermaid
flowchart TD
    FE[React Frontend] --> GW[API Gateway]

    GW --> AUTH[Auth Service]
    GW --> PROFILE[Profile Service]
    GW --> FRIENDS[Friends Service]
    GW --> ROOM[Custom Room Service]
    GW --> PROBLEM[Problem Service]
    GW --> BATTLE[Battle / Matchmaking Services]

    AUTH --> DB[(MySQL)]
    PROFILE --> DB
    FRIENDS --> DB
    ROOM --> DB
    PROBLEM --> DB
    BATTLE --> REDIS[(Redis)]

    PROBLEM --> JUDGE[Judge Service]
    JUDGE --> J0[Judge0 Sandbox\nIsolated code execution]

    EUREKA[Eureka Discovery] -. service registration/discovery .-> GW
    EUREKA -.-> AUTH
    EUREKA -.-> PROFILE
    EUREKA -.-> FRIENDS
    EUREKA -.-> ROOM
    EUREKA -.-> PROBLEM
    EUREKA -.-> BATTLE
    EUREKA -.-> JUDGE

    CONFIG[Config Server] -. external configuration .-> GW
    CONFIG -.-> AUTH
    CONFIG -.-> PROFILE
    CONFIG -.-> FRIENDS
    CONFIG -.-> ROOM
    CONFIG -.-> PROBLEM
    CONFIG -.-> BATTLE
    CONFIG -.-> JUDGE
```

The Judge Service connects DSABG to Judge0. Judge0 runs submitted code within its sandboxed execution environment; it is separate from the DSABG application services.


## Matchmaking

Matchmaking currently pairs players based on availability in the queue. It does not use player level or skill-based matching yet.


## Future Improvements

- Skill- or level-based matchmaking
- Additional practice and competition modes
- Further improvements to the player experience

---

*Personal project built to explore backend development, microservices, and competitive learning experiences.*
