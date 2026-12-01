package com.quizcraft.repository;

import com.quizcraft.model.Models.CreateQuizRequest;
import com.quizcraft.model.Models.Question;
import com.quizcraft.model.Models.Quiz;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuizRepository {
    private static final String QUIZ_COLUMNS = "q.id,q.title,q.description,q.duration_minutes,q.status,q.creator_id,u.name," +
            "(SELECT COUNT(*) FROM questions z WHERE z.quiz_id=q.id)";

    private final JdbcTemplate db;

    public QuizRepository(JdbcTemplate db) {
        this.db = db;
    }

    public List<Quiz> all(String status) {
        String sql = "SELECT " + QUIZ_COLUMNS + " FROM quizzes q JOIN users u ON u.id=q.creator_id WHERE COALESCE(q.status,'')<>'DELETED'";
        if (status == null || status.isBlank()) {
            sql += " ORDER BY q.id DESC";
            return db.query(sql, this::mapQuiz);
        }
        sql += " AND q.status=? ORDER BY q.id DESC";
        return db.query(sql, this::mapQuiz, status);
    }

    public Quiz one(long id) {
        List<Quiz> found = db.query(
                "SELECT " + QUIZ_COLUMNS + " FROM quizzes q JOIN users u ON u.id=q.creator_id WHERE q.id=? AND COALESCE(q.status,'')<>'DELETED'",
                this::mapQuiz,
                id);
        return found.isEmpty() ? null : found.get(0);
    }

    public List<Question> questions(long quizId, boolean includeAnswers) {
        var questions = db.query(
                "SELECT id,quiz_id,question_text FROM questions WHERE quiz_id=? ORDER BY id",
                (row, index) -> new Question(row.getLong(1), row.getLong(2), row.getString(3), List.of(), -1),
                quizId);
        return questions.stream().map(question -> {
            var optionRows = db.query(
                    "SELECT option_text,is_correct FROM question_options WHERE question_id=? ORDER BY option_order,id",
                    (row, index) -> new OptionRow(row.getString(1), row.getBoolean(2)),
                    question.id());
            List<String> options = optionRows.stream().map(OptionRow::text).toList();
            int correctOption = -1;
            if (includeAnswers) {
                for (int index = 0; index < optionRows.size(); index++) {
                    if (optionRows.get(index).correct()) {
                        correctOption = index;
                        break;
                    }
                }
            }
            return new Question(question.id(), question.quizId(), question.questionText(), options, correctOption);
        }).toList();
    }

    public long create(long creatorId, String title, String description, int durationMinutes) {
        return insertAndReturnId(
                "INSERT INTO quizzes(title,description,duration_minutes,status,creator_id) VALUES(?,?,?,'PENDING',?)",
                title, description, durationMinutes, creatorId);
    }

    public void addQuestion(long quizId, String text, List<String> options, int correctOption) {
        long questionId = insertAndReturnId(
                "INSERT INTO questions(quiz_id,question_text) VALUES(?,?)",
                quizId, text);
        for (int index = 0; index < options.size(); index++) {
            db.update(
                    "INSERT INTO question_options(question_id,option_order,option_text,is_correct) VALUES(?,?,?,?)",
                    questionId, index + 1, options.get(index), index == correctOption);
        }
    }

    @Transactional
    public long createWithQuestions(long creatorId, CreateQuizRequest request) {
        long quizId = create(
                creatorId,
                request.title().trim(),
                request.description() == null ? "" : request.description().trim(),
                request.durationMinutes());
        insertQuestions(quizId, request);
        return quizId;
    }

    @Transactional
    public UpdateOutcome updateWithQuestions(long quizId, long creatorId, CreateQuizRequest request) {
        db.queryForObject("SELECT id FROM quizzes WHERE id=? FOR UPDATE", Long.class, quizId);
        if (hasAttempts(quizId)) {
            // Keep historical answers attached to their original question and option rows.
            long copyId = createWithQuestions(creatorId, request);
            return new UpdateOutcome(copyId, true);
        }
        db.update(
                "UPDATE quizzes SET title=?,description=?,duration_minutes=?,status='PENDING' WHERE id=?",
                request.title().trim(),
                request.description() == null ? "" : request.description().trim(),
                request.durationMinutes(),
                quizId);

        List<Long> questionIds = db.query(
                "SELECT id FROM questions WHERE quiz_id=?",
                (row, index) -> row.getLong(1),
                quizId);
        for (Long questionId : questionIds) {
            db.update("DELETE FROM question_options WHERE question_id=?", questionId);
        }
        db.update("DELETE FROM questions WHERE quiz_id=?", quizId);
        insertQuestions(quizId, request);
        return new UpdateOutcome(quizId, false);
    }

    public boolean hasAttempts(long quizId) {
        Integer count = db.queryForObject(
                "SELECT COUNT(*) FROM quiz_attempts WHERE quiz_id=?",
                Integer.class,
                quizId);
        return count != null && count > 0;
    }

    public void delete(long quizId) {
        db.update("UPDATE quizzes SET status='DELETED' WHERE id=?", quizId);
    }

    private void insertQuestions(long quizId, CreateQuizRequest request) {
        for (var question : request.questions()) {
            addQuestion(quizId, question.questionText().trim(), question.options(), question.correctOption());
        }
    }

    private Quiz mapQuiz(java.sql.ResultSet row, int index) throws java.sql.SQLException {
        return new Quiz(
                row.getLong(1), row.getString(2), row.getString(3), row.getInt(4), row.getString(5),
                row.getLong(6), row.getString(7), row.getInt(8));
    }

    private record OptionRow(String text, boolean correct) {}

    public record UpdateOutcome(long quizId, boolean createdCopy) {}

    public void status(long id, String status) {
        db.update("UPDATE quizzes SET status=? WHERE id=?", status, id);
    }

    public long count() {
        return db.queryForObject("SELECT COUNT(*) FROM quizzes", Long.class);
    }

    public long pending() {
        return db.queryForObject("SELECT COUNT(*) FROM quizzes WHERE status='PENDING'", Long.class);
    }

    private long insertAndReturnId(String sql, Object... values) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        db.update(connection -> {
            var statement = connection.prepareStatement(sql, new String[] {"id"});
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            return statement;
        }, keyHolder);
        return Objects.requireNonNull(keyHolder.getKey(), "The database did not return a generated ID").longValue();
    }
}
