# Setup and Verification Checklist

Run the steps in order. Commands assume Linux/macOS and a shell opened at the project root.
Nothing has been run yet, so **stop at the first failure and send me the exact error** (see the last section).

## 0. Prerequisites

- JDK 21 (`java -version`)
- Maven 3.9+ (`mvn -version`)
- PostgreSQL 14+ reachable from your machine (or Docker to run one)
- **Docker** running, for the integration tests (Testcontainers)

## 1. Check that every file is in place

```bash
find src -name '*.java' | wc -l          # 184 Java files expected (main + test)
ls pom.xml .env.example .gitignore README.md docs/SETUP.md docs/API.md
ls src/main/resources/db/migration       # V1 ... V5
ls src/main/resources                    # application.yml, application-dev.yml
ls src/test/resources                    # application-test.yml
```

If the count differs, a file was missed or a path is wrong. Compare against the master checklist in the chat.

## 2. Create the database (matches the dev defaults)

```bash
psql -U postgres -c "CREATE USER campus_dev WITH PASSWORD 'campus_dev_password';"
psql -U postgres -c "CREATE DATABASE campus_scheduling OWNER campus_dev;"
```

Using Docker instead:

```bash
docker run -d --name campus-pg -e POSTGRES_USER=campus_dev -e POSTGRES_PASSWORD=campus_dev_password \
  -e POSTGRES_DB=campus_scheduling -p 5432:5432 postgres:16-alpine
```

## 3. Configure the environment

```bash
cp .env.example .env
# Edit .env. For local development the defaults of the dev profile are enough, so you may leave DB_* and
# JWT_SECRET blank, but set the bootstrap admin so you can log in:
#   BOOTSTRAP_ADMIN_EMAIL=admin@campus.test
#   BOOTSTRAP_ADMIN_PASSWORD=<at least 12 characters>
set -a; source .env; set +a
```

An empty `DB_USERNAME=` or `JWT_SECRET=` line exports an empty value, which overrides the dev default.
Delete those lines or give them real values.

## 4. Compile

```bash
mvn -q -DskipTests clean package
```

Fix any compile errors first (send them to me with the file name and line).

## 5. Unit tests (no database, no Docker)

```bash
mvn test -DexcludedGroups=integration
```

## 6. Integration and concurrency tests (needs Docker)

```bash
mvn test -Dgroups=integration
```

This starts a PostgreSQL 16 container, applies migrations V1 to V5 and runs the API, security, override,
concurrency, database-guarantee and importer tests.

## 7. Start the application (migrates the database)

```bash
mvn spring-boot:run
# or: java -jar target/campus-scheduling-0.1.0-SNAPSHOT.jar
```

Flyway applies V1 to V5 on startup. Check:

```bash
curl -s localhost:8080/actuator/health
```

If you set `BOOTSTRAP_ADMIN_*`, the log shows the system administrator being created. **Remove those two
variables afterwards.**

## 8. Smoke test

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@campus.test","password":"<your bootstrap password>"}' | sed 's/.*"token":"\([^"]*\)".*/\1/')

curl -s -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/facilities
```

Swagger UI (dev profile): http://localhost:8080/swagger-ui.html, then **Authorize** with the token.

## 9. Import the dataset

Stop the running application first (the importer starts the application, imports, and exits).

```bash
DATASET=/absolute/path/resource_booking_optimized_dataset_v2.csv

# Dry run: does everything, then rolls back, and prints the report.
mvn spring-boot:run -Dspring-boot.run.arguments="--app.dataset-import.path=$DATASET --app.dataset-import.dry-run=true --app.dataset-import.exit-when-done=true"

# Real import (idempotent: running it again skips what is already imported).
mvn spring-boot:run -Dspring-boot.run.arguments="--app.dataset-import.path=$DATASET --app.dataset-import.exit-when-done=true"
```

Expected from my analysis of the file (verify against the report): about 1,295 bookings imported,
17 skipped for ending at or after midnight, 19 facilities created, and warnings about the seeded
`Badminton Court 1` and `Badminton Court 2`, which are reused unchanged.

## 10. Benchmark (after the import)

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--app.benchmark.dataset-path=$DATASET --app.benchmark.concurrency=4 --app.benchmark.max-requests=500 --app.benchmark.exit-when-done=true"
```

Read the report: outcome counts, throughput, latency percentiles, E3 retries, and the final line
`RESULT: PASS` (no overlapping bookings created). The process exits with code 2 if the check fails.
Try concurrency 1, 2, 4 and 8 to compare. Do not enable the importer and the benchmark in the same start.

After a run you can also read `GET /api/v1/admin/performance` as a system administrator.

## 11. Production notes

- `SPRING_PROFILES_ACTIVE=prod` (no dev defaults: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` and `JWT_SECRET` must be set;
  note there is no `application-prod.yml`, so the base `application.yml` applies).
- Keep `SWAGGER_ENABLED=false`, set `CORS_ALLOWED_ORIGINS` to your real front-end origin, and set
  `APP_SCHEDULING_TIMEZONE`.
- Serve behind HTTPS; the application does not terminate TLS.
- Never commit `.env`.

## If something fails

Send me the **exact** error text (compiler message, stack trace top and cause, or the failing test name with its
assertion message) and the file it points to. For a failing test I will tell you whether the test or the
production code is wrong. I have not run any of this, so treat a first-build failure as expected, not alarming.