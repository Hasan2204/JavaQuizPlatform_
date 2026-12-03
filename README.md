# QuizCraft

QuizCraft is a Java web application for creating and taking quizzes. It pairs a Spring Boot REST API with a small HTML, CSS, and vanilla JavaScript interface, and uses MySQL through Spring JDBC.

> **Schema note:** Read-only metadata inspection confirmed that the live MySQL tables follow the supplied ER diagram. The checked-in `database/schema.sql` is a legacy layout and does not match that database. Do not run it against an existing database. Quiz authoring and participant attempt persistence use the diagram's `question_options.is_correct` and `attempt_answers` fields. See [database notes](docs/database.md).

## Features in this checkout

- BCrypt password verification and server-side HTTP sessions
- Role checks for administrator, quiz creator, and participant API actions
- Administrator access to the user list, platform statistics, and quiz approval or rejection
- Quiz creation and editing by the authenticated creator account
- Creator can hide/delete owned quizzes without erasing existing attempt history
- Quiz changes return to `PENDING` for administrator review
- Creator-scoped quiz listing and detail access; edits to quizzes with attempts create a pending copy and preserve history
- Participant listing of approved quizzes, answer submission, and personal result history
- Responsive login, dashboard, and quiz-taking pages

Timed quiz attempts use the creator's duration as a server-recorded deadline. The participant sees a countdown, answers are saved as they are selected, and the app submits the saved answers when time expires. Quiz archiving, messaging, reminders, and a leaderboard are not implemented. See [the review notes](docs/test-plan.md).

## Technology stack

| Area | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.3.3, REST controllers |
| Data access | Spring JDBC / `JdbcTemplate` |
| Database | MySQL 8 |
| Password hashing | BCrypt (`spring-security-crypto`) |
| Frontend | HTML, CSS, vanilla JavaScript |
| Build and tests | Maven, JUnit 5, Spring Boot Test |

## Roles and permissions

| Role | Available API permissions |
|---|---|
| Admin | List users, read platform statistics, approve or reject quizzes, read quiz questions with answer keys |
| Quiz Creator | Create and edit owned quizzes; submit changes for administrator approval |
| Participant | List approved quizzes, read approved quiz questions, submit answers, and read their own results |

The API checks the role and session on the server. The browser does not store a user identity in `localStorage`. A session cookie is `HttpOnly` and uses `SameSite=Lax`.

## Project structure

```text
src/main/java/com/quizcraft/
  config/       Session authorization, MVC setup, optional account seeding
  controller/   REST endpoints
  model/        Request and response records
  repository/   JDBC queries
  service/      Authentication logic
src/main/resources/
  application.properties
  static/       Login, dashboard, quiz pages, JavaScript, CSS
database/       Legacy schema and seed artifacts; review notes apply
docs/           Database notes, test plan, ER diagram, contribution placeholders
```

## Database design

The provided ER image shows nine tables: `users`, `quizzes`, `questions`, `question_options`, `quiz_attempts`, `attempt_answers`, `messages`, `reminders`, and `system_settings`. Its visible relationships include creator-to-quiz, quiz-to-question, question-to-option, participant-to-attempt, attempt-to-answer, and user/message/reminder links.

![QuizCraft ER diagram](docs/QuizCraft_ER_Diagram.png)

See [docs/database.md](docs/database.md) for the table and relationship summary and the differences found between the diagram and the checked-in SQL.

## Prerequisites

- Java 21 (JDK)
- Maven 3.9 or later

## Database setup

The default setup uses an embedded H2 database stored in the project's `data/` folder. It creates the core tables automatically, so no MySQL installation, database import, or database password is needed. Each laptop has its own local database; the same demo logins are created on each one.

To use MySQL instead, install MySQL 8, create `quiz_platform_db`, import `database/local-dev-schema.sql` into that fresh database, and set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. Do not run that setup script against a database that contains data. The checked-in `database/schema.sql` is a legacy layout and is not compatible with the current repositories.

## Environment variables

Set connection details in the process environment. Never put the real values in a committed properties file or `.env` file.

| Variable | Purpose | Default |
|---|---|---|
| `DB_URL` | Optional JDBC URL override to use MySQL | `jdbc:h2:file:./data/quiz_platform_db;MODE=MySQL;DB_CLOSE_ON_EXIT=FALSE` |
| `DB_USERNAME` | Database username | `sa` for embedded H2; `root` for a typical MySQL setup |
| `DB_PASSWORD` | Database password | Blank for embedded H2; set it for MySQL |
| `QUIZCRAFT_DEMO_ACCOUNTS` | Seed the built-in local demo accounts | `true` |
| `QUIZCRAFT_ADMIN_EMAIL` / `QUIZCRAFT_ADMIN_PASSWORD` | Override the initial admin login | `admin@example.com` / `Admin123!` |
| `QUIZCRAFT_CREATOR_EMAIL` / `QUIZCRAFT_CREATOR_PASSWORD` | Override the initial creator login | `creator@example.com` / `Creator123!` |
| `QUIZCRAFT_PARTICIPANT_EMAIL` / `QUIZCRAFT_PARTICIPANT_PASSWORD` | Override the initial participant login | `participant@example.com` / `Participant123!` |
| `QUIZCRAFT_ADMIN_NAME`, `QUIZCRAFT_CREATOR_NAME`, `QUIZCRAFT_PARTICIPANT_NAME` | Optional account display names | Role name |

For a MySQL setup, enter the database password without saving it to a file:

```powershell
$securePassword = Read-Host 'MySQL password' -AsSecureString
$credential = [System.Management.Automation.PSCredential]::new('local', $securePassword)
$env:DB_PASSWORD = $credential.GetNetworkCredential().Password
```

On startup, the application creates these three demo users or resets their demo password and role if those email addresses already exist. Passwords are stored as BCrypt hashes. The example.com addresses are login IDs only, not Gmail mailboxes. Each laptop gets its own embedded database and the same demo logins. Accounts configured through `QUIZCRAFT_*` environment variables are only inserted when their email is absent. Override the demo credentials with the matching email/password variables, or disable built-in demo accounts with `QUIZCRAFT_DEMO_ACCOUNTS=false` before deploying to a shared or public server.

## Run the application

From the repository root, run:

```powershell
mvn spring-boot:run
```

Open [http://localhost:8080/](http://localhost:8080/).
| Role | Email | Password |
|---|---|---|
| Admin | `admin@example.com` | `Admin123!` |
| Creator | `creator@example.com` | `Creator123!` |
| Participant | `participant@example.com` | `Participant123!` |

## Tests

Run `mvn clean test`. The current automated tests cover BCrypt login outcomes, safe session creation and invalidation, unauthenticated access, role denials, and participant result ownership. They use stubs and do not connect to a production database. They do not verify database persistence, quiz approval workflows, full browser behavior, or the timed-attempt lifecycle. See [docs/test-plan.md](docs/test-plan.md) for the test matrix and current results.

## Security measures

- BCrypt hashes passwords before optional account insertion.
- The server stores the authenticated user in an HTTP session and does not trust an ID supplied in quiz creation or attempt submission.
- API requests require an authenticated session, with role restrictions applied server-side.
- Participants only see approved quizzes and their own result records; creators only see quizzes they own.
- Login inputs and quiz payloads receive validation; quiz creation is transactional.
- MySQL credentials come from environment variables when MySQL is selected. The default H2 database stays in the ignored local `data/` folder. Logs, build output, local properties, environment files, and common IDE files are ignored by Git.

## Known limitations

- The local database could not be authenticated, so the live schema and any persistent data remain unverified.
- `database/schema.sql` remains a legacy layout. `database/local-dev-schema.sql` supports the current core application on a fresh local database; it does not set up the unimplemented messaging and reminder flows.
- Automated integration coverage for timed attempts is still needed. The attempt deadline is stored in the existing `quiz_attempts.end_time` column while the status is `IN_PROGRESS`; finishing the attempt replaces it with the actual end time.
- Quiz archive endpoints and the messaging, reminder, and leaderboard flows are absent from the current source.
- The public Git remote could not be reached during this review, so its state and synchronization remain unchecked.

## Team contributions

Contribution details were not available in the repository. Complete the placeholders in [docs/contributions.md](docs/contributions.md) with verified team information before submission.
