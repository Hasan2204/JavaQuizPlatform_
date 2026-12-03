# Review 2 test plan and results

## Automated test scope

The suite uses JUnit 5 and Spring's mock servlet types. Repository dependencies are stubbed, so the tests do not access MySQL, alter data, or depend on production accounts.

| Area | Check | Result |
|---|---|---|
| Authentication | BCrypt accepts a valid hash and returns a safe user record | Pass |
| Authentication | Invalid and missing passwords are rejected | Pass |
| Session | Successful login creates a server session with the user identity | Pass |
| Session | Failed login does not create a session | Pass |
| Session | Logout invalidates the server session | Pass |
| Access control | Unauthenticated API request returns 401 | Pass |
| Admin access | Participant cannot read the admin user endpoint | Pass |
| Admin access | Creator cannot approve or reject a quiz | Pass |
| Creator access | Participant cannot create a quiz | Pass |
| Creator access | Creator can update a quiz endpoint | Pass |
| Creator access | Participant cannot update a quiz endpoint | Pass |
| Participant access | Creator cannot submit a participant attempt | Pass |
| Results access | Participant can read own results but not another user's | Pass |

**Executed result:** `mvn test` completed with 13 tests, 0 failures, 0 errors, and 0 skipped. The tests ran under the available Java 26 runtime while compiling source with `--release 21`; the repository requires Java 21 for normal use.

`mvn clean test` was attempted twice but Maven's clean goal could not delete the pre-existing `target/test-classes` reparse-point directory. `mvn test` then compiled the changed source and executed the tests successfully. The clean command result is therefore not reported as passing.

## Manual and integration test plan

Use a disposable development database whose exported DDL has first been reconciled with the supplied diagram and repository queries. Do not use production data.

| ID | Role | Scenario | Expected result | Current status |
|---|---|---|---|---|
| AUTH-01 | All | Submit valid credentials | 200 response, safe user identity, session cookie | Pass for the three local demo accounts |
| AUTH-02 | All | Submit an invalid password | Login rejected; no authenticated session |
| AUTH-03 | All | Call a protected API without a session | HTTP 401 |
| AUTH-04 | All | Log out and reuse the old session | Session invalidated; protected API returns 401 |
| ADM-01 | Admin | List users and dashboard statistics | Data returned from verified schema |
| ADM-02 | Admin | Approve and reject pending quizzes | Status updated and visible in list |
| ADM-03 | Participant/Creator | Call admin actions directly | HTTP 403 |
| CRE-01 | Creator | Create a quiz with valid questions | Quiz and questions persist together |
| CRE-02 | Creator | Read a quiz owned by another creator | Not found; no quiz details disclosed |
| CRE-03 | Creator | Edit an owned quiz without attempts | Changes persist and status returns to `PENDING` |
| CRE-04 | Creator | Edit a quiz owned by another creator | Not found; no quiz details disclosed |
| CRE-05 | Creator | Edit a quiz that already has attempts | Save edits as a new pending quiz; retain the original quiz and attempt history |
| CRE-06 | Creator/Admin | Submit a new or edited quiz for review | Creator save leaves it `PENDING`; admin can approve or reject |
| CRE-07 | Creator | Delete an owned quiz | Hide it from quiz lists while retaining quiz and attempt rows for historical reports |
| CRE-08 | Creator | Archive a quiz | No separate archive endpoint is implemented |
| PAR-01 | Participant | List and open quizzes | Approved quizzes only; correct answers remain hidden |
| PAR-02 | Participant | Submit one answer per question | Attempt and answer rows persist; result is calculated |
| PAR-03 | Participant | Read another user's report | HTTP 403 |
| TIME-01 | Participant | Submit before the deadline | Server accepts the submission only while the attempt remains active and every question has an answer | Implemented; runtime verification pending |
| TIME-02 | Participant | Let the timer expire with some answers unanswered | Server finalizes the attempt at its stored deadline; saved answers are scored and unanswered questions receive zero | Implemented; runtime verification pending |
| TIME-03 | Participant | Close or refresh the quiz page during an attempt | Refresh resumes the active attempt and its remaining time; a scheduled server task finalizes expired attempts | Implemented; runtime verification pending |

The local MySQL credential was later supplied and accepted. The three seeded demo accounts signed in successfully. A creator submission first failed because live MySQL stores correctness in `question_options.is_correct`; the authoring fix now matches that schema. A rollback-only MySQL smoke check verified quiz/question/option inserts and confirmed no rows persisted. Participant attempt queries now use the supplied ER schema. The checked-in SQL remains a legacy layout. A desktop screenshot of the actual login page is in `docs/screenshots/quizcraft-login.jpg`. The responsive CSS received a source review at wide and narrow breakpoints; tablet and mobile browser interaction tests were not run. Timed-attempt lifecycle cases above still need runtime integration verification.
