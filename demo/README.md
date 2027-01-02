# Gobang web application

This directory contains the Spring Boot application for **Gobang**, an undergraduate **J2EE course assignment**. The game supports same-screen play, a computer opponent, saved games and read-only spectator links.

## Run from this directory

Use JDK 17. The first command builds the application and runs the Java tests.

```sh
./mvnw clean verify
java -jar target/demo-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

On Windows, use `.\mvnw.cmd`. Open [Gobang](http://127.0.0.1:8080/), register and sign in. Start the app from this directory on subsequent runs to reuse the local H2 database in `.gobang/`.

[Full guide](../README.md) · [Browser tests](../README.md#tests) · [MySQL and RabbitMQ](../README.md#deployment) · [MIT License](LICENSE)
