import { request, saveToken, getToken, ApiError } from "./api.js";

if (getToken()) {
  window.location.replace("dashboard.html");
}

const tabs = document.querySelectorAll("[data-tab]");
const forms = {
  login: document.getElementById("login-form"),
  register: document.getElementById("register-form"),
};
const message = document.getElementById("message");

function showMessage(text, type = "error") {
  message.textContent = text;
  message.className = `message ${type}`;
  message.hidden = !text;
}

function selectTab(name) {
  tabs.forEach((tab) => {
    const active = tab.dataset.tab === name;
    tab.classList.toggle("active", active);
    tab.setAttribute("aria-selected", String(active));
  });
  Object.entries(forms).forEach(([key, form]) => {
    form.hidden = key !== name;
  });
  showMessage("");
}

function setBusy(form, busy) {
  form.querySelector("button[type=submit]").disabled = busy;
}

function friendlyMessage(error, context) {
  if (!(error instanceof ApiError)) {
    return "Algo deu errado. Tente novamente.";
  }
  if (error.status === 0) {
    return error.message;
  }
  if (context === "login" && error.status === 401) {
    return "E-mail ou senha incorretos.";
  }
  if (error.status === 409) {
    return "Este e-mail ou CPF já está cadastrado.";
  }
  if (error.status === 400) {
    return "Confira os dados: nome, e-mail válido, CPF com 11 dígitos e senha de 8 a 72 caracteres.";
  }
  return "Algo deu errado. Tente novamente.";
}

async function login(email, password) {
  const data = await request("/api/auth/login", {
    method: "POST",
    body: { email, password },
    auth: false,
  });
  saveToken(data.accessToken);
  window.location.replace("dashboard.html");
}

tabs.forEach((tab) => tab.addEventListener("click", () => selectTab(tab.dataset.tab)));

forms.login.addEventListener("submit", async (event) => {
  event.preventDefault();
  showMessage("");
  setBusy(forms.login, true);
  const { email, password } = forms.login.elements;
  try {
    await login(email.value.trim(), password.value);
  } catch (error) {
    showMessage(friendlyMessage(error, "login"));
    setBusy(forms.login, false);
  }
});

forms.register.addEventListener("submit", async (event) => {
  event.preventDefault();
  showMessage("");
  setBusy(forms.register, true);
  const { name, email, cpf, password } = forms.register.elements;
  const payload = {
    name: name.value.trim(),
    email: email.value.trim(),
    cpf: cpf.value.replace(/\D/g, ""),
    password: password.value,
  };
  try {
    await request("/api/auth/register", { method: "POST", body: payload, auth: false });
    await login(payload.email, payload.password);
  } catch (error) {
    showMessage(friendlyMessage(error, "register"));
    setBusy(forms.register, false);
  }
});