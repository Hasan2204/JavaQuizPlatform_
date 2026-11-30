# QuizCraft

QuizCraft is a Java web application for creating and taking quizzes. It pairs a Spring Boot REST API with a small HTML, CSS, and vanilla JavaScript interface, and uses MySQL through Spring JDBC.

> **Schema note:** Read-only metadata inspection confirmed that the live MySQL tables follow the supplied ER diagram. The checked-in `database/schema.sql` is a legacy layout and does not match that database. Do not run it against an existing database. Quiz authoring now stores answer keys in `question_options.is_correct`; participant attempt persistence still needs schema alignment. See [database notes](docs/database.md).

## Features in this checkout

- BCrypt password verification and server-side HTTP sessions
- Role checks for administrator, quiz creator, and participant API actions
- Administrator access to the user list, platform statistics, and quiz approval or rejection
- Quiz creation and editing by the authenticated creator account
- Quiz changes return to `PENDING` for administrator review
- Creator-scoped quiz listing and detail access; edits are blocked after attempts exist
- Participant listing of approved quizzes, answer submission, and personal result history
- Responsive login, dashboard, and quiz-taking pages

Quiz archiving, messaging, reminders, a leaderboard, and server-enforced attempt deadlines are not implemented in the checked-in source. The browser shows quiz duration as information; it does not enforce a timer. These limits are described in [the review notes](docs/test-plan.md).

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

See [docs/database.md](docs/database.md) for the table and relationship summary and the differences found between the diagram and the checked-in SQL. The live database structure has not been re-read because the local MySQL server rejected the configured connection password.

## Prerequisites

- Java 21 (JDK)
- Maven 3.9 or later
- MySQL 8

## Database setup

1. Create or select the database named `quiz_platform_db`.
2. For a new database, use a verified DDL export matching the supplied ER diagram; the checked-in legacy `database/schema.sql` is not suitable.
3. Review and align that schema before importing it into a new development database.

`spring.sql.init.mode=never` disables automatic SQL initialization. The checked-in `database/schema.sql` is a legacy layout and is not a verified setup script for the schema in the ER image. Do not run it against the existing database. `database/seed.sql` is intentionally disabled for the same reason.

## Environment variables

Set connection details in the process environment. Never put the real values in a committed properties file or `.env` file.

| Variable | Purpose | Default |
|---|---|---|
| `DB_URL` | JDBC URL | `jdbc:mysql://localhost:3306/quiz_platform_db` |
| `DB_USERNAME` | MySQL username | `root` |
| `DB_PASSWORD` | MySQL password | Required |
| `QUIZCRAFT_ADMIN_EMAIL` / `QUIZCRAFT_ADMIN_PASSWORD` | Optional initial admin account | Not seeded unless both are set |
| `QUIZCRAFT_CREATOR_EMAIL` / `QUIZCRAFT_CREATOR_PASSWORD` | Optional initial creator account | Not seeded unless both are set |
| `QUIZCRAFT_PARTICIPANT_EMAIL` / `QUIZCRAFT_PARTICIPANT_PASSWORD` | Optional initial participant account | Not seeded unless both are set |
| `QUIZCRAFT_ADMIN_NAME`, `QUIZCRAFT_CREATOR_NAME`, `QUIZCRAFT_PARTICIPANT_NAME` | Optional account display names | Role name |

For PowerShell, enter the database password without saving it to a file:

```powershell
$securePassword = Read-Host 'MySQL password' -AsSecureString
$credential = [System.Management.Automation.PSCredential]::new('local', $securePassword)
$env:DB_PASSWORD = $credential.GetNetworkCredential().Password
```

Configure optional account emails and passwords in the same local shell if needed. The application BCrypt-hashes a configured password and inserts the account only when its email is absent. It does not replace existing accounts. No demo accounts or default passwords are supplied.

## Run the application

From the repository root, after the database schema and environment are ready:

```powershell
mvn clean test
mvn spring-boot:run
```

Open [http://localhost:8080/](http://localhost:8080/).

## Tests

Run `mvn clean test`. The current automated tests cover BCrypt login outcomes, safe session creation and invalidation, unauthenticated access, role denials, and participant result ownership. They use stubs and do not connect to a production database. They do not verify database persistence, quiz approval workflows, full browser behavior, or attempt deadlines. See [docs/test-plan.md](docs/test-plan.md) for the test matrix and current results.

## Security measures

- BCrypt hashes passwords before optional account insertion.
- The server stores the authenticated user in an HTTP session and does not trust an ID supplied in quiz creation or attempt submission.
- API requests require an authenticated session, with role restrictions applied server-side.
- Participants only see approved quizzes and their own result records; creators only see quizzes they own.
- Login inputs and quiz payloads receive validation; quiz creation is transactional.
- Local database credentials come from environment variables. Logs, build output, local properties, environment files, and common IDE files are ignored by Git.

## Known limitations

- The local database could not be authenticated, so the live schema and any persistent data remain unverified.
- The ER diagram does not match `database/schema.sql` or several repository queries. A schema export and compatibility review are required before a fresh installation or database-backed integration test.
- The timer is not enforced by the server. The current attempt schema and repository do not record an expiry or `EXPIRED` status.
- Quiz archive endpoints and the messaging, reminder, and leaderboard flows are absent from the current source.
- The public Git remote could not be reached during this review, so its state and synchronization remain unchecked.

## Team contributions

Contribution details were not available in the repository. Complete the placeholders in [docs/contributions.md](docs/contributions.md) with verified team information before submission.
