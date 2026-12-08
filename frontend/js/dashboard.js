import { request, getToken, clearToken, ApiError } from "./api.js";

if (!getToken()) {
  window.location.replace("index.html");
}

const brl = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const TYPE_LABELS = { DEPOSIT: "Depósito", TRANSFER: "Transferência", REVERSAL: "Estorno" };
const PAGE_SIZE = 10;
const MAX_CENTS = 10000000;
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const byId = (id) => document.getElementById(id);
const userEmail = byId("user-email");
const balanceEl = byId("balance");
const accountIdEl = byId("account-id");
const depositForm = byId("deposit-form");
const transferForm = byId("transfer-form");
const statementBody = byId("statement-body");
const emptyEl = byId("statement-empty");
const prevButton = byId("prev-page");
const nextButton = byId("next-page");
const pageInfo = byId("page-info");
const toast = byId("toast");

let currentPage = 0;
let transferKey = crypto.randomUUID();
let toastTimer;

function showToast(text, type = "success") {
  toast.textContent = text;
  toast.className = `message ${type}`;
  toast.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    toast.hidden = true;
  }, 6000);
}

function setBusy(form, busy) {
  form.querySelector("button[type=submit]").disabled = busy;
}

function parseAmountToCents(text) {
  let value = text.trim();
  if (value.includes(",")) {
    value = value.replace(/\./g, "").replace(",", ".");
  }
  if (!/^\d+(\.\d{1,2})?$/.test(value)) {
    return null;
  }
  const cents = Math.round(parseFloat(value) * 100);
  return cents > 0 && cents <= MAX_CENTS ? cents : null;
}

function describeError(error) {
  if (!(error instanceof ApiError)) {
    return "Algo deu errado. Tente novamente.";
  }
  switch (error.status) {
    case 0:
      return error.message;
    case 400:
      return "Confira os dados informados.";
    case 404:
      return "Conta de destino não encontrada.";
    case 409:
      return "Conflito ao processar. Tente novamente.";
    case 422:
      return "Saldo insuficiente.";
    default:
      return "Algo deu errado. Tente novamente.";
  }
}

function handleError(error) {
  if (error instanceof ApiError && error.status === 401) {
    window.location.replace("index.html");
    return;
  }
  showToast(describeError(error), "error");
}

async function loadAccount() {
  const account = await request("/api/accounts/me");
  balanceEl.textContent = brl.format(account.balanceCents / 100);
  accountIdEl.textContent = account.accountId;
}

function cell(text, className) {
  const td = document.createElement("td");
  td.textContent = text;
  if (className) {
    td.className = className;
  }
  return td;
}

function buildRow(item) {
  const tr = document.createElement("tr");
  const credit = item.direction === "CREDIT";
  const counterpart = cell(item.counterpartAccountId ? `${item.counterpartAccountId.slice(0, 8)}...` : "-");
  if (item.counterpartAccountId) {
    counterpart.title = item.counterpartAccountId;
  }
  tr.appendChild(cell(new Date(item.createdAt).toLocaleString("pt-BR")));
  tr.appendChild(cell(TYPE_LABELS[item.type] || item.type));
  tr.appendChild(cell(item.description || "-"));
  tr.appendChild(counterpart);
  tr.appendChild(cell(`${credit ? "+" : "-"} ${brl.format(item.amountCents / 100)}`,
    `amount ${credit ? "credit" : "debit"}`));
  return tr;
}

async function loadStatement(page) {
  const data = await request(`/api/accounts/me/statement?page=${page}&size=${PAGE_SIZE}`);
  currentPage = data.page.number;
  statementBody.replaceChildren();
  data.content.forEach((item) => statementBody.appendChild(buildRow(item)));
  emptyEl.hidden = data.content.length > 0;
  const totalPages = Math.max(data.page.totalPages, 1);
  pageInfo.textContent = `Página ${currentPage + 1} de ${totalPages}`;
  prevButton.disabled = currentPage === 0;
  nextButton.disabled = currentPage + 1 >= totalPages;
}

function refresh() {
  return Promise.all([loadAccount(), loadStatement(0)]);
}

depositForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const cents = parseAmountToCents(depositForm.elements.amount.value);
  if (cents === null) {
    showToast("Informe um valor válido (ex.: 150,00), de até R$ 100.000,00.", "error");
    return;
  }
  setBusy(depositForm, true);
  try {
    await request("/api/accounts/me/deposit", { method: "POST", body: { amountCents: cents } });
    depositForm.reset();
    showToast("Depósito realizado.");
    await refresh();
  } catch (error) {
    handleError(error);
  } finally {
    setBusy(depositForm, false);
  }
});

transferForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const { toAccountId, amount, description } = transferForm.elements;
  const destination = toAccountId.value.trim();
  const cents = parseAmountToCents(amount.value);
  if (!UUID_PATTERN.test(destination)) {
    showToast("Informe o ID da conta de destino (copie na tela da outra pessoa).", "error");
    return;
  }
  if (cents === null) {
    showToast("Informe um valor válido (ex.: 150,00), de até R$ 100.000,00.", "error");
    return;
  }
  setBusy(transferForm, true);
  try {
    await request("/api/transfers", {
      method: "POST",
      headers: { "Idempotency-Key": transferKey },
      body: {
        toAccountId: destination,
        amountCents: cents,
        description: description.value.trim() || null,
      },
    });
    transferKey = crypto.randomUUID();
    transferForm.reset();
    showToast("Transferência realizada.");
    await refresh();
  } catch (error) {
    const retryable = error instanceof ApiError
      && (error.status === 0 || error.status === 409 || error.status >= 500);
    if (!retryable) {
      transferKey = crypto.randomUUID();
    }
    handleError(error);
  } finally {
    setBusy(transferForm, false);
  }
});

prevButton.addEventListener("click", () => loadStatement(currentPage - 1).catch(handleError));
nextButton.addEventListener("click", () => loadStatement(currentPage + 1).catch(handleError));

byId("copy-account").addEventListener("click", async () => {
  try {
    await navigator.clipboard.writeText(accountIdEl.textContent);
    showToast("ID da conta copiado.");
  } catch (error) {
    showToast("Não foi possível copiar. Selecione o ID e copie manualmente.", "error");
  }
});

byId("logout").addEventListener("click", () => {
  clearToken();
  window.location.replace("index.html");
});

async function init() {
  try {
    const me = await request("/api/me");
    userEmail.textContent = me.email;
    await refresh();
  } catch (error) {
    userEmail.textContent = "Não foi possível carregar seus dados.";
    handleError(error);
  }
}

init();