package com.quizcraft.repository;

import com.quizcraft.model.Models.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AttemptRepository {
    private final JdbcTemplate db;

    public AttemptRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Transactional
    public Result submit(long participantId, long quizId, List<Integer> selectedOptionIndexes) {
        db.queryForObject("SELECT id FROM quizzes WHERE id=? FOR UPDATE", Long.class, quizId);
        var questions = db.query(
                "SELECT id,marks FROM questions WHERE quiz_id=? ORDER BY id",
                (row, index) -> new QuestionMark(row.getLong(1), row.getInt(2)),
                quizId);
        if (questions.isEmpty() || questions.size() != selectedOptionIndexes.size()) {
            throw new IllegalArgumentException("Answer count must match quiz question count");
        }

        List<ScoredAnswer> scoredAnswers = new ArrayList<>();
        int totalScore = 0;
        int maxScore = 0;
        for (int index = 0; index < questions.size(); index++) {
            QuestionMark question = questions.get(index);
            List<StoredOption> options = db.query(
                    "SELECT id,is_correct FROM question_options WHERE question_id=? ORDER BY option_order,id",
                    (row, optionIndex) -> new StoredOption(row.getLong(1), row.getBoolean(2)),
                    question.id());
            int selectedIndex = selectedOptionIndexes.get(index);
            if (selectedIndex < 0 || selectedIndex >= options.size()) {
                throw new IllegalArgumentException("Selected option is outside the option list");
            }
            StoredOption selected = options.get(selectedIndex);
            int marksAwarded = selected.correct() ? question.marks() : 0;
            totalScore += marksAwarded;
            maxScore += question.marks();
            scoredAnswers.add(new ScoredAnswer(question.id(), selected.id(), selected.correct(), marksAwarded));
        }

        int percentage = maxScore == 0 ? 0 : Math.round(totalScore * 100f / maxScore);
        Double passingPercentage = db.queryForObject(
                "SELECT passing_percentage FROM quizzes WHERE id=?",
                Double.class,
                quizId);
        boolean passed = percentage >= (passingPercentage == null ? 0 : passingPercentage);

        long attemptId = insertAndReturnId(
                "INSERT INTO quiz_attempts(quiz_id,participant_id,start_time,end_time,time_taken_seconds,status,total_score,max_score,percentage,is_passed) " +
                        "VALUES(?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,0,'COMPLETED',?,?,?,?)",
                quizId, participantId, totalScore, maxScore, percentage, passed);
        for (ScoredAnswer answer : scoredAnswers) {
            db.update(
                    "INSERT INTO attempt_answers(attempt_id,question_id,selected_option_id,is_correct,marks_awarded) VALUES(?,?,?,?,?)",
                    attemptId, answer.questionId(), answer.optionId(), answer.correct(), answer.marksAwarded());
        }

        String title = db.queryForObject("SELECT title FROM quizzes WHERE id=?", String.class, quizId);
        int correctCount = (int) scoredAnswers.stream().filter(ScoredAnswer::correct).count();
        return new Result(attemptId, title, questions.size(), correctCount, totalScore, percentage);
    }

    public List<Result> byUser(long participantId) {
        return db.query(
                "SELECT a.id,q.title,(SELECT COUNT(*) FROM questions x WHERE x.quiz_id=a.quiz_id)," +
                        "(SELECT COUNT(*) FROM attempt_answers aa WHERE aa.attempt_id=a.id AND aa.is_correct=1)," +
                        "a.total_score,a.percentage " +
                        "FROM quiz_attempts a JOIN quizzes q ON q.id=a.quiz_id " +
                        "WHERE a.participant_id=? ORDER BY a.id DESC",
                (row, index) -> new Result(
                        row.getLong(1), row.getString(2), row.getInt(3), row.getInt(4),
                        row.getInt(5), (int) Math.round(row.getDouble(6))),
                participantId);
    }

    public long count() {
        return db.queryForObject("SELECT COUNT(*) FROM quiz_attempts", Long.class);
    }

    private record QuestionMark(long id, int marks) {}
    private record StoredOption(long id, boolean correct) {}
    private record ScoredAnswer(long questionId, long optionId, boolean correct, int marksAwarded) {}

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
