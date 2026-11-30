const form = document.querySelector("#login-form");
const emailInput = document.querySelector("#email");
const passwordInput = document.querySelector("#password");
const message = document.querySelector("#login-message");
const submitButton = document.querySelector("#login-button");

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  message.textContent = "Signing in…";
  submitButton.disabled = true;

  try {
    const response = await fetch("/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: emailInput.value.trim(), password: passwordInput.value }),
    });
    const result = await response.json();

    if (!response.ok || !result.success) {
      message.textContent = result.message || "Unable to sign in. Check your details and try again.";
      return;
    }

    window.location.assign("/dashboard.html");
  } catch {
    message.textContent = "The server could not be reached. Try again when it is available.";
  } finally {
    submitButton.disabled = false;
  }
});
