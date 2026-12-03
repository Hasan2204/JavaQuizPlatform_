package com.quizcraft.repository;

import com.quizcraft.model.Models.AttemptSession;
import com.quizcraft.model.Models.Result;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class AttemptRepository {
    private final JdbcTemplate db;

    public AttemptRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Transactional
    public AttemptSession start(long participantId, long quizId, int durationMinutes) {
        db.queryForObject("SELECT id FROM quizzes WHERE id=? FOR UPDATE", Long.class, quizId);
        List<Long> active = db.query(
                "SELECT id FROM quiz_attempts WHERE participant_id=? AND quiz_id=? AND status='IN_PROGRESS' ORDER BY id DESC LIMIT 1",
                (row, index) -> row.getLong(1), participantId, quizId);
        if (!active.isEmpty()) {
            long activeId = active.get(0);
            AttemptRow row = lockAttempt(activeId, participantId);
            if (row.deadline().toInstant().toEpochMilli() <= System.currentTimeMillis()) {
                complete(activeId, row, true);
            }
            return buildSession(activeId, participantId);
        }

        Timestamp started = Timestamp.from(Instant.now());
        Timestamp deadline = Timestamp.from(started.toInstant().plusSeconds(durationMinutes * 60L));
        long attemptId = insertAndReturnId(
                "INSERT INTO quiz_attempts(quiz_id,participant_id,start_time,end_time,time_taken_seconds,status,total_score,max_score,percentage,is_passed) " +
                        "VALUES(?,?,?,?,0,'IN_PROGRESS',0,0,0,FALSE)",
                quizId, participantId, started, deadline);
        return buildSession(attemptId, participantId);
    }

    @Transactional
    public AttemptSession session(long attemptId, long participantId) {
        AttemptRow row = lockAttempt(attemptId, participantId);
        if ("IN_PROGRESS".equals(row.status()) && row.deadline().toInstant().toEpochMilli() <= System.currentTimeMillis()) {
            complete(attemptId, row, true);
        }
        return buildSession(attemptId, participantId);
    }

    private AttemptSession buildSession(long attemptId, long participantId) {
        AttemptRow row = readAttempt(attemptId, participantId);
        if (!"IN_PROGRESS".equals(row.status())) {
            return new AttemptSession(attemptId, row.deadline().getTime(), 0, row.status(), Map.of(), result(attemptId));
        }
        List<Long> questionIds = questionIds(row.quizId());
        Map<Long, Integer> questionIndex = new LinkedHashMap<>();
        for (int index = 0; index < questionIds.size(); index++) questionIndex.put(questionIds.get(index), index);
        Map<Integer, Integer> answers = new LinkedHashMap<>();
        List<SavedSelection> saved = db.query("SELECT question_id,selected_option_id FROM attempt_answers WHERE attempt_id=?",
                (rs, index) -> new SavedSelection(rs.getLong(1), rs.getLong(2)), attemptId);
        for (SavedSelection selection : saved) {
            Integer index = questionIndex.get(selection.questionId());
            if (index == null) continue;
            List<Long> options = optionIds(selection.questionId());
            int optionIndex = options.indexOf(selection.optionId());
            if (optionIndex >= 0) answers.put(index, optionIndex);
        }
        long remaining = Math.max(0, (row.deadline().getTime() - System.currentTimeMillis() + 999) / 1000);
        return new AttemptSession(attemptId, row.deadline().getTime(), remaining, row.status(), answers, null);
    }

    @Transactional
    public void saveAnswer(long participantId, long attemptId, int questionIndex, int selectedOptionIndex) {
        AttemptRow row = lockAttempt(attemptId, participantId);
        if (!"IN_PROGRESS".equals(row.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This attempt has already ended");
        if (row.deadline().toInstant().toEpochMilli() <= System.currentTimeMillis()) {
            complete(attemptId, row, true);
            throw new ResponseStatusException(HttpStatus.GONE, "Time is up. Your saved answers were submitted.");
        }
        List<Long> questions = questionIds(row.quizId());
        if (questionIndex < 0 || questionIndex >= questions.size()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question index is invalid");
        long questionId = questions.get(questionIndex);
        List<Long> options = optionIds(questionId);
        if (selectedOptionIndex < 0 || selectedOptionIndex >= options.size()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected option is invalid");
        storeAnswer(attemptId, questionId, options.get(selectedOptionIndex));
    }

    @Transactional
    public Result finish(long participantId, long attemptId, List<Integer> selectedOptionIndexes) {
        AttemptRow row = lockAttempt(attemptId, participantId);
        if (!"IN_PROGRESS".equals(row.status())) return result(attemptId);
        boolean expired = row.deadline().toInstant().toEpochMilli() <= System.currentTimeMillis();
        List<Long> questions = questionIds(row.quizId());
        if (selectedOptionIndexes.size() != questions.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Answer list does not match this quiz");
        }
        for (int index = 0; index < selectedOptionIndexes.size(); index++) {
            Integer selected = selectedOptionIndexes.get(index);
            if (selected == null || selected < -1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Answer selection is invalid");
            if (selected == -1) continue;
            List<Long> options = optionIds(questions.get(index));
            if (selected >= options.size()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected option is invalid");
            storeAnswer(attemptId, questions.get(index), options.get(selected));
        }
        if (!expired && db.queryForObject("SELECT COUNT(*) FROM attempt_answers WHERE attempt_id=?", Integer.class, attemptId) < questions.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Answer every question before submitting");
        }
        return complete(attemptId, row, expired);
    }

    @Transactional
    public void finishExpiredAttempts() {
        List<Long> expired = db.query(
                "SELECT id FROM quiz_attempts WHERE status='IN_PROGRESS' AND end_time<=?",
                (row, index) -> row.getLong(1), Timestamp.from(Instant.now()));
        for (Long id : expired) {
            List<Long> owners = db.query("SELECT participant_id FROM quiz_attempts WHERE id=?", (row, index) -> row.getLong(1), id);
            if (owners.isEmpty()) continue;
            try {
                AttemptRow row = lockAttempt(id, owners.get(0));
                if ("IN_PROGRESS".equals(row.status()) && row.deadline().getTime() <= System.currentTimeMillis()) complete(id, row, true);
            } catch (ResponseStatusException ignored) {
                // Another request may have completed or removed this attempt first.
            }
        }
    }

    private Result complete(long attemptId, AttemptRow attempt, boolean timedOut) {
        List<Long> questions = questionIds(attempt.quizId());
        int totalScore = 0;
        int maxScore = 0;
        int correctCount = 0;
        for (Long questionId : questions) {
            int marks = db.queryForObject("SELECT marks FROM questions WHERE id=?", Integer.class, questionId);
            maxScore += marks;
            List<AnswerRow> saved = db.query(
                    "SELECT aa.selected_option_id,qo.is_correct FROM attempt_answers aa " +
                            "JOIN question_options qo ON qo.id=aa.selected_option_id AND qo.question_id=aa.question_id " +
                            "WHERE aa.attempt_id=? AND aa.question_id=?",
                    (rs, index) -> new AnswerRow(rs.getLong(1), rs.getBoolean(2)), attemptId, questionId);
            if (saved.isEmpty()) continue;
            boolean correct = saved.get(0).correct();
            int awarded = correct ? marks : 0;
            db.update("UPDATE attempt_answers SET is_correct=?,marks_awarded=? WHERE attempt_id=? AND question_id=?",
                    correct, awarded, attemptId, questionId);
            if (correct) { totalScore += awarded; correctCount++; }
        }
        int percentage = maxScore == 0 ? 0 : Math.round(totalScore * 100f / maxScore);
        Double passing = db.queryForObject("SELECT passing_percentage FROM quizzes WHERE id=?", Double.class, attempt.quizId());
        long elapsed = Math.max(0, (System.currentTimeMillis() - attempt.started().getTime()) / 1000);
        long limit = Math.max(0, (attempt.deadline().getTime() - attempt.started().getTime()) / 1000);
        db.update("UPDATE quiz_attempts SET end_time=?,time_taken_seconds=?,status=?,total_score=?,max_score=?,percentage=?,is_passed=? WHERE id=? AND status='IN_PROGRESS'",
                Timestamp.from(Instant.now()), Math.min(elapsed, limit), timedOut ? "TIMED_OUT" : "COMPLETED",
                totalScore, maxScore, percentage, percentage >= (passing == null ? 0 : passing), attemptId);
        String title = db.queryForObject("SELECT title FROM quizzes WHERE id=?", String.class, attempt.quizId());
        return new Result(attemptId, title, questions.size(), correctCount, totalScore, percentage);
    }

    private void storeAnswer(long attemptId, long questionId, long optionId) {
        int count = db.update("UPDATE attempt_answers SET selected_option_id=?,is_correct=FALSE,marks_awarded=0 WHERE attempt_id=? AND question_id=?",
                optionId, attemptId, questionId);
        if (count == 0) db.update("INSERT INTO attempt_answers(attempt_id,question_id,selected_option_id,is_correct,marks_awarded) VALUES(?,?,?,FALSE,0)",
                attemptId, questionId, optionId);
    }

    private AttemptRow lockAttempt(long attemptId, long participantId) {
        List<AttemptRow> rows = db.query(
                "SELECT id,quiz_id,participant_id,start_time,end_time,status FROM quiz_attempts WHERE id=? AND participant_id=? FOR UPDATE",
                (rs, index) -> new AttemptRow(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getTimestamp(4), rs.getTimestamp(5), rs.getString(6)),
                attemptId, participantId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found");
        return rows.get(0);
    }

    private AttemptRow readAttempt(long attemptId, long participantId) {
        List<AttemptRow> rows = db.query(
                "SELECT id,quiz_id,participant_id,start_time,end_time,status FROM quiz_attempts WHERE id=? AND participant_id=?",
                (rs, index) -> new AttemptRow(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getTimestamp(4), rs.getTimestamp(5), rs.getString(6)),
                attemptId, participantId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found");
        return rows.get(0);
    }

    private List<Long> questionIds(long quizId) {
        return db.query("SELECT id FROM questions WHERE quiz_id=? ORDER BY id", (row, index) -> row.getLong(1), quizId);
    }

    private List<Long> optionIds(long questionId) {
        return db.query("SELECT id FROM question_options WHERE question_id=? ORDER BY option_order,id", (row, index) -> row.getLong(1), questionId);
    }

    private Result result(long attemptId) {
        List<Result> results = db.query(
                "SELECT q.title,(SELECT COUNT(*) FROM questions x WHERE x.quiz_id=a.quiz_id)," +
                        "(SELECT COUNT(*) FROM attempt_answers aa WHERE aa.attempt_id=a.id AND aa.is_correct=TRUE)," +
                        "a.total_score,a.percentage FROM quiz_attempts a JOIN quizzes q ON q.id=a.quiz_id WHERE a.id=?",
                (row, index) -> new Result(attemptId, row.getString(1), row.getInt(2), row.getInt(3), row.getInt(4), (int)Math.round(row.getDouble(5))), attemptId);
        if (results.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found");
        return results.get(0);
    }

    public List<Result> byUser(long participantId) {
        return db.query(
                "SELECT a.id,q.title,(SELECT COUNT(*) FROM questions x WHERE x.quiz_id=a.quiz_id)," +
                        "(SELECT COUNT(*) FROM attempt_answers aa WHERE aa.attempt_id=a.id AND aa.is_correct=TRUE)," +
                        "a.total_score,a.percentage " +
                        "FROM quiz_attempts a JOIN quizzes q ON q.id=a.quiz_id " +
                        "WHERE a.participant_id=? AND a.status IN ('COMPLETED','TIMED_OUT') ORDER BY a.id DESC",
                (row, index) -> new Result(row.getLong(1), row.getString(2), row.getInt(3), row.getInt(4), row.getInt(5), (int)Math.round(row.getDouble(6))),
                participantId);
    }

    public long count() {
        return db.queryForObject("SELECT COUNT(*) FROM quiz_attempts WHERE status IN ('COMPLETED','TIMED_OUT')", Long.class);
    }

    private long insertAndReturnId(String sql, Object... values) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        db.update(connection -> {
            var statement = connection.prepareStatement(sql, new String[] {"id"});
            for (int index = 0; index < values.length; index++) statement.setObject(index + 1, values[index]);
            return statement;
        }, keyHolder);
        return Objects.requireNonNull(keyHolder.getKey(), "The database did not return a generated ID").longValue();
    }

    private record AttemptRow(long id, long quizId, long participantId, Timestamp started, Timestamp deadline, String status) {}
    private record AnswerRow(long optionId, boolean correct) {}
    private record SavedSelection(long questionId, long optionId) {}
}
