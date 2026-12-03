const quizId = new URLSearchParams(window.location.search).get("id");
const title = document.querySelector("#title");
const metadata = document.querySelector("#quiz-meta");
const timer = document.querySelector("#quiz-timer");
const progress = document.querySelector("#progress");
const questionHeading = document.querySelector("#question");
const optionsContainer = document.querySelector("#options");
const message = document.querySelector("#quiz-message");
const previousButton = document.querySelector("#prev");
const nextButton = document.querySelector("#next");
let questions = [];
let selected = [];
let currentIndex = 0;
let attemptId = null;
let deadline = 0;
let timerInterval = null;
let saveQueue = Promise.resolve();
let finishing = false;
let retryPending = false;

async function api(url, options = {}) {
  const response = await fetch(url, { credentials: "same-origin", ...options });
  const payload = await response.json().catch(() => ({}));
  if (response.status === 401) {
    window.location.replace("/");
    throw new Error("Sign in before taking a quiz.");
  }
  if (!response.ok) throw new Error(payload.message || payload.error || "The request could not be completed.");
  return payload;
}

function attemptKey() {
  return `quizcraft.attempt.${quizId}`;
}

function renderQuestion() {
  const question = questions[currentIndex];
  progress.textContent = `Question ${currentIndex + 1} of ${questions.length}`;
  questionHeading.textContent = question.questionText;
  optionsContainer.replaceChildren();
  question.options.forEach((option, optionIndex) => {
    const button = document.createElement("button");
    button.type = "button";
    button.className = `option${selected[currentIndex] === optionIndex ? " selected" : ""}`;
    button.setAttribute("aria-pressed", String(selected[currentIndex] === optionIndex));
    button.textContent = `${String.fromCharCode(65 + optionIndex)}. ${option}`;
    button.addEventListener("click", () => {
      if (finishing || Date.now() >= deadline) return;
      const questionIndex = currentIndex;
      selected[questionIndex] = optionIndex;
      message.textContent = "Saving answer…";
      renderQuestion();
      saveQueue = saveQueue.catch(() => {}).then(() => api(`/api/attempts/${attemptId}/answers`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ questionIndex, selectedOptionIndex: optionIndex }),
      })).then(() => {
        if (!finishing) message.textContent = "Answer saved.";
      }).catch((error) => {
        if (!finishing) message.textContent = `${error.message} Your final submission will retry this answer.`;
      });
    });
    optionsContainer.append(button);
  });
  previousButton.disabled = currentIndex === 0 || finishing;
  nextButton.disabled = finishing;
  nextButton.textContent = currentIndex === questions.length - 1 ? "Submit quiz" : "Next";
}

function showResult(result, timedOut = false) {
  finishing = true;
  if (timerInterval) window.clearInterval(timerInterval);
  timer.textContent = timedOut ? "Time is up · submitted" : "Quiz submitted";
  timer.classList.toggle("warning", timedOut);
  sessionStorage.removeItem(attemptKey());
  document.querySelector(".quizCard").innerHTML = `
    <h2>${timedOut ? "Time is up. Your answers were submitted." : "Quiz submitted"}</h2>
    <p>Your result: <strong>${Number(result.score)} points</strong></p>
    <p>${Number(result.correctAnswers)} of ${Number(result.totalQuestions)} correct · ${Number(result.percentage)}%</p>
    <a class="button-link" href="/dashboard.html">Return to dashboard</a>`;
}

async function finishQuiz(automatic = false) {
  if (finishing) return;
  if (automatic && retryPending) return;
  if (!automatic && selected.some((answer) => answer === undefined)) {
    message.textContent = "Choose an answer for every question before submitting.";
    return;
  }
  finishing = true;
  nextButton.disabled = true;
  previousButton.disabled = true;
  message.textContent = automatic ? "Time is up. Submitting your saved answers…" : "Submitting your answers…";
  try {
    const result = await api(`/api/attempts/${attemptId}/submit`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ answers: selected.map((answer) => answer === undefined ? -1 : answer) }),
    });
    showResult(result, automatic || Date.now() >= deadline);
  } catch (error) {
    finishing = false;
    nextButton.disabled = false;
    previousButton.disabled = currentIndex === 0;
    message.textContent = automatic ? "Submission could not reach the server. Retrying…" : error.message;
    if (automatic) {
      retryPending = true;
      window.setTimeout(() => { retryPending = false; finishQuiz(true); }, 1500);
    }
  }
}

function updateTimer() {
  const remaining = Math.max(0, Math.ceil((deadline - Date.now()) / 1000));
  const minutes = Math.floor(remaining / 60).toString().padStart(2, "0");
  const seconds = (remaining % 60).toString().padStart(2, "0");
  timer.textContent = `Time remaining: ${minutes}:${seconds}`;
  timer.classList.toggle("warning", remaining <= 60);
  if (remaining <= 0) finishQuiz(true);
}

previousButton.addEventListener("click", () => {
  if (currentIndex > 0 && !finishing) {
    currentIndex -= 1;
    renderQuestion();
  }
});

nextButton.addEventListener("click", async () => {
  if (finishing) return;
  if (selected[currentIndex] === undefined) {
    message.textContent = "Choose an answer before continuing.";
    return;
  }
  message.textContent = "";
  if (currentIndex < questions.length - 1) {
    currentIndex += 1;
    renderQuestion();
    return;
  }
  await finishQuiz(false);
});

async function init() {
  if (!quizId || !/^\d+$/.test(quizId)) {
    window.location.replace("/dashboard.html");
    return;
  }
  try {
    await api("/api/auth/me");
    const quiz = await api(`/api/quizzes/${encodeURIComponent(quizId)}`);
    questions = await api(`/api/quizzes/${encodeURIComponent(quizId)}/questions`);
    if (!questions.length) throw new Error("This quiz has no questions yet.");
    title.textContent = quiz.title;
    metadata.textContent = `${quiz.durationMinutes} minutes · ${questions.length} questions`;

    let attempt = null;
    const savedAttemptId = sessionStorage.getItem(attemptKey());
    if (savedAttemptId) {
      try { attempt = await api(`/api/attempts/${encodeURIComponent(savedAttemptId)}`); }
      catch { sessionStorage.removeItem(attemptKey()); }
    }
    if (!attempt) {
      attempt = await api(`/api/quizzes/${encodeURIComponent(quizId)}/attempts`, { method: "POST" });
    }
    if (attempt.status !== "IN_PROGRESS") {
      showResult(attempt.result, attempt.status === "TIMED_OUT");
      return;
    }
    attemptId = attempt.attemptId;
    sessionStorage.setItem(attemptKey(), String(attemptId));
    deadline = attempt.deadlineEpochMillis;
    selected = Array(questions.length).fill(undefined);
    for (const [index, option] of Object.entries(attempt.answers || {})) selected[Number(index)] = Number(option);
    renderQuestion();
    updateTimer();
    timerInterval = window.setInterval(updateTimer, 250);
  } catch (error) {
    document.querySelector(".quizCard").innerHTML = `<h2>Quiz unavailable</h2><p></p><a class="button-link" href="/dashboard.html">Return to dashboard</a>`;
    document.querySelector(".quizCard p").textContent = error.message;
  }
}

init();
