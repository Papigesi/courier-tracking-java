# Courier Tracking

Spring Boot REST API for courier location history, traveled distance in meters using the Haversine formula, and store entrance detection within a 100-meter radius. Uses Java 25 and MySQL 8.4.

Location processing uses a transaction and a per-courier database lock. A unique index on `(courier_id, recorded_at)` prevents duplicate locations. Late locations update the traveled distance. Store proximity is evaluated through a Spring event listener before commit.

## Tech Stack

- Java 25
- Spring Boot, Spring MVC, Spring Data JPA
- Spring Security, JWT, HTTP Basic
- Hibernate, MySQL 8.4
- Maven, Lombok
- JUnit, Mockito, MockMvc
- Docker, Docker Compose
- OpenAPI, Swagger UI


## Business Rules

- A store entrance is detected when a courier moves from outside
  to within 100 meters of a store or when its initial position
  is within that radius.
- Remaining within the store radius does not create additional visits.
- Reentries into the same store within 60 seconds of the last
  recorded visit are ignored.
- Duplicate locations are ignored based on courier ID and timestamp.
- Store visits are persisted within the transaction and logged
  only after a successful commit.
- Late locations trigger incremental distance correction without
  changing the courier's latest known position.

## Design Patterns

- **Strategy Pattern:** Distance calculation is abstracted through
  the CalculateDistance interface. HaversineCalculation provides
  the current implementation, allowing alternative distance
  algorithms to be introduced without changing the business logic.

- **Observer Pattern:** Spring application events decouple courier
  location processing from store proximity detection and visitation
  logging. Store visits are processed within the existing transaction,
  while visitation logs are printed only after a successful commit.

## Architecture & Documentation

The following diagrams describe the application architecture,
location processing flow, and database schema:

- High-Level Architecture Diagram
- Sequence Diagram
- EER Diagram

See [Technical Documentation](docs/diagrams.md).

## Run with Docker

Install Docker with Docker Compose, start Docker, and run the following from the project directory.

1. Copy `.env.example` to `.env`. In PowerShell use `Copy-Item .env.example .env`, or in Bash use `cp .env.example .env`. Fill in every value, for example with local development settings like these.

   ```dotenv
   MYSQL_DATABASE=courier_tracking
   MYSQL_USER=courier
   MYSQL_PASSWORD=change-me-app-password
   MYSQL_ROOT_PASSWORD=change-me-root-password
   MYSQL_PORT=3307
   APP_PORT=8080
   ADMIN_PASSWORD=change-me-admin-password
   COURIER_PASSWORD=change-me-courier-password
   MONITORING_PASSWORD=change-me-monitoring-password
   JWT_SECRET=replace-with-base64-encoded-random-key
   ```

   Replace `JWT_SECRET` with a Base64-encoded random key of at least 32 bytes.

2. Build and start the services.

   ```sh
   docker compose up --build -d
   docker compose ps
   docker compose logs -f app
   ```

3. Access the API at `http://localhost:8080/api/stores` with a Bearer token obtained through login (see Authentication below). If you change `APP_PORT`, use that port in requests. MySQL is available on `127.0.0.1:3307`.

Docker builds the Java application and waits for the database health check before starting it. The scripts in `database/` create the schema and seed five stores when the MySQL volume is first initialized. Existing volumes retain their data and schema across restarts.

Stop the services with `docker compose down`. Database data stays in the named volume. The Docker build skips tests.

Prometheus is available at `http://localhost:9090` and Grafana at `http://localhost:3000`.

### Database Access

The database can be inspected using MySQL Workbench or another
SQL client.

- Host: `127.0.0.1`
- Port: `3307`
- Database: `MYSQL_DATABASE`
- Username: `MYSQL_USER`
- Password: `MYSQL_PASSWORD`

Use the corresponding values from the `.env` file.

Alternatively, access MySQL directly from the running container:

```bash
docker compose exec mysql mysql -u courier_user -p courier_tracker
```

Enter the password defined in `MYSQL_PASSWORD`.
Adjust the username and database name if changed in `.env`.

Example queries:

```sql
SELECT * FROM courier;
SELECT * FROM courier_location ORDER BY recorded_at;
SELECT * FROM store;
SELECT * FROM store_visit ORDER BY visited_time;
```

Use `exit;` to leave the MySQL shell.

### Interactive API Documentation

Swagger UI is available after starting the application:

http://localhost:8080/swagger-ui.html

If APP_PORT is changed, use the configured port instead. Sign in with HTTP Basic using the `admin` account and `ADMIN_PASSWORD`. To call API endpoints, obtain a JWT through login, then paste the access token into Swagger's **Authorize** dialog.

## Authentication

Startup creates `admin`, `courier`, and `monitoring` accounts if they do not already exist, using the corresponding passwords from `.env`. Changing these variables does not reset existing account passwords. A courier account needs a `user.courier_id` link for courier ownership checks.

Send `POST /api/auth/login` with a JSON body such as `{"username":"admin","password":"your-admin-password"}`. Use the returned `accessToken` in `Authorization: Bearer <accessToken>` for protected API requests. Tokens expire after 900 seconds; monitoring accounts cannot obtain tokens.

`GET /actuator/health` is public. Prometheus uses HTTP Basic with the `monitoring` account for `/actuator/prometheus`; other exposed Actuator endpoints and Swagger require HTTP Basic with the `admin` account.

## API

Send JSON request bodies with `Content-Type: application/json`.
These API endpoints can be tested via Swagger UI or API platforms such as Postman.

| Method | Path | Purpose                                       |
| --- | --- |-----------------------------------------------|
| POST | `/api/auth/login` | Obtain a JWT access token                    |
| POST | `/api/couriers` | Register a courier with an initial position   |
| POST | `/api/couriers/courier-locations` | Submit a timestamped location (Streamed data) |
| GET | `/api/couriers?page=0&size=20` | List couriers                                 |
| GET | `/api/couriers/{courierId}` | Get a courier                                 |
| GET | `/api/couriers/{courierId}/courier-total-distance` | Get traveled distance in meters               |
| GET | `/api/stores` | List stores                                   |
| GET | `/api/stores/{storeId}` | Get a store                                   |

Register a courier using `POST /api/couriers`.

```json
{"fullName":"Example Courier","lat":40.9923307,"lng":29.1244229}
```

Submit a location using `POST /api/couriers/courier-locations`. Replace `courierId` with the returned ID and `time` with the actual UTC observation time. Registration records the initial position at server time.

```json
{"courierId":1,"time":"2026-12-01T12:00:00Z","lat":40.9925,"lng":29.1246}
```

## Testing
Java 25 is required. Maven Wrapper is included in the project.

Start the MySQL container:

```bash
docker compose up -d --wait mysql
```

Run commands from the project root. `CourierTrackingApplicationTests` activates the `test` profile, which loads `.env` through `src/test/resources/application-test.properties`. This test starts the full application context and requires an initialized MySQL database. The security tests use in-memory accounts and do not require MySQL.

**Windows (PowerShell):**

```powershell
.\mvnw.cmd test
```

**Linux/macOS:**

```bash
./mvnw test
```

For tests running on the host, set `MYSQL_PORT=3307` in `.env` to connect to Docker MySQL (the test profile's default), or `MYSQL_PORT=3306` to connect to a local MySQL instance. Match the database name and credentials to that instance, and initialize its schema and seed data using the SQL scripts in `database/`.

The Docker application always connects to `mysql:3306` through `SPRING_DATASOURCE_URL` in Compose; changing `MYSQL_PORT` does not change that connection or the published `3307` port.

## Known limitations

Late locations correct distance, but store visits already recorded for later timestamps are not reconciled. This can produce extra or missing visits and violate the 60-second reentry rule.

As a recommendation, more extensive and detailed unit/integration/system/acceptance  testing could be conducted.
