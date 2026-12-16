const API_URL = (import.meta.env.VITE_API_URL || "/api").replace(/\/$/, "");
const PAYMENT_OPTIONS = [
  "DINHEIRO",
  "PIX",
  "DEBITO",
  "CREDITO",
  "BOLETO",
  "TRANSFERENCIA",
  "OUTRO",
];
const STORAGE_KEY = "assistenteFinanceiroUsuario";
async function apiFetch(path, options = {}) {
  const token = window.sessionStorage.getItem("sessionToken");
  const headers = new Headers(options.headers);
  if (token) headers.set("Authorization", `Bearer ${token}`);
  const response = await fetch(`${API_URL}${path}`, { ...options, headers });
  if (
    response.status === 401 &&
    token &&
    token === window.sessionStorage.getItem("sessionToken")
  ) {
    window.sessionStorage.removeItem("sessionToken");
    window.sessionStorage.removeItem(STORAGE_KEY);
    window.location.reload();
  }
  return response;
}

async function getJson(path) {
  const response = await apiFetch(path);
  if (!response.ok) {
    throw new Error(
      await errorMessage(
        response,
        "Nao foi possivel conectar ao backend. Confira a configuracao da API.",
      ),
    );
  }
  return response.json();
}

async function postJson(path, body) {
  const response = await apiFetch(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    if (response.status === 401) throw new Error("Email ou senha inválidos.");
    if (response.status === 403)
      throw new Error("Confira a senha e as permissões da sua sessão.");
    throw new Error(
      await errorMessage(
        response,
        "O backend recusou a requisicao. Verifique os dados enviados.",
      ),
    );
  }
  return response.json();
}

async function putJson(path, body) {
  const response = await apiFetch(path, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(
      await errorMessage(
        response,
        "Nao foi possivel salvar as alteracoes. Confira os campos e tente novamente.",
      ),
    );
  }
  return response.json();
}

async function deleteJson(path, resource = "registro") {
  const response = await apiFetch(path, {
    method: "DELETE",
  });
  if (!response.ok) {
    throw new Error(
      await errorMessage(
        response,
        `Nao foi possivel excluir o ${resource}. Tente novamente.`,
      ),
    );
  }
}

async function errorMessage(response, fallback) {
  try {
    const data = await response.json();
    return data.detalhes?.[0] ?? data.message ?? fallback;
  } catch {
    return fallback;
  }
}

async function command(action, body, key = crypto.randomUUID()) {
  const response = await apiFetch("/finora/" + action, {
    method: "POST",
    headers: { "Content-Type": "application/json", "Idempotency-Key": key },
    body: JSON.stringify(body),
  });
  if (!response.ok)
    throw Error(
      await errorMessage(response, "Confira os dados e tente novamente."),
    );
  return response.json();
}
export {
  API_URL,
  STORAGE_KEY,
  apiFetch,
  getJson,
  postJson,
  putJson,
  deleteJson,
  command,
};
