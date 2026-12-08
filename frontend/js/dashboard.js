import { request, getToken, clearToken, ApiError } from "./api.js";

if (!getToken()) {
  window.location.replace("index.html");
}

const userEmail = document.getElementById("user-email");

async function init() {
  try {
    const me = await request("/api/me");
    userEmail.textContent = me.email;
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      window.location.replace("index.html");
      return;
    }
    userEmail.textContent = "Não foi possível carregar seus dados.";
  }
}

document.getElementById("logout").addEventListener("click", () => {
  clearToken();
  window.location.replace("index.html");
});

init();