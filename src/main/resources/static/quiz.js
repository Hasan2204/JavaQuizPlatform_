const quizId = new URLSearchParams(window.location.search).get("id");
const title = document.querySelector("#title");
const metadata = document.querySelector("#quiz-meta");
const progress = document.querySelector("#progress");
const questionHeading = document.querySelector("#question");
const optionsContainer = document.querySelector("#options");
const message = document.querySelector("#quiz-message");
const previousButton = document.querySelector("#prev");
const nextButton = document.querySelector("#next");
let questions = [];
let selected = [];
let currentIndex = 0;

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
      selected[currentIndex] = optionIndex;
      renderQuestion();
    });
    optionsContainer.append(button);
  });
  previousButton.disabled = currentIndex === 0;
  nextButton.textContent = currentIndex === questions.length - 1 ? "Submit quiz" : "Next";
}

async function finishQuiz() {
  if (selected.some((answer) => answer === undefined)) {
    message.textContent = "Choose an answer for every question before submitting.";
    return;
  }
  nextButton.disabled = true;
  message.textContent = "Submitting your answers…";
  try {
    const result = await api("/api/attempts", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ quizId: Number(quizId), answers: selected }),
    });
    document.querySelector(".quizCard").innerHTML = `
      <h2>Quiz submitted</h2>
      <p>Your result: <strong>${Number(result.score)} / ${Number(result.totalQuestions)}</strong></p>
      <p>${Number(result.percentage)}%</p>
      <a class="button-link" href="/dashboard.html">Return to dashboard</a>`;
  } catch (error) {
    message.textContent = error.message;
    nextButton.disabled = false;
  }
}

previousButton.addEventListener("click", () => {
  if (currentIndex > 0) {
    currentIndex -= 1;
    renderQuestion();
  }
});

nextButton.addEventListener("click", async () => {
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
  await finishQuiz();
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
    selected = Array(questions.length).fill(undefined);
    renderQuestion();
  } catch (error) {
    document.querySelector(".quizCard").innerHTML = `<h2>Quiz unavailable</h2><p></p><a class="button-link" href="/dashboard.html">Return to dashboard</a>`;
    document.querySelector(".quizCard p").textContent = error.message;
  }
}

init();
