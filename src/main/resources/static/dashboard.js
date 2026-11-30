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
        content.innerHTML = '<section class="panel"><h2>Creator workspace</h2><p>Review the quizzes associated with your account.</p></section>';
      } else {
        content.innerHTML = '<section class="panel"><h2>Participant workspace</h2><p>Choose an approved quiz to begin. Your submitted results appear under Performance.</p></section>';
      }
      return;
    }

    if (name === "quizzes") {
      pageDescription.textContent = "Approved quizzes are available to participants.";
      const quizzes = await api("/api/quizzes");
      const cards = quizzes.map((quiz) => `
        <article class="quizItem">
          <h3>${escapeHtml(quiz.title)}</h3>
          <p>${escapeHtml(quiz.description || "No description provided.")}</p>
          <p class="muted">${Number(quiz.questionCount)} questions · ${Number(quiz.durationMinutes)} minutes</p>
          <span class="badge">${escapeHtml(quiz.status)}</span>
          ${currentUser.role === "PARTICIPANT" ? `<button class="start-button" type="button" data-start="${Number(quiz.id)}">Start quiz</button>` : ""}
          ${currentUser.role === "ADMIN" && quiz.status === "PENDING" ? `
            <div class="actions">
              <button type="button" data-status="APPROVED" data-quiz="${Number(quiz.id)}">Approve</button>
              <button type="button" class="button-secondary" data-status="REJECTED" data-quiz="${Number(quiz.id)}">Reject</button>
            </div>` : ""}
        </article>`).join("");
      content.innerHTML = `<section class="panel"><h2>${currentUser.role === "PARTICIPANT" ? "Available quizzes" : "Quiz management"}</h2>${cards ? `<div class="grid">${cards}</div>` : '<p class="empty-state">No quizzes are available in this view.</p>'}</section>`;
      content.querySelectorAll("[data-start]").forEach((button) => button.addEventListener("click", () => {
        window.location.assign(`/quiz.html?id=${encodeURIComponent(button.dataset.start)}`);
      }));
      content.querySelectorAll("[data-status]").forEach((button) => button.addEventListener("click", () => reviewQuiz(button)));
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
