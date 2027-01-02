# <img src="demo/src/main/resources/static/images/gobang.svg" width="36" height="36" alt=""> Gobang

**A browser-based Gomoku game built for an undergraduate J2EE course assignment.**

Play against the computer or take turns with a friend on the same screen. Save a position, pick it up later, or invite someone to watch from a second browser. The interface is in Simplified Chinese.

[Quick start](#quick-start) · [How a move works](#how-a-move-works) · [Project structure](#project-structure) · [Tests](#tests) · [Deployment](#deployment)

![A 15 by 15 Gobang board in play, with game controls and saved games on the right](docs/game.png)

## Quick start

Install **JDK 17**. The Maven Wrapper downloads Maven and the project dependencies on the first build. The local profile uses an embedded H2 database, so you can play without setting up MySQL, RabbitMQ or Node.js.

```sh
git clone https://github.com/kody1126/gobang.git
cd gobang/demo
./mvnw clean verify
java -jar target/demo-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

On Windows, use `.\mvnw.cmd` in place of `./mvnw`. If port 8080 is busy, append `--server.port=8081` to the Java command and use that port in the URL.

1. Open [the local app](http://127.0.0.1:8080/). Choose the registration link below the sign-in form.
2. Pick a username and a password of 6–128 characters. For a local demo, use a test phone number such as `13900000001`. The form checks the format and sends no SMS.
3. Sign in with your username or phone number. Click any intersection to play Black.

Start the app from the same directory next time. H2 stores accounts and saved games in `.gobang/` relative to the working directory.

## Play a game

Black moves first on a **15 × 15** board. Five or more consecutive stones of one color win horizontally, vertically or diagonally. There are no forbidden moves. A full board without a winner is a draw.

| Mode | What to try |
| --- | --- |
| Two players | Alternate Black and White on one device. Use Tab to enter the board, the arrow keys to move, and Enter or Space to place a stone. |
| Computer | Play Black. The computer replies as White unless your move ends the game. |
| Spectator | Open an invitation in a private window to watch the board and move history without signing in. Spectators cannot place stones. |

**Try a nine-move game.** In two-player mode, start at the top left. Alternate between the first two rows, moving one column to the right after each pair of stones. Play `A1 A2 B1 B2 C1 C2 D1 D2`, then save. Black wins with `E1`. Load the save and try a different ninth move.

**Save before leaving.** Each account has one active game and up to 100 manual saves. Refreshing the page restores the active game. The server can discard it after 30 minutes of inactivity, on cache eviction or at shutdown.

**Control who can watch.** Anyone with the link can watch until you revoke it, start over, switch modes or load a save. You can revoke an invitation without losing your position. A spectator snapshot expires after 30 minutes without updates. Local mode listens on the loopback interface, so use two windows on the same computer for the demo.

## How a move works

What happens when two tabs try to play the same turn? In the current Java 17 and Spring Boot 3.5 implementation, the server owns the position and the browser displays the result.

1. [The browser](demo/src/main/resources/static/JS/wuziqi.js) sends the coordinates, player color and board version to [Spring MVC](demo/src/main/java/com/example/demo/controller/GameController.java). Thymeleaf renders the page and Spring Security manages sign-in, roles and CSRF protection.
2. [GameStateService](demo/src/main/java/com/example/demo/service/GameStateService.java) checks the version and applies the move atomically for that account. If two tabs play the same turn, the second gets HTTP 409 and reloads the current position.
3. [GameRules](demo/src/main/java/com/example/demo/game/GameRules.java) checks the four lines through the new stone. A single move can complete several winning lines. The board highlights all of them.
4. [ComputerPlayer](demo/src/main/java/com/example/demo/game/ComputerPlayer.java) takes an immediate win or blocks an immediate threat. Otherwise it scores open lines for both sides and favors the center on ties. A line with room for only four stones scores nothing.
5. When you choose Save, [the save service](demo/src/main/java/com/example/demo/service/impl/GameRecordServiceImpl.java) uses MyBatis-Plus to write a snapshot to the database. On load, [GameCodec](demo/src/main/java/com/example/demo/game/GameCodec.java) checks the board and replays the available move history before replacing the active game.

## Project structure

```text
gobang/
├── demo/                             Spring Boot application
│   ├── pom.xml                       Maven dependencies and build settings
│   ├── src/main/java/com/example/demo/
│   │   ├── controller/               Web pages and API endpoints
│   │   ├── game/                     Rules, computer moves and save validation
│   │   ├── service/                  Active games, accounts, saves and spectators
│   │   ├── model/                    User and saved game entities
│   │   ├── mapper/                   MyBatis database queries
│   │   ├── security/                 Sign-in and user identity
│   │   └── config/                   Spring Security and RabbitMQ configuration
│   ├── src/main/resources/           Templates, JavaScript, CSS, SQL and settings
│   ├── src/test/                     Java tests and fixtures
│   └── e2e/                          Playwright browser tests
└── docs/                             Game screenshot
```

## Tests

From `demo/`, run `./mvnw clean verify` to build the executable JAR and run JUnit and MockMvc tests against an isolated in-memory H2 database. The suite covers game rules, concurrent requests, save validation, sessions and spectator links.

For browser tests, build the JAR first, install Node.js 20 or later, then run the following commands from `demo/`.

```sh
cd e2e
npm ci
npx playwright install chromium
npm test
```

[The Playwright suite](demo/e2e/game.test.cjs) starts the JAR on a random loopback port with a fresh database and stops it afterwards. Set `CHROMIUM_PATH` to an existing Chromium executable to skip the browser download.

## Deployment

### MySQL

Without the `local` profile, the application expects MySQL. From `demo/`, run the [schema script](demo/src/main/resources/db/init-database.sql) once with an account that can create the database and tables.

```sh
mysql -u root -p < src/main/resources/db/init-database.sql
```

Create a separate application account with read and write access to `gobang_db`. Supply credentials through the process environment, then run `java -jar target/demo-0.0.1-SNAPSHOT.jar`.

| Environment variable | Purpose |
| --- | --- |
| `DB_USER`, `DB_PASSWORD` | MySQL credentials. The default username is `gobang`. |
| `SPRING_DATASOURCE_URL` | Override the JDBC URL. The default points to `gobang_db` on `localhost:3306`. |
| `GOBANG_ADMIN_PASSWORD` | Optionally create the initial `admin` account if missing. Remove the variable after setup. |
| `GOBANG_RABBIT_ENABLED` | Set to `true` to broadcast spectator updates across instances. Defaults to `false`. |
| `SPRING_RABBITMQ_HOST`, `SPRING_RABBITMQ_PORT`, `SPRING_RABBITMQ_USERNAME`, `SPRING_RABBITMQ_PASSWORD` | Connection settings for the optional RabbitMQ broker. |

Administrators can manage users, review and delete saved games, and access the configured Actuator endpoints. A fresh database has no preset users.

### Spectators across instances

A single instance uses Caffeine for active games and spectator snapshots. With RabbitMQ enabled, each instance binds a temporary queue to the `gobang.spectators` fanout exchange. Keep each player on the same instance because sessions and live games remain in memory.

During a broker outage, local play continues. The publisher retries failed sends every two seconds and keeps the latest snapshot or closure per room for up to 30 minutes, with a limit of 2,000 rooms. Restarts, eviction or an offline receiver can leave a remote viewer with a stale position until the next update or expiry.

## License

[MIT License](demo/LICENSE)
