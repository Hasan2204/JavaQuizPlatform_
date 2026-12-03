package com.quizcraft.controller;

import com.quizcraft.config.ApiSessionInterceptor;
import com.quizcraft.model.Models.CreateQuizRequest;
import com.quizcraft.model.Models.AnswerUpdate;
import com.quizcraft.model.Models.FinishAttemptRequest;
import com.quizcraft.model.Models.LoginRequest;
import com.quizcraft.model.Models.LoginResponse;
import com.quizcraft.model.Models.Question;
import com.quizcraft.model.Models.Result;
import com.quizcraft.model.Models.User;
import com.quizcraft.repository.AttemptRepository;
import com.quizcraft.repository.QuizRepository;
import com.quizcraft.repository.UserRepository;
import com.quizcraft.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final AuthService auth;
    private final UserRepository users;
    private final QuizRepository quizzes;
    private final AttemptRepository attempts;

    public ApiController(AuthService auth, UserRepository users, QuizRepository quizzes, AttemptRepository attempts) {
        this.auth = auth;
        this.users = users;
        this.quizzes = quizzes;
        this.attempts = attempts;
    }

    @PostMapping("/auth/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        LoginResponse result = auth.login(request.email(), request.password());
        if (result.success()) {
            if (servletRequest.getSession(false) == null) {
                servletRequest.getSession(true);
            } else {
                servletRequest.changeSessionId();
            }
            servletRequest.getSession().setAttribute(ApiSessionInterceptor.USER_SESSION_ATTRIBUTE, result.user());
        }
        return result;
    }

    @GetMapping("/auth/me")
    public User currentUser(HttpSession session) {
        return (User) session.getAttribute(ApiSessionInterceptor.USER_SESSION_ATTRIBUTE);
    }

    @PostMapping("/auth/logout")
    public Map<String, Boolean> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return Map.of("success", true);
    }

    @GetMapping("/users")
    public List<User> users() {
        return users.all();
    }

    @GetMapping("/quizzes")
    public List<com.quizcraft.model.Models.Quiz> quizzes(
            @RequestParam(required = false) String status,
            HttpSession session) {
        User user = sessionUser(session);
        String visibleStatus = "PARTICIPANT".equals(user.role()) ? "APPROVED" : status;
        var visibleQuizzes = quizzes.all(visibleStatus);
        return "CREATOR".equals(user.role())
                ? visibleQuizzes.stream().filter(quiz -> quiz.creatorId() == user.id()).toList()
                : visibleQuizzes;
    }

    @GetMapping("/quizzes/{id}")
    public com.quizcraft.model.Models.Quiz quiz(@PathVariable long id, HttpSession session) {
        var quiz = quizzes.one(id);
        User viewer = sessionUser(session);
        boolean hiddenFromParticipant = "PARTICIPANT".equals(viewer.role()) && !"APPROVED".equals(quiz == null ? null : quiz.status());
        boolean ownedByAnotherCreator = "CREATOR".equals(viewer.role()) && (quiz == null || quiz.creatorId() != viewer.id());
        if (quiz == null || hiddenFromParticipant || ownedByAnotherCreator) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found");
        }
        return quiz;
    }

    @GetMapping("/quizzes/{id}/questions")
    public List<Question> questions(@PathVariable long id, HttpSession session) {
        var visibleQuiz = quiz(id, session);
        User viewer = sessionUser(session);
        boolean includeAnswers = "CREATOR".equals(viewer.role()) && visibleQuiz.creatorId() == viewer.id();
        return quizzes.questions(id, includeAnswers);
    }

    @GetMapping("/quizzes/{id}/questions/admin")
    public List<Question> adminQuestions(@PathVariable long id) {
        requireQuiz(id);
        return quizzes.questions(id, true);
    }

    @PostMapping("/quizzes")
    public Map<String, Object> create(@Valid @RequestBody CreateQuizRequest request, HttpSession session) {
        validateCorrectOptions(request);
        long creatorId = sessionUser(session).id();
        long id = quizzes.createWithQuestions(creatorId, request);
        return Map.of("success", true, "quizId", id, "status", "PENDING");
    }

    @PutMapping("/quizzes/{id}")
    public Map<String, Object> update(
            @PathVariable long id,
            @Valid @RequestBody CreateQuizRequest request,
            HttpSession session) {
        User creator = sessionUser(session);
        if (!"CREATOR".equals(creator.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Creator role required");
        }
        var existing = quizzes.one(id);
        if (existing == null || existing.creatorId() != creator.id()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found");
        }
        validateCorrectOptions(request);
        var outcome = quizzes.updateWithQuestions(id, creator.id(), request);
        return Map.of("success", true, "quizId", outcome.quizId(), "status", "PENDING", "createdCopy", outcome.createdCopy());
    }

    @DeleteMapping("/quizzes/{id}")
    public Map<String, Boolean> delete(@PathVariable long id, HttpSession session) {
        User creator = sessionUser(session);
        var existing = quizzes.one(id);
        if (!"CREATOR".equals(creator.role()) || existing == null || existing.creatorId() != creator.id()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found");
        }
        quizzes.delete(id);
        return Map.of("success", true);
    }

    @PutMapping("/quizzes/{id}/status")
    public Map<String, Boolean> status(@PathVariable long id, @RequestBody Map<String, String> body) {
        String status = body.get("status");
        if (!"APPROVED".equals(status) && !"REJECTED".equals(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status must be APPROVED or REJECTED");
        }
        requireQuiz(id);
        quizzes.status(id, status);
        return Map.of("success", true);
    }

    @PostMapping("/quizzes/{quizId}/attempts")
    public com.quizcraft.model.Models.AttemptSession startAttempt(@PathVariable long quizId, HttpSession session) {
        var quiz = requireQuiz(quizId);
        if (!"APPROVED".equals(quiz.status())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found");
        return attempts.start(sessionUser(session).id(), quizId, quiz.durationMinutes());
    }

    @GetMapping("/attempts/{attemptId}")
    public com.quizcraft.model.Models.AttemptSession attempt(@PathVariable long attemptId, HttpSession session) {
        return attempts.session(attemptId, sessionUser(session).id());
    }

    @PutMapping("/attempts/{attemptId}/answers")
    public Map<String, Boolean> saveAttemptAnswer(
            @PathVariable long attemptId,
            @Valid @RequestBody AnswerUpdate request,
            HttpSession session) {
        attempts.saveAnswer(sessionUser(session).id(), attemptId, request.questionIndex(), request.selectedOptionIndex());
        return Map.of("success", true);
    }

    @PostMapping("/attempts/{attemptId}/submit")
    public Result finishAttempt(
            @PathVariable long attemptId,
            @Valid @RequestBody FinishAttemptRequest request,
            HttpSession session) {
        return attempts.finish(sessionUser(session).id(), attemptId, request.answers());
    }

    @GetMapping("/attempts/user/{id}")
    public List<Result> results(@PathVariable long id) {
        return attempts.byUser(id);
    }

    @GetMapping("/admin/stats")
    public Map<String, Long> stats() {
        return Map.of("users", users.count(), "quizzes", quizzes.count(), "pending", quizzes.pending(), "attempts", attempts.count());
    }

    private User sessionUser(HttpSession session) {
        return (User) session.getAttribute(ApiSessionInterceptor.USER_SESSION_ATTRIBUTE);
    }

    private void validateCorrectOptions(CreateQuizRequest request) {
        for (var question : request.questions()) {
            if (question.correctOption() >= question.options().size()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Correct option is outside the option list");
            }
        }
    }

    private com.quizcraft.model.Models.Quiz requireQuiz(long id) {
        var quiz = quizzes.one(id);
        if (quiz == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found");
        }
        return quiz;
    }
}
