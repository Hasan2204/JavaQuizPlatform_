# Database documentation

## Evidence and verification status

`QuizCraft_ER_Diagram.png` is the diagram supplied for this review. It depicts nine tables and the columns listed below. The image is preserved as supplied. It has not been confirmed against a live MySQL instance: the local server accepted TCP connections, but the configured account was rejected and no `DB_PASSWORD` environment variable was available. No SQL was run against the database.

The checked-in `database/schema.sql` also defines nine tables, but its column layout differs materially from the supplied diagram and from parts of the Java repository code. Treat this document as a transcription of the supplied diagram, not a verified schema export.

## Tables shown in the supplied ER diagram

| Table | Primary key | Important columns and foreign keys shown |
|---|---|---|
| `users` | `id` | `name`, unique `email`, `password_hash`, `salt`, `role`, `status`, `active`, `created_at`, `updated_at` |
| `quizzes` | `id` | `creator_id` → `users.id`, `title`, `description`, `category`, `duration_minutes`, `passing_percentage`, `status`, `rejection_reason`, timestamps |
| `questions` | `id` | `quiz_id` → `quizzes.id`, `question_text`, `marks`, `explanation`, `created_at` |
| `question_options` | `id` | `question_id` → `questions.id`, `option_text`, `is_correct`, `option_order`, `created_at` |
| `quiz_attempts` | `id` | `quiz_id` → `quizzes.id`, `participant_id` → `users.id`, start/end times, `time_taken_seconds`, `status`, score fields, `percentage`, `is_passed`, `created_at` |
| `attempt_answers` | `id` | `attempt_id` → `quiz_attempts.id`, `question_id` → `questions.id`, `selected_option_id` → `question_options.id`, `is_correct`, `marks_awarded` |
| `messages` | `id` | `sender_id` and `receiver_id` → `users.id`, `quiz_id` → `quizzes.id`, `parent_message_id` → `messages.id`, `subject`, `message_body`, `is_read`, `created_at` |
| `reminders` | `id` | `participant_id` → `users.id`, `quiz_id` → `quizzes.id`, `reminder_datetime`, `notes`, `is_dismissed`, `created_at` |
| `system_settings` | `setting_key` | `setting_value`, `description`, `updated_at` |

Types shown in the diagram include integer IDs, `varchar`, `text`, `timestamp`/`datetime`, `double`, and `tinyint`. Exact lengths, nullability, defaults, indexes, and delete rules cannot be read reliably from the image and are not inferred here.

## Relationships

- A user can create many quizzes; each quiz has a creator (`quizzes.creator_id`).
- A quiz contains many questions; each question belongs to one quiz (`questions.quiz_id`).
- A question has many options; each option belongs to one question (`question_options.question_id`).
- A participant can have many quiz attempts; each attempt refers to one participant and one quiz.
- An attempt can contain many answer rows. Each answer refers to an attempt, a question, and the selected option.
- A user can send and receive many messages. A message can have child replies through `parent_message_id`.
- A quiz can be associated with messages and reminders. A participant can have reminders for quizzes.
- `system_settings` is shown as a standalone key/value table.

## Differences from the checked-in SQL and Java

The current `database/schema.sql` uses a simpler legacy layout. Examples:

- It stores the answer key as `questions.correct_option`; the supplied diagram instead marks correct rows in `question_options.is_correct`.
- It stores attempt ownership in `quiz_attempts.user_id` and has no `start_time`, `end_time`, or `status` columns; the diagram uses `participant_id` and shows those fields.
- It stores `attempt_answers.selected_option` as an integer; the diagram shows a foreign key named `selected_option_id` and additional evaluation fields.
- It defines simpler `messages` and `reminders` columns than the diagram.
- `AttemptRepository` and `QuizRepository` contain queries for the legacy columns, so the Java code must be aligned before it can be claimed compatible with the supplied schema.

Do not run `database/schema.sql` or `database/seed.sql` against an existing database. `spring.sql.init.mode=never` remains configured. A data-free `SHOW CREATE TABLE` export is the next evidence needed to reconcile the diagram, SQL, and repositories.
