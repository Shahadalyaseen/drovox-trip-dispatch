# Wisal (وصال) – Trip Dispatch API

**A trip dispatch and driver assignment system for a Riyadh transport company.**

Wisal helps a dispatcher assign the right driver to each of today's trips and track every trip from pickup to drop-off. The server enforces the business rules (driver eligibility, the 15-minute gap between trips, pricing and trip status), so assignment mistakes and conflicting bookings are rejected, even when the API is called directly without the page.

## Key features

- **Driver eligibility with reasons:** for any trip, every driver is listed as eligible or not, and if not, *why* (inactive, too few seats, or a time conflict with a named trip).
- **Conflict prevention:** a driver can never hold two trips less than 15 minutes apart.
- **Safe concurrent assignment:** two dispatchers assigning the same driver at the same moment cannot both succeed (database row locks).
- **Pricing:** every trip's price is calculated from the pricing rules, in exact decimal arithmetic.
- **Trip status management:** `scheduled → assigned → in_progress → completed`, with cancelling only before the trip starts.
- **Robust data import:** the provided JSON files are validated record by record; problems are fixed, flagged or rejected, never silently saved.
- **One error format:** every error comes back as the same JSON shape with a clear message and the right HTTP status.
- **Dispatcher page:** a simple web page that uses the API.

## Technologies

| Technology | Purpose |
|---|---|
| Java 21 | Main language |
| Spring Boot 4.2 (Web MVC, Validation) | REST API |
| Spring Data JPA / Hibernate | Database access, transactions and row locks |
| H2 (file mode) | Database, no installation needed |
| HTML, CSS, JavaScript | Dispatcher page |
| JUnit 5, MockMvc | Unit and API tests |
| Maven (wrapper included) | Build and dependencies |

## Architecture

A layered architecture, with **no business logic in the controllers**:

- **Controller layer** (`web/`): HTTP requests and responses, request validation, the single error format.
- **Service layer** (`service/`): all business rules: eligibility, conflicts, pricing, status transitions and assignment.
- **Repository layer** (`repository/`): database access, including the `SELECT ... FOR UPDATE` locking queries.
- **Entity layer** (`model/`): `Trip`, `Driver` and the `TripStatus` enum.
- **Import** (`importer/`): loads and validates the JSON files.

The current time is fixed at **2026-12-15T09:30:00+03:00**, as the task requires. The machine clock is never used (see `config/ClockConfig.java`).

---

## How to run

You need **Java 21**. You do not need to install Maven or a database: the Maven wrapper (`mvnw`) and H2 come with the project.

```powershell
cd dispatch
.\mvnw.cmd spring-boot:run          # Windows
./mvnw spring-boot:run              # macOS / Linux
```

Then open **http://localhost:8080**. That is the dispatcher page.

### Import step
- **First run:** when the database is empty, the app imports `data/drivers.json` and `data/trips.json` automatically at startup. A report of what was imported, rejected and corrected is printed in the console.
- **Re-import at any time:** this wipes the database and loads the files again.
  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--import"
  ```
- The database file is created in `db/`, relative to where the app is started. It is git-ignored.
- You can browse the tables at http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./db/dispatch`, user `sa`, empty password).

### Tests
```powershell
cd dispatch
.\mvnw.cmd test
```
There are 34 tests, and they use a separate in-memory database.

---

## Project structure

```
data/                      the provided JSON files (input of the import)
dispatch/                  the Spring Boot application
  src/main/java/com/drovox/dispatch/
    config/ClockConfig       the fixed "now" (a Clock bean) and the Riyadh time zone
    model/                   JPA entities: Trip, Driver, and the TripStatus enum (transition rules)
    repository/              Spring Data repositories, including the SELECT ... FOR UPDATE queries
    service/                 business rules
      PriceCalculator          pricing
      EligibilityChecker       active / seats / 15-minute gap rules, with reasons
      TripService              list, summary, assign, unassign, start, complete, cancel (transactions + locks)
    importer/                import step: DataImporter (validation and fixes), ImportRunner (runs it at startup)
    error/ApiException       a broken rule, with HTTP status and error code
    web/                     controllers, DTOs, GlobalExceptionHandler (single error format)
  src/main/resources/
    application.properties   database, fixed time, import settings
    static/index.html        the dispatcher page (branded "Wisal" / وصال, styled after my earlier Etzan project)
    static/images/           Wisal icon (SVG) and illustration
  src/test/java/...          tests
```

The layers are kept strict: **controllers have no business logic.** Every rule lives in the service layer, so the API rejects an invalid request even when it is called directly, without the page.

## API

All responses are JSON. Times are ISO-8601 in Riyadh time (`2026-12-15T10:00:00+03:00`).

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/trips?status=&search=` | Today's trips sorted by start time. `status` filters (e.g. `scheduled`); `search` matches the passenger name (contains, case-insensitive). Each trip includes `price` and `driver`. |
| `GET` | `/trips/{id}` | One trip. (Extra; handy for debugging.) |
| `GET` | `/trips/{id}/drivers` | Every driver with `eligible` and `reasons` (why not), plus `tripAssignable`. |
| `POST` | `/trips/{id}/assign` | Body `{"driverId": "D1"}`. Assigns, or re-assigns, a driver. |
| `POST` | `/trips/{id}/unassign` | `assigned` → `scheduled`, and the driver is removed. |
| `POST` | `/trips/{id}/start` | `assigned` → `in_progress`. Needs a driver. |
| `POST` | `/trips/{id}/complete` | `in_progress` → `completed`. |
| `POST` | `/trips/{id}/cancel` | `scheduled` or `assigned` → `cancelled`. |
| `GET` | `/summary` | `countsByStatus` for today and `upcomingWithoutDriver` (scheduled trips with no driver that have not started yet). |

I kept the paths from the task. Successful actions return the updated trip.

### Error format
Every error, whether a broken rule, a validation error, a bad JSON body, an unknown path or an unexpected exception, has this shape:

```json
{
  "status": 422,
  "error": "DRIVER_NOT_ELIGIBLE",
  "message": "Driver D1 cannot take trip T-1003.",
  "details": ["Time conflict with trip T-1004 (10:15-10:50 Riyadh): needs at least 15 minutes between trips"],
  "path": "/trips/T-1003/assign"
}
```

| HTTP | `error` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR`, `INVALID_BODY`, `INVALID_STATUS_FILTER` | The request itself is malformed |
| 404 | `TRIP_NOT_FOUND`, `DRIVER_NOT_FOUND`, `NOT_FOUND` | The trip, driver or path does not exist |
| 409 | `INVALID_STATUS_TRANSITION`, `NO_DRIVER` | The action is not allowed in the trip's current state |
| 409 | `CONCURRENT_UPDATE` | Another request held the row lock too long (safe to retry) |
| 422 | `DRIVER_NOT_ELIGIBLE` | Request understood, but the driver breaks a rule. `details` lists every reason |
| 500 | `INTERNAL_ERROR` | Unexpected; logged on the server, no internals leaked |

---

## Business rules: where they live

- **Status transitions:** `TripStatus.canMoveTo` is a single table of allowed moves. `scheduled→assigned→in_progress→completed`, cancel only from `scheduled`/`assigned`, and the only backwards move is `assigned→scheduled` (unassign). Starting also requires a driver (`NO_DRIVER`).
- **Eligibility:** `EligibilityChecker.check` reports **all** failed rules, not only the first one: inactive, too few seats, and each conflicting trip. Two trips conflict when `startA < endB + 15min` and `startB < endA + 15min`, so a gap of exactly 15 minutes is allowed. Cancelled trips are ignored. Completed and in-progress trips do count.
- **Price:** `PriceCalculator`: `10 + 1.75 × km`, then `× 1.15` if there are 6 or more passengers, then a minimum of 20, rounded to 2 decimals (HALF_UP). It uses `BigDecimal`, so money is exact. A trip with no distance has `price: null`.

---

## 3 decisions I made

### 1. Preventing double assignment with row locks (pessimistic locking)
**Alternatives:**
- **Optimistic locking** (`@Version`): the version would sit on the *trip*, but two dispatchers change *two different trips*, so there is no version conflict to detect. I would need a version on the driver that I bump artificially.
- **`synchronized` in Java:** only works with a single server instance.
- **A database constraint:** "no two trips of one driver within 15 minutes of each other" cannot be written as a simple unique constraint.

**Choice:** lock the driver row with `SELECT ... FOR UPDATE` inside the assign transaction. It is simple, correct across several app instances sharing one database, and the waiting only affects requests for the *same driver*. (Trips also have `@Version`, as a safety net against lost updates.)

### 2. Import policy: fix only what is safe and obvious, otherwise reject, and never silently
**Alternatives:** reject the whole file on the first problem (too strict: one typo blocks the whole day), or "best effort", saving whatever parses (this would save broken states, e.g. an inactive driver on an assigned trip).

**Choice:** each record is validated on its own. Unambiguous issues are fixed, e.g. `"3"` → `3`. A state that breaks a business rule is downgraded to a valid one, e.g. assigned to an inactive driver → `scheduled`. Anything else is rejected. Every fix or rejection is printed in the import report **and** stored on the trip as `importNote`, which the page shows to the dispatcher. The import is one transaction: if a file cannot be read, the existing data is untouched.

### 3. H2 file database, UTC instants and an injected Clock
**Alternatives:** MySQL or PostgreSQL (more realistic, but every reviewer would have to install and configure it), or SQLite (weak row-level locking with JPA, and it needs a community dialect).

**Choice:** H2 in file mode. It needs zero installation, it is a real SQL database with row locks (`FOR UPDATE`, which decision 1 needs), and switching to PostgreSQL is a configuration change. All times are stored as UTC `Instant`s and converted to Riyadh time only for display, and "now" comes from a `Clock` bean. That makes the mixed `Z` / `+03:00` formats in the data a non-issue and makes the fixed time trivial to test.

---

## Data problems found and how I handled them

The import prints this report at startup:

| Record | Problem | Handling |
|---|---|---|
| **T-1006** | Appears twice with the same id but different start times (11:30 and 12:30 Riyadh). | No way to know which is right. **Kept the first, dropped the second**, and put a note on T-1006 naming the other time so the dispatcher can confirm it. Reported as rejected. |
| **T-1013** | `passengers` is the string `"3"`. | Unambiguous, so it is **read as 3** and noted. (A non-numeric string such as `"three"` would be rejected.) |
| **T-1008** | `dropoff` and `distance_km` are `null`. | The trip is real, so it is **kept**. The price is `null` (shown as "n/a"), and the note says the price cannot be calculated. |
| **T-1009** | `start_time` uses `+03:00` while the others use `Z`. | Not an error, but a trap if times are compared as strings. Everything is parsed with `OffsetDateTime` and **stored as UTC**. |
| **T-1012** | `assigned` to **D4, who is inactive**. | This breaks the eligibility rule, so it is **unassigned and set back to `scheduled`**, with a note. (The import runs the same `EligibilityChecker` as the API, so seats and conflicts are checked too.) |
| **T-1010** | Still `scheduled`, but its start time (07:00) is before "now" (09:30). | The trip may still be real (late passenger, data entry), so it is **kept unchanged and flagged** with a note. It does not count as "upcoming" in the summary. |
| **T-1007** | 15 passengers, but the biggest vehicle has 12 seats. | Valid data; it just cannot be served by any driver. The import keeps it, and `/trips/{id}/drivers` shows every driver as ineligible with the seats reason. |

Other checks run on every record, even though these files don't trigger them: missing or blank required fields, unparseable dates, unknown status values, numbers below 1, unknown driver ids, `in_progress`/`completed` trips without a driver (rejected), and duplicate driver ids. Some of these are covered by `DataImporterTest`.

---

## How double assignment is prevented

`TripService.assign` runs in one database transaction:

1. `SELECT ... FOR UPDATE` on the **trip** row, so two requests cannot change the same trip at once.
2. Check that the trip's status allows assigning.
3. `SELECT ... FOR UPDATE` on the **driver** row. **This is the key step:** if another dispatcher is assigning the same driver right now, this request **waits** here until the other transaction commits.
4. Run the eligibility check, including the 15-minute conflict check against the driver's trips. Because the check runs *after* getting the lock, it sees the other dispatcher's committed assignment.
5. Save and commit, which releases the locks.

So, for dispatchers A and B assigning driver D1 to overlapping trips at the same moment: A gets the lock, B waits, A commits, then B re-checks, sees the conflict and gets a `422 DRIVER_NOT_ELIGIBLE` with the reason. If a lock is held longer than `LOCK_TIMEOUT` (10s), the request fails with `409 CONCURRENT_UPDATE` instead of hanging.

**Proof:** `ConcurrentAssignmentTest` starts two threads together, five times. With the locks, exactly one wins every time. As a check, I temporarily replaced the locking queries with plain `findById`, and the test failed 5/5 with **both** assignments succeeding. So the test really detects the race.

---

## What I would improve with more time / known limitations

- **No time-based rules on actions:** the task doesn't ask for them, so a trip can be started before its start time, and a past trip can still be assigned. I would add a configurable window.
- **Duplicate resolution is a guess** (keep first). In a real system I would ask where the data comes from: a "last updated" field would decide properly.
- **The page doesn't live-refresh:** a second dispatcher sees changes after their next action or a reload. The server still rejects anything stale. Polling or server-sent events would fix this.
- **Cancelled trips keep their driver** (for history). They never block the driver, but the page still shows the name.
- **The H2 database location depends on the working directory** (`db/` under wherever the app starts). For production I would use PostgreSQL. The same `FOR UPDATE` approach works there unchanged.
- No authentication, audit log (who changed what) or pagination. None was required.

---

## Development process

This was my first Spring Boot project, and I built it as a hands-on way to learn backend development in Java.

**What I did:**
- Analysed the task and the business rules, and chose the stack: Java + Spring Boot, with H2 instead of MySQL so a reviewer can run the project with no database to install.
- Created the Spring Boot project (dependencies, package structure) and the GitHub repository, and committed the work step by step.
- Built the project layer by layer: entities and repositories, then the business rules, the import, the API, the tests and the page, running and checking each part before moving on.
- Investigated the data files and decided how each problem should be handled (see *Data problems* above).
- Tested the API directly (valid requests and every kind of error) and tested two dispatchers assigning the same driver at the same moment.
- Proved the concurrency test really detects the race: with the locks removed it fails, with the locks it passes.
- Found and fixed a database bug: the trip status was stored as an H2-specific `ENUM` column, which once returned a number instead of the status name and broke the page. I changed it to a plain `varchar` column (`Trip.java`).
- Redesigned the dispatcher page under the **Wisal** brand, reusing the navy and mint visual identity of my earlier project, Etzan.

### Where I used AI
I used Claude as a coding assistant to help write code, tests and documentation, and to learn Spring Boot concepts faster. I reviewed and tested everything, and I can explain and change any part of the code.

## Time spent

About **6 hours** in total, including learning Spring Boot, building, testing and the page.

## What I learned

- Building a REST API with Spring Boot, in a layered architecture.
- Modelling data with JPA entities and repositories.
- Enforcing business rules on the server, with clear error responses.
- Database transactions and row locking for concurrent requests.
- Handling messy real-world data safely during import.
- Writing automated tests, including a test for a race condition.
