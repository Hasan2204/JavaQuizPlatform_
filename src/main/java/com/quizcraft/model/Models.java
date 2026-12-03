package com.quizcraft.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public final class Models {
    private Models() {}

    public record User(long id, String name, String email, String role) {}

    public record LoginRequest(
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(max = 200) String password) {}

    public record LoginResponse(boolean success, String message, User user) {}

    public record Quiz(
            long id,
            String title,
            String description,
            int durationMinutes,
            String status,
            long creatorId,
            String creatorName,
            int questionCount) {}

    public record Question(long id, long quizId, String questionText, List<String> options, int correctOption) {}

    public record Result(
            long attemptId,
            String quizTitle,
            int totalQuestions,
            int correctAnswers,
            int score,
            int percentage) {}

    public record AttemptSession(
            long attemptId,
            long deadlineEpochMillis,
            long remainingSeconds,
            String status,
            Map<Integer, Integer> answers,
            Result result) {}

    public record AnswerUpdate(
            @Min(0) int questionIndex,
            @Min(0) int selectedOptionIndex) {}

    public record FinishAttemptRequest(@NotNull List<Integer> answers) {}

    public record Message(long id, long senderId, String senderName, long receiverId, String receiverName, String text, String createdAt) {}

    public record QuestionInput(
            @NotBlank @Size(max = 2000) String questionText,
            @NotEmpty @Size(min = 2, max = 6) List<@NotBlank @Size(max = 500) String> options,
            @Min(0) int correctOption) {}

    public record CreateQuizRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 2000) String description,
            @Min(1) @Max(240) int durationMinutes,
            @NotEmpty List<@Valid QuestionInput> questions) {}

    public record SubmitAttemptRequest(@NotNull Long quizId, @NotNull List<@NotNull Integer> answers) {}
}
