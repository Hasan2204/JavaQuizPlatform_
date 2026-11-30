const content = document.querySelector("#content");
const hello = document.querySelector("#hello");
const roleBadge = document.querySelector("#role");
const pageDescription = document.querySelector("#page-description");
const usersNav = document.querySelector("#users-nav");
const resultsNav = document.querySelector("#results-nav");
let currentUser;

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (character) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;",
  })[character]);
}

async function api(url, options = {}) {
  const response = await fetch(url, { credentials: "same-origin", ...options });
  const payload = await response.json().catch(() => ({}));
  if (response.status === 401) {
    window.location.replace("/");
    throw new Error("Your session has ended. Sign in again.");
  }
  if (!response.ok) throw new Error(payload.message || payload.error || "The request could not be completed.");
  return payload;
}

function showError(error) {
  content.innerHTML = `<section class="panel error-panel"><h2>Something went wrong</h2><p>${escapeHtml(error.message)}</p><button type="button" data-retry>Try again</button></section>`;
  content.querySelector("[data-retry]").addEventListener("click", () => page("home"));
}

async function page(name) {
  content.innerHTML = '<p class="loading">Loading…</p>';
  try {
    if (name === "home") {
      pageDescription.textContent = "Your QuizCraft activity and tools.";
      if (currentUser.role === "ADMIN") {
        const stats = await api("/api/admin/stats");
        content.innerHTML = `
          <section class="stats" aria-label="Platform statistics">
            <div class="stat">Users<strong>${Number(stats.users)}</strong></div>
            <div class="stat">Quizzes<strong>${Number(stats.quizzes)}</strong></div>
            <div class="stat">Pending review<strong>${Number(stats.pending)}</strong></div>
            <div class="stat">Attempts<strong>${Number(stats.attempts)}</strong></div>
          </section>
          <section class="panel"><h2>Platform overview</h2><p>Review submitted quizzes and manage registered users.</p></section>`;
      } else if (currentUser.role === "CREATOR") {
        content.innerHTML = '<section class="panel"><h2>Creator workspace</h2><p>Create quizzes, update your drafts, and submit them to the administrator for approval.</p><button type="button" data-create-quiz>Create a quiz</button></section>';
      } else {
        content.innerHTML = '<section class="panel"><h2>Participant workspace</h2><p>Choose an approved quiz to begin. Your submitted results appear under Performance.</p></section>';
      }
      return;
    }

    if (name === "quizzes") {
      pageDescription.textContent = currentUser.role === "CREATOR"
        ? "Create and manage your quizzes. Saving sends the quiz to the administrator for approval."
        : "Approved quizzes are available to participants.";
      const quizzes = await api("/api/quizzes");
      const cards = quizzes.map((quiz) => `
        <article class="quizItem">
          <h3>${escapeHtml(quiz.title)}</h3>
          <p>${escapeHtml(quiz.description || "No description provided.")}</p>
          <p class="muted">${Number(quiz.questionCount)} questions · ${Number(quiz.durationMinutes)} minutes</p>
          <span class="badge">${escapeHtml(quiz.status)}</span>
          ${currentUser.role === "CREATOR" ? `<div class="actions"><button type="button" class="button-secondary" data-edit-quiz="${Number(quiz.id)}">Edit quiz</button><button type="button" class="button-secondary" data-delete-quiz="${Number(quiz.id)}" data-quiz-title="${escapeHtml(quiz.title)}">Delete quiz</button><span class="muted approval-note">${quiz.status === "PENDING" ? "Waiting for admin review" : quiz.status === "REJECTED" ? "Edit and resubmit for review" : "Approved"}</span></div>` : ""}
          ${currentUser.role === "PARTICIPANT" ? `<button class="start-button" type="button" data-start="${Number(quiz.id)}">Start quiz</button>` : ""}
          ${currentUser.role === "ADMIN" && quiz.status === "PENDING" ? `
            <div class="actions">
              <button type="button" data-status="APPROVED" data-quiz="${Number(quiz.id)}">Approve</button>
              <button type="button" class="button-secondary" data-status="REJECTED" data-quiz="${Number(quiz.id)}">Reject</button>
            </div>` : ""}
        </article>`).join("");
      const creatorButton = currentUser.role === "CREATOR" ? '<button type="button" data-create-quiz>Create a quiz</button>' : "";
      content.innerHTML = `<section class="panel"><div class="panel-heading"><h2>${currentUser.role === "PARTICIPANT" ? "Available quizzes" : currentUser.role === "CREATOR" ? "My quizzes" : "Quiz management"}</h2>${creatorButton}</div>${cards ? `<div class="grid">${cards}</div>` : `<p class="empty-state">${currentUser.role === "CREATOR" ? "No quizzes yet. Create your first quiz and submit it for admin approval." : "No quizzes are available in this view."}</p>`}</section>`;
      content.querySelectorAll("[data-start]").forEach((button) => button.addEventListener("click", () => {
        window.location.assign(`/quiz.html?id=${encodeURIComponent(button.dataset.start)}`);
      }));
      content.querySelectorAll("[data-status]").forEach((button) => button.addEventListener("click", () => reviewQuiz(button)));
      content.querySelectorAll("[data-delete-quiz]").forEach((button) => button.addEventListener("click", async () => {
        const title = button.dataset.quizTitle || "this quiz";
        if (!window.confirm(`Delete “${title}”? It will be hidden from quiz lists. Existing attempts and reports will be kept.`)) return;
        button.disabled = true;
        try {
          await api(`/api/quizzes/${encodeURIComponent(button.dataset.deleteQuiz)}`, { method: "DELETE" });
          await page("quizzes");
        } catch (error) {
          button.disabled = false;
          showError(error);
        }
      }));
      return;
    }

    if (name === "results") {
      pageDescription.textContent = "Your submitted quiz attempts.";
      const results = await api(`/api/attempts/user/${currentUser.id}`);
      const rows = results.map((result) => `<tr><td>${escapeHtml(result.quizTitle)}</td><td>${Number(result.correctAnswers)} / ${Number(result.totalQuestions)}</td><td>${Number(result.score)}</td><td>${Number(result.percentage)}%</td></tr>`).join("");
      content.innerHTML = `<section class="panel"><h2>Performance report</h2><div class="table-wrap"><table class="table"><thead><tr><th>Quiz</th><th>Correct</th><th>Score</th><th>Percentage</th></tr></thead><tbody>${rows || '<tr><td colspan="4" class="empty-state">No submitted attempts yet.</td></tr>'}</tbody></table></div></section>`;
      return;
    }

    if (name === "users") {
      pageDescription.textContent = "Registered QuizCraft accounts.";
      const users = await api("/api/users");
      const rows = users.map((user) => `<tr><td>${escapeHtml(user.name)}</td><td>${escapeHtml(user.email)}</td><td>${escapeHtml(user.role)}</td></tr>`).join("");
      content.innerHTML = `<section class="panel"><h2>User management</h2><div class="table-wrap"><table class="table"><thead><tr><th>Name</th><th>Email</th><th>Role</th></tr></thead><tbody>${rows}</tbody></table></div></section>`;
    }
  } catch (error) {
    showError(error);
  }
}

function questionEditor(question, index) {
  const options = Array.isArray(question?.options) && question.options.length >= 2
    ? question.options
    : ["", "", "", ""];
  const correctOption = Number.isInteger(question?.correctOption) && question.correctOption >= 0
    ? question.correctOption
    : 0;
  return `<fieldset class="question-editor" data-question-editor>
    <legend>Question ${index + 1}</legend>
    <label>Question text<textarea data-question-text maxlength="2000" required>${escapeHtml(question?.questionText || "")}</textarea></label>
    <div class="option-editor-list">${options.map((option, optionIndex) => `<div class="option-editor"><label>Option ${optionIndex + 1}<input data-option-text maxlength="500" required value="${escapeHtml(option)}"></label><button type="button" class="button-secondary icon-button" data-remove-option aria-label="Remove option ${optionIndex + 1}">Remove</button></div>`).join("")}</div>
    <div class="question-tools"><button type="button" class="button-secondary" data-add-option>Add option</button><label>Correct answer<select data-correct-option>${options.map((_, optionIndex) => `<option value="${optionIndex}"${optionIndex === correctOption ? " selected" : ""}>Option ${optionIndex + 1}</option>`).join("")}</select></label></div>
    <button type="button" class="button-secondary" data-remove-question>Remove question</button>
  </fieldset>`;
}

function showQuizForm(quiz = null, questions = []) {
  const isEditing = Boolean(quiz?.id);
  const initialQuestions = questions.length ? questions : [{ questionText: "", options: ["", "", "", ""], correctOption: 0 }];
  pageDescription.textContent = "Add questions and answer choices, then submit the quiz for administrator approval.";
  content.innerHTML = `<section class="panel quiz-form-panel">
    <div class="panel-heading"><div><h2>${isEditing ? "Edit quiz" : "Create a quiz"}</h2><p class="muted">Saving submits the quiz as pending for administrator review.</p></div><button type="button" class="button-secondary" data-cancel-quiz>Back to my quizzes</button></div>
    <form id="quiz-form" data-quiz-id="${isEditing ? Number(quiz.id) : ""}">
      <label>Quiz title<input name="title" maxlength="200" required value="${escapeHtml(quiz?.title || "")}"></label>
      <label>Description<textarea name="description" maxlength="2000">${escapeHtml(quiz?.description || "")}</textarea></label>
      <label>Duration (minutes)<input name="durationMinutes" type="number" min="1" max="240" required value="${isEditing ? Number(quiz.durationMinutes) : 15}"></label>
      <div class="panel-heading question-heading"><h3>Questions</h3><button type="button" class="button-secondary" data-add-question>Add question</button></div>
      <div id="question-editors">${initialQuestions.map((question, index) => questionEditor(question, index)).join("")}</div>
      <p id="quiz-form-message" class="form-message" role="status" aria-live="polite"></p>
      <button type="submit" id="save-quiz">${isEditing ? "Save changes and resubmit" : "Submit for admin approval"}</button>
    </form>
  </section>`;
  bindQuizForm(content.querySelector("#quiz-form"));
}

function refreshQuestionEditor(questionCard, questionIndex) {
  questionCard.querySelector("legend").textContent = `Question ${questionIndex + 1}`;
  const options = [...questionCard.querySelectorAll("[data-option-text]")];
  options.forEach((input, index) => {
    input.closest(".option-editor").querySelector("label").firstChild.textContent = `Option ${index + 1}`;
  });
  const select = questionCard.querySelector("[data-correct-option]");
  const selected = Number(select.value) || 0;
  select.innerHTML = options.map((_, index) => `<option value="${index}">Option ${index + 1}</option>`).join("");
  select.value = String(Math.min(selected, options.length - 1));
}

function bindQuizForm(form) {
  const questionContainer = form.querySelector("#question-editors");
  const message = form.querySelector("#quiz-form-message");
  const saveButton = form.querySelector("#save-quiz");

  form.addEventListener("click", (event) => {
    const button = event.target.closest("button");
    if (!button) return;
    if (button.matches("[data-cancel-quiz]")) {
      page("quizzes");
    } else if (button.matches("[data-add-question]")) {
      questionContainer.insertAdjacentHTML("beforeend", questionEditor(null, questionContainer.children.length));
    } else if (button.matches("[data-remove-question]")) {
      if (questionContainer.children.length > 1) button.closest("[data-question-editor]").remove();
      [...questionContainer.children].forEach((card, index) => refreshQuestionEditor(card, index));
    } else if (button.matches("[data-add-option]")) {
      const card = button.closest("[data-question-editor]");
      const options = card.querySelector(".option-editor-list");
      if (options.children.length >= 6) return;
      const index = options.children.length + 1;
      options.insertAdjacentHTML("beforeend", `<div class="option-editor"><label>Option ${index}<input data-option-text maxlength="500" required></label><button type="button" class="button-secondary icon-button" data-remove-option aria-label="Remove option ${index}">Remove</button></div>`);
      refreshQuestionEditor(card, [...questionContainer.children].indexOf(card));
    } else if (button.matches("[data-remove-option]")) {
      const card = button.closest("[data-question-editor]");
      const options = card.querySelector(".option-editor-list");
      if (options.children.length <= 2) return;
      button.closest(".option-editor").remove();
      refreshQuestionEditor(card, [...questionContainer.children].indexOf(card));
    }
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const questions = [...questionContainer.children].map((card) => ({
      questionText: card.querySelector("[data-question-text]").value.trim(),
      options: [...card.querySelectorAll("[data-option-text]")].map((input) => input.value.trim()),
      correctOption: Number(card.querySelector("[data-correct-option]").value),
    }));
    if (questions.some((question) => !question.questionText || question.options.length < 2 || question.options.some((option) => !option))) {
      message.textContent = "Enter each question and at least two non-empty options.";
      return;
    }
    const payload = {
      title: form.elements.title.value.trim(),
      description: form.elements.description.value.trim(),
      durationMinutes: Number(form.elements.durationMinutes.value),
      questions,
    };
    const quizId = form.dataset.quizId;
    saveButton.disabled = true;
    message.textContent = "Saving and sending for admin review…";
    try {
      const result = await api(quizId ? `/api/quizzes/${encodeURIComponent(quizId)}` : "/api/quizzes", {
        method: quizId ? "PUT" : "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      if (result.createdCopy) {
        message.textContent = `This quiz already has participant attempts. Your edits were saved as a new pending quiz (#${result.quizId}) so earlier results stay intact.`;
        saveButton.textContent = "Saved for admin review";
        return;
      }
      await page("quizzes");
    } catch (error) {
      message.textContent = error.message;
      saveButton.disabled = false;
    }
  });
}

async function editQuiz(quizId) {
  try {
    const quiz = await api(`/api/quizzes/${encodeURIComponent(quizId)}`);
    const questions = await api(`/api/quizzes/${encodeURIComponent(quizId)}/questions`);
    showQuizForm(quiz, questions);
  } catch (error) {
    showError(error);
  }
}

content.addEventListener("click", (event) => {
  const button = event.target.closest("button");
  if (!button) return;
  if (button.matches("[data-create-quiz]")) {
    showQuizForm();
  } else if (button.matches("[data-edit-quiz]")) {
    editQuiz(button.dataset.editQuiz);
  } else if (button.matches("[data-cancel-quiz]")) {
    page("quizzes");
  }
});

async function reviewQuiz(button) {
  button.disabled = true;
  try {
    await api(`/api/quizzes/${button.dataset.quiz}/status`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ status: button.dataset.status }),
    });
    await page("quizzes");
  } catch (error) {
    showError(error);
  }
}

document.querySelectorAll("[data-page]").forEach((button) => button.addEventListener("click", () => page(button.dataset.page)));
document.querySelector("#logout-button").addEventListener("click", async () => {
  try { await api("/api/auth/logout", { method: "POST" }); } finally { window.location.replace("/"); }
});

async function init() {
  try {
    currentUser = await api("/api/auth/me");
    hello.textContent = `Hello, ${currentUser.name}`;
    roleBadge.textContent = currentUser.role;
    usersNav.hidden = currentUser.role !== "ADMIN";
    resultsNav.hidden = currentUser.role !== "PARTICIPANT";
    await page("home");
  } catch (error) {
    showError(error);
  }
}

init();
