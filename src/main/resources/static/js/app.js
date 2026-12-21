// ---- Core API + auth helpers shared by every page ----

const API_BASE = "/api";

function getToken() {
  return localStorage.getItem("acr_token");
}

function saveSession(authResponse) {
  localStorage.setItem("acr_token", authResponse.token);
  localStorage.setItem("acr_username", authResponse.username);
  localStorage.setItem("acr_role", authResponse.role);
}

function clearSession() {
  localStorage.removeItem("acr_token");
  localStorage.removeItem("acr_username");
  localStorage.removeItem("acr_role");
}

function requireAuth() {
  if (!getToken()) {
    window.location.href = "/login.html";
  }
}

function redirectIfAuthed() {
  if (getToken()) {
    window.location.href = "/dashboard.html";
  }
}

async function apiFetch(path, options = {}) {
  const headers = Object.assign(
    { "Content-Type": "application/json" },
    options.headers || {}
  );
  const token = getToken();
  if (token) headers["Authorization"] = "Bearer " + token;

  const res = await fetch(API_BASE + path, { ...options, headers });

  if (res.status === 401) {
    clearSession();
    window.location.href = "/login.html";
    throw new Error("Session expired");
  }

  let data = null;
  try { data = await res.json(); } catch (e) { /* no body */ }

  if (!res.ok) {
    const message = (data && (data.error || JSON.stringify(data.fields))) || "Request failed";
    throw new Error(message);
  }
  return data;
}

function showToast(message, isError = false) {
  let toast = document.getElementById("global-toast");
  if (!toast) {
    toast = document.createElement("div");
    toast.id = "global-toast";
    toast.className = "toast";
    document.body.appendChild(toast);
  }
  toast.textContent = message;
  toast.classList.toggle("error", isError);
  toast.classList.add("show");
  clearTimeout(toast._timer);
  toast._timer = setTimeout(() => toast.classList.remove("show"), 3500);
}

function initNavbar(activePage) {
  const nav = document.querySelector(".navbar nav");
  if (!nav) return;
  nav.querySelectorAll("a[data-page]").forEach(a => {
    if (a.dataset.page === activePage) a.classList.add("active");
  });
  const logoutBtn = document.getElementById("logout-btn");
  if (logoutBtn) {
    logoutBtn.addEventListener("click", () => {
      clearSession();
      window.location.href = "/login.html";
    });
  }
  const userLabel = document.getElementById("nav-username");
  if (userLabel) userLabel.textContent = localStorage.getItem("acr_username") || "";
}

function timeAgo(isoString) {
  const date = new Date(isoString);
  const seconds = Math.floor((Date.now() - date.getTime()) / 1000);
  if (seconds < 60) return "just now";
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return minutes + "m ago";
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return hours + "h ago";
  const days = Math.floor(hours / 24);
  return days + "d ago";
}
