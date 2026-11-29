"use strict";
const icons = {
  calendar:
    "M8 2v4m8-4v4M3 10h18M5 4h14a2 2 0 0 1 2 2v14H3V6a2 2 0 0 1 2-2zm3 10h2m4 0h2m-8 4h2",
  queue: "M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01",
  record: "M14 2H5v20h14V7l-5-5zm0 0v5h5M8 12h8m-8 4h8",
  shield: "M12 3 3 7v5c0 5 9 9 9 9s9-4 9-9V7l-9-4zm-4 9 3 3 5-6",
  user: "M20 21v-2a7 7 0 0 0-14 0v2M13 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8",
  users:
    "M16 21v-2a5 5 0 0 0-10 0v2m5-18a4 4 0 1 0 0 8 4 4 0 0 0 0-8m6 0a4 4 0 0 1 0 8m2 4a5 5 0 0 1 3 5v2",
  heart:
    "M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8zM3 12h4l2-4 4 8 2-4h6",
  settings:
    "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8m-2-5h4l1 3 3 1 3 3v4l-3 1-1 3-3 3h-4l-1-3-3-1-3-3v-4l3-1 1-3 3-3",
  arrow: "M5 12h14m-6-6 6 6-6 6",
  check: "m5 12 4 4L19 6",
  expand: "M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5",
  home: "m3 10 9-7 9 7v11h-6v-7H9v7H3V10",
  chart: "M4 3v18h18M8 16v-4m5 4V7m5 9V4",
  logout: "M9 3H3v18h6m6-14 5 5-5 5m-7-5h12",
  clock: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 4v5l3 2",
  plus: "M12 5v14M5 12h14",
  download: "M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5",
  info: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 8v6m0-10h.01",
  menu: "M4 6h16M4 12h16M4 18h16",
  refresh:
    "M20 7v5h-5M4 17v-5h5M5 7a8 8 0 0 1 13-2l2 2M4 17l2 2a8 8 0 0 0 13-2",
  search: "M10 3a7 7 0 1 0 0 14 7 7 0 0 0 0-14zm5 12 6 6",
};
function icon(name) {
  return `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="${icons[name] || icons.info}"/></svg>`;
}
const $ = (s) => document.querySelector(s),
  esc = (s) =>
    String(s ?? "").replace(
      /[&<>"']/g,
      (c) =>
        ({
          "&": "&amp;",
          "<": "&lt;",
          ">": "&gt;",
          '"': "&quot;",
          "'": "&#39;",
        })[c],
    );
const names = {
  PATIENT: "Пациент",
  DOCTOR: "Дәрігер",
  ADMIN: "Әкімші",
  THERAPIST: "Терапевт",
  CARDIOLOGIST: "Кардиолог",
  PEDIATRICIAN: "Педиатр",
  NEUROLOGIST: "Невролог",
  BOOKED: "Жазылды",
  WAITING: "Кезекте",
  IN_PROGRESS: "Қабылдауда",
  COMPLETED: "Аяқталды",
  CANCELLED: "Бас тартылды",
};
let state = null,
  page = "dashboard",
  serverMode = false,
  demo = false,
  csrf = "",
  busy = false,
  selectedDoctor = "",
  recordPatient = "",
  simulationMode = "priority",
  simulationCalled = [],
  toastTimer;
const app = $("#app"),
  modal = $("#modal");
const logo = () =>
  `<a class="logo" href="#" data-action="home"><span class="brand-mark">+</span>damu<em>med</em><span class="tiny muted">· оқу</span></a>`;
const person = (id) => state?.users.find((u) => u.id === Number(id));
const personName = (id) => person(id)?.name || `Пациент #${id}`;
const initials = (n) =>
  esc(
    n
      .split(" ")
      .filter(Boolean)
      .slice(0, 2)
      .map((v) => v[0])
      .join(""),
  );
const avatar = (n, cls = "") =>
  `<span class="avatar ${cls}">${initials(n)}</span>`;
const statusBadge = (s) =>
  `<span class="pill ${s === "CANCELLED" ? "gray" : s === "IN_PROGRESS" ? "blue" : ""}">${esc(names[s] || s)}</span>`;
const empty = (message, ico = "calendar") =>
  `<div class="empty">${icon(ico)}${message}</div>`;
const dateLabel = (value) => {
  const months = [
    "қаңтар",
    "ақпан",
    "наурыз",
    "сәуір",
    "мамыр",
    "маусым",
    "шілде",
    "тамыз",
    "қыркүйек",
    "қазан",
    "қараша",
    "желтоқсан",
  ];
  const s = String(value),
    m = Number(s.slice(5, 7)),
    d = Number(s.slice(8, 10));
  return m >= 1 && m <= 12 && d >= 1 ? d + " " + months[m - 1] : s;
};
const timeLabel = (value) => String(value).slice(11, 16);
const options = (items, value, label, selected = "") =>
  items
    .map(
      (i) =>
        `<option value="${esc(value(i))}" ${String(value(i)) === String(selected) ? "selected" : ""}>${esc(label(i))}</option>`,
    )
    .join("");
async function api(path, data) {
  const res = await fetch("/api/" + path, {
    method: data ? "POST" : "GET",
    credentials: "same-origin",
    headers: data
      ? {
          "Content-Type": "application/json",
          "X-Requested-With": "Damumed",
          "X-CSRF-Token": csrf,
        }
      : {},
    body: data ? JSON.stringify(data) : undefined,
  });
  const result = await res.json();
  if (!res.ok) {
    const e = new Error(result.error || "Сұрау орындалмады.");
    e.status = res.status;
    throw e;
  }
  return result;
}
function toast(text, error = false) {
  const el = $("#toast");
  el.textContent = text;
  el.className = "show" + (error ? " error" : "");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (el.className = ""), 4500);
}
function showModal(html, wide = false) {
  modal.className = wide ? "image-dialog" : "";
  $("#modal-body").innerHTML = html;
  if (!modal.open) modal.showModal();
}
function closeModal() {
  modal.close();
  $("#modal-body").innerHTML = "";
}
async function refresh(render = true) {
  state = await api("state");
  csrf = state.csrf;
  if (render && !modal.open) renderApp();
}
function renderPublic() {
  app.innerHTML = `<header class="public-header">${logo()}<nav class="public-nav" aria-label="Негізгі навигация"><a href="#features">Мүмкіндіктер</a><a href="#problem">Проблема және шешім</a><a href="#architecture">Жоба туралы</a></nav><button class="button secondary" data-action="open-login">Жүйеге кіру ${icon("arrow")}</button></header><main id="main">${window.projectContent()}</main><footer class="footer"><p>© 2026 Damumed · Оқу жобасы</p><p>Әділ Айдос · Абдусаттар Мұхамеджан</p></footer>`;
  renderSimulation();
  if (!serverMode) {
    const note = document.createElement("div");
    note.className = "source-note";
    note.textContent =
      "Жоба таныстырылымы. Толық жүйе Java серверімен іске қосылады; кезек симуляциясы осы бетте жұмыс істейді.";
    app.querySelector(".hero-copy").prepend(note);
  }
}
const navByRole = {
  PATIENT: [
    ["dashboard", "home", "Шолу"],
    ["appointments", "calendar", "Менің жазылуларым"],
    ["queue", "queue", "Электрондық кезек"],
    ["records", "record", "Медициналық карта"],
    ["doctors", "heart", "Дәрігерлер"],
  ],
  DOCTOR: [
    ["dashboard", "home", "Шолу"],
    ["queue", "queue", "Пациенттер кезегі"],
    ["appointments", "calendar", "Қабылдаулар"],
    ["records", "record", "Медициналық карталар"],
  ],
  ADMIN: [
    ["dashboard", "home", "Шолу"],
    ["appointments", "calendar", "Қабылдаулар"],
    ["queue", "queue", "Электрондық кезек"],
    ["users", "users", "Пайдаланушылар"],
    ["schedules", "clock", "Дәрігерлер кестесі"],
    ["reports", "chart", "Есептер"],
    ["audit", "shield", "Аудит журналы"],
  ],
};
function renderApp() {
  if (!state) {
    renderPublic();
    return;
  }
  const role = state.user.role,
    nav = navByRole[role];
  if (!nav.some((n) => n[0] === page) && page !== "project") page = "dashboard";
  const title =
    page === "project" ? "Жоба туралы" : nav.find((n) => n[0] === page)?.[2];
  app.innerHTML = `<div class="app-layout"><aside class="sidebar" id="sidebar">${logo()}<div class="sidebar-group">ЖҰМЫС КЕҢІСТІГІ</div><nav aria-label="Жеке кабинет">${nav.map(([id, ic, text]) => `<button class="nav-item ${page === id ? "active" : ""}" data-action="page" data-page="${id}" ${page === id ? 'aria-current="page"' : ""}>${icon(ic)}${text}${id === "queue" && state.queue.length ? `<span class="badge-count">${state.queue.length}</span>` : ""}</button>`).join("")}<div class="sidebar-group">ЖОБА</div><button class="nav-item ${page === "project" ? "active" : ""}" data-action="page" data-page="project">${icon("info")} Жоба және шешім</button></nav><div class="sidebar-bottom"><div class="sidebar-project"><strong>Damumed · оқу жобасы</strong>Әділ Айдос<br>Абдусаттар Мұхамеджан</div><div class="user-box">${avatar(state.user.name)}<div><strong>${esc(state.user.name)}</strong><small>${names[role]}</small></div><button class="text-button" data-action="logout" aria-label="Жүйеден шығу">${icon("logout")}</button></div></div></aside><div class="app-right"><header class="topbar"><div class="row"><button class="icon-button mobile-menu" data-action="menu" aria-label="Мәзір">${icon("menu")}</button><span class="bread">Жеке кабинет &nbsp; / &nbsp; <strong>${title}</strong></span></div><div class="row"><span class="topbar-date">${dateLabel(state.date)} ${state.date.slice(0, 4)}</span><span class="pill ${demo ? "" : "gray"}"><span class="dot"></span>${demo ? "Демо орта" : "Java сервері"}</span><button class="icon-button" data-action="refresh" aria-label="Деректерді жаңарту">${icon("refresh")}</button></div></header><main id="main" class="app-main"><div id="page-content"></div></main></div></div>`;
  renderPage();
}
function heading(title, subtitle, button = "") {
  return `<div class="page-heading"><div><h1>${title}</h1><p>${subtitle}</p></div>${button}</div>`;
}
const bookButton = () =>
  `<button class="button" data-action="book">${icon("plus")} Жазылу <span class="optional">қосу</span></button>`;
function renderPage() {
  const container = $("#page-content");
  if (!container) return;
  const pages = {
    dashboard: dashboard,
    appointments: appointmentsPage,
    queue: queuePage,
    records: recordsPage,
    doctors: doctorsPage,
    users: usersPage,
    schedules: schedulesPage,
    reports: reportsPage,
    audit: auditPage,
    project: () =>
      `<div class="project-in-app">${window.projectContent(true)}</div>`,
  };
  container.innerHTML = pages[page]();
  if (page === "project") renderSimulation();
  if (page === "records") loadRecord();
}
function stat(label, value, note, ic) {
  return `<article class="stat"><div class="stat-top"><span>${label}</span><span class="stat-icon">${icon(ic)}</span></div><div class="stat-value">${value}</div><div class="stat-note">${note}</div></article>`;
}
function dashboard() {
  const role = state.user.role,
    appointments = state.appointments,
    waiting = state.queue.filter((q) => q.state === "WAITING"),
    completed = appointments.filter((a) => a.status === "COMPLETED").length,
    today = appointments.filter(
      (a) => a.dateTime.startsWith(state.date) && a.status !== "CANCELLED",
    );
  const patient = role === "PATIENT";
  let intro = patient
    ? "Денсаулығыңызға уақыт бөліңіз."
    : role === "DOCTOR"
      ? "Қабылдау күніңіз реттелген."
      : "Емхана жұмысы — бір экранда.";
  return `${heading("Қайырлы күн, " + esc(state.user.name.split(" ")[0]) + "!", "Бүгінгі қабылдаулар мен маңызды ақпарат осы жерде.", role !== "DOCTOR" ? bookButton() : "")}<section class="welcome-banner"><div><span class="eyebrow">${patient ? "Сіздің денсаулығыңыз — назарда" : role === "DOCTOR" ? "Дәрігердің жұмыс кеңістігі" : "Әкімшілік басқару"}</span><h2 class="spacer-top">${intro}</h2><p>${patient ? "Бос уақытты таңдаңыз, қабылдау күні кезекке қосылыңыз және медициналық тарихыңызды қадағалаңыз." : role === "DOCTOR" ? "Пациенттерді бағалап, басымдықты растаңыз. Келесі пациент дайын болғанда қабылдауға шақырыңыз." : "Дәрігерлердің кестесін құрыңыз, жазылуларды басқарыңыз және жүйе әрекеттерін бақылаңыз."}</p><button class="button soft" data-action="page" data-page="${patient ? "doctors" : role === "DOCTOR" ? "queue" : "schedules"}">${patient ? "Дәрігерді таңдау" : role === "DOCTOR" ? "Кезекті ашу" : "Кестені басқару"} ${icon("arrow")}</button></div><div class="welcome-art">${icon("heart")}</div></section><div class="stats">${stat("Барлық қабылдау", appointments.length, "Өзіңізге қолжетімді деректер", "calendar")}${stat("Бүгінгі қабылдау", today.length, dateLabel(state.date), "clock")}${stat("Кезекте", waiting.length, patient ? "Сіздің белсенді талондарыңыз" : "Күтіп тұрған пациенттер", "queue")}${stat("Аяқталған", completed, "Медкартаға енгізілген қабылдау", "record")}</div><div class="dashboard-grid"><section class="panel"><div class="panel-header"><div><h3>Жақын қабылдаулар</h3><p class="small">Жазылуларыңыздың ағымдағы күйі</p></div><button class="text-button small" data-action="page" data-page="appointments">Барлығы ${icon("arrow")}</button></div>${appointmentTable(
    appointments
      .filter((a) => !["CANCELLED", "COMPLETED"].includes(a.status))
      .sort((a, b) => a.dateTime.localeCompare(b.dateTime))
      .slice(0, 4),
    false,
  )}</section><section class="panel"><div class="panel-header"><h3>${patient ? "Менің кезегім" : "Басымдықты кезек"}</h3><span class="pill gray">${waiting.length} күтуде</span></div>${
    state.queue.length
      ? state.queue
          .slice(0, 3)
          .map(
            (q) =>
              `<div class="queue-card ${q.urgency === "SHUGYL" ? "urgent" : ""}">${avatar(personName(q.patientId), q.urgency === "SHUGYL" ? "orange" : "")}<div class="queue-name"><strong>${esc(personName(q.patientId))}</strong><small>${esc(personName(q.doctorId))} · ${q.state === "SERVING" ? "Қабылдауда" : "Кезек: " + q.position}</small></div><span class="pill ${q.urgency === "SHUGYL" ? "orange" : "gray"}">${q.urgency === "SHUGYL" ? "Шұғыл" : "Жоспарлы"}</span></div>`,
          )
          .join("")
      : empty("Белсенді кезек жоқ.", "queue")
  }<button class="button secondary wide spacer-top" data-action="page" data-page="queue">Кезекке өту ${icon("arrow")}</button><p class="info-line spacer-top no-margin">${icon("shield")}Басымдықты тек дәрігер растайды.</p></section></div>`;
}
function appointmentTable(list, actions = true) {
  if (!list.length)
    return empty(
      "Әзірге жазылу жоқ. Бос уақытты таңдап, қабылдауға жазылыңыз.",
    );
  return `<div class="table-scroll"><table><thead><tr><th>${state.user.role === "PATIENT" ? "Дәрігер" : "Пациент"}</th><th>Күн / уақыт</th><th>Күйі</th>${actions ? "<th>Әрекет</th>" : ""}</tr></thead><tbody>${list.map((a) => `<tr data-search="${esc((personName(a.patientId) + " " + personName(a.doctorId)).toLowerCase())}" data-status="${a.status}"><td><div class="row">${avatar(personName(state.user.role === "PATIENT" ? a.doctorId : a.patientId))}<div><strong>${esc(personName(state.user.role === "PATIENT" ? a.doctorId : a.patientId))}</strong><div class="tiny muted">${state.user.role === "PATIENT" ? names[person(a.doctorId)?.specialty] || "Дәрігер" : esc(personName(a.doctorId))}</div></div></div></td><td>${dateLabel(a.dateTime)}<div class="tiny muted">${timeLabel(a.dateTime)}</div></td><td>${statusBadge(a.status)}</td>${actions ? `<td><div class="row wrap">${state.user.role !== "DOCTOR" && a.status === "BOOKED" && a.dateTime.startsWith(state.date) ? `<button class="button soft compact" data-action="checkin" data-id="${a.id}">Келдім</button>` : ""}${state.user.role !== "DOCTOR" && ["BOOKED", "WAITING"].includes(a.status) ? `<button class="text-button small" data-action="cancel" data-id="${a.id}">Бас тарту</button>` : ""}${state.user.role === "DOCTOR" && a.status === "IN_PROGRESS" ? `<button class="button compact" data-action="visit" data-id="${a.id}">Нәтиже енгізу</button>` : ""}${a.status === "COMPLETED" && state.user.role !== "ADMIN" ? `<button class="text-button small" data-action="open-record" data-id="${a.patientId}">Картаны көру</button>` : ""}</div></td>` : ""}</tr>`).join("")}</tbody></table></div>`;
}
function appointmentsPage() {
  return `${heading("Қабылдаулар", state.user.role === "PATIENT" ? "Дәрігерге жазылу және қабылдау тарихы." : "Барлық қолжетімді қабылдаулар.", state.user.role !== "DOCTOR" ? bookButton() : "")}<section class="panel"><div class="panel-header"><input class="input-search" id="appointment-search" type="search" placeholder="Аты-жөні бойынша іздеу" aria-label="Қабылдауларды іздеу"><select id="status-filter" aria-label="Қабылдау күйі" class="input-search"><option value="">Барлық күйлер</option>${Object.keys(
    names,
  )
    .filter((k) =>
      ["BOOKED", "WAITING", "IN_PROGRESS", "COMPLETED", "CANCELLED"].includes(
        k,
      ),
    )
    .map((k) => `<option value="${k}">${names[k]}</option>`)
    .join(
      "",
    )}</select></div>${appointmentTable([...state.appointments].sort((a, b) => b.dateTime.localeCompare(a.dateTime)))}<p id="filter-empty" class="small muted" hidden>Іздеу бойынша қабылдау табылмады.</p></section>`;
}
function queuePage() {
  const role = state.user.role;
  let list = state.queue;
  if (role === "ADMIN" && selectedDoctor)
    list = list.filter((q) => q.doctorId === +selectedDoctor);
  return `${heading("Электрондық кезек", "Шұғылдық → келу уақыты → тұрақты рет.", role === "DOCTOR" ? `<button class="button" data-action="next" ${!list.some((q) => q.state === "WAITING") || list.some((q) => q.state === "SERVING") ? "disabled" : ""}>Келесі пациент ${icon("arrow")}</button>` : "")}<div class="source-note">Шұғылдықты дәрігер белгілейді. Басталған қабылдау үзілмейді; жоспарлы пациенттердің өзара келу реті сақталады.</div><section class="panel"><div class="queue-toolbar"><div class="row"><span class="pill orange">Шұғыл · 1</span><span class="pill gray">Жоспарлы · 2</span></div>${
    role === "ADMIN"
      ? `<select id="queue-doctor" class="input-search" aria-label="Кезек дәрігері"><option value="">Барлық дәрігер</option>${options(
          state.users.filter((u) => u.role === "DOCTOR"),
          (u) => u.id,
          (u) => u.name,
          selectedDoctor,
        )}</select>`
      : ""
  }</div>${list.length ? `<div class="table-scroll"><table class="queue-table"><thead><tr><th>Реті</th><th>Пациент</th><th>Келген уақыты</th><th>Санаты</th><th>${role === "DOCTOR" ? "Әрекет" : "Дәрігер"}</th></tr></thead><tbody>${list.map((q) => `<tr class="${q.urgency === "SHUGYL" ? "urgent-row" : ""}"><td>${q.state === "SERVING" ? '<span class="pill blue">Қабылдауда</span>' : "#" + q.position}</td><td><div class="row">${avatar(personName(q.patientId), q.urgency === "SHUGYL" ? "orange" : "")}<strong>${esc(personName(q.patientId))}</strong></div></td><td>${timeLabel(q.arrivedAt)}<div class="tiny muted">${dateLabel(q.arrivedAt)}</div></td><td>${role === "DOCTOR" && q.state === "WAITING" ? `<select data-triage="${q.id}" aria-label="${esc(personName(q.patientId))}: шұғылдық"><option value="KARAPAYIM" ${q.urgency === "KARAPAYIM" ? "selected" : ""}>Жоспарлы · 2</option><option value="SHUGYL" ${q.urgency === "SHUGYL" ? "selected" : ""}>Шұғыл · 1</option></select>` : `<span class="pill ${q.urgency === "SHUGYL" ? "orange" : "gray"}">${q.urgency === "SHUGYL" ? "Шұғыл" : "Жоспарлы"}</span>`}</td><td>${role === "DOCTOR" ? `<div class="row wrap"><button class="text-button small" data-action="open-record" data-id="${q.patientId}">Карта</button>${q.state === "SERVING" ? `<button class="button compact" data-action="visit" data-id="${q.appointmentId}">Қабылдауды аяқтау</button>` : ""}</div>` : esc(personName(q.doctorId))}</td></tr>`).join("")}</tbody></table></div>` : empty("Қазір кезекте пациент жоқ. Қабылдау күні «Келдім» батырмасын басыңыз.", "queue")}</section>`;
}
function recordsPage() {
  const role = state.user.role;
  const allowed = new Set(
    state.appointments
      .filter((a) => a.status !== "CANCELLED")
      .map((a) => a.patientId),
  );
  const patients = state.users.filter(
    (u) => u.role === "PATIENT" && allowed.has(u.id),
  );
  if (role === "PATIENT") recordPatient = state.user.id;
  if (!recordPatient && patients.length) recordPatient = patients[0].id;
  return `${heading(role === "PATIENT" ? "Медициналық картам" : "Медициналық карталар", "Қабылдау нәтижелері мен емдеу тарихы.")}<div class="grid-2"><section class="panel"><div class="panel-header"><h3>Пациент туралы</h3>${icon("shield")}</div>${
    role === "DOCTOR"
      ? `<div class="form-field"><label for="record-patient">Рұқсат етілген пациент</label><select id="record-patient"><option value="">Пациентті таңдаңыз</option>${options(
          patients,
          (p) => p.id,
          (p) => p.name,
          recordPatient,
        )}</select></div>`
      : ""
  }<div class="row">${avatar(personName(recordPatient))}<div><strong>${esc(personName(recordPatient))}</strong><p class="tiny no-margin">Идентификатор: #${esc(recordPatient || "—")}</p></div></div><p class="info-line spacer-top">${icon("info")}Картаға қолжетімділік рөлмен және нақты пациентке берілген рұқсатпен тексеріледі.</p></section><section class="panel"><div class="panel-header"><h3>Қабылдау тарихы</h3><span class="pill gray">Жеке деректер</span></div><div id="record-content">Деректер жүктелуде…</div></section></div>`;
}
async function loadRecord() {
  const target = $("#record-content");
  if (!recordPatient) {
    target.innerHTML = empty("Пациентті таңдаңыз.", "record");
    return;
  }
  try {
    const requested = String(recordPatient),
      r = await api("record?patientId=" + encodeURIComponent(recordPatient));
    if (page !== "records" || String(recordPatient) !== requested) return;
    $("#record-content").innerHTML = r.visits.length
      ? r.visits
          .map(
            (v) =>
              `<article class="visit-card"><span class="pill gray">${dateLabel(v.date)} · ${timeLabel(v.date)}</span><h3>${esc(personName(v.doctorId))}</h3><dl><dt>Диагноз</dt><dd>${esc(v.diagnosis)}</dd><dt>Тағайындалған ем</dt><dd>${esc(v.treatment)}</dd></dl></article>`,
          )
          .join("")
      : empty("Аяқталған қабылдау әлі жоқ.", "record");
  } catch (e) {
    if ($("#record-content"))
      $("#record-content").innerHTML =
        `<div class="form-error">${esc(e.message)}</div>`;
  }
}
function doctorsPage() {
  return `${heading("Дәрігерді таңдаңыз", "Мамандықты қарап, өзіңізге ыңғайлы уақытқа жазылыңыз.")}<div class="grid-3">${
    state.users
      .filter((u) => u.role === "DOCTOR" && u.active)
      .map(
        (d) =>
          `<article class="doctor-card">${avatar(d.name, d.specialty === "CARDIOLOGIST" ? "orange" : d.specialty === "PEDIATRICIAN" ? "blue" : "")}<h3>${esc(d.name)}</h3><p>${names[d.specialty]}</p><span class="pill gray">${state.schedules.find((s) => s.doctorId === d.id)?.workSlots.length || 0} бос уақыт</span><button class="button secondary wide spacer-top" data-action="book" data-id="${d.id}">Қабылдауға жазылу ${icon("arrow")}</button></article>`,
      )
      .join("") || empty("Дәрігер кестесі әлі қосылмаған.", "heart")
  }</div>`;
}
function usersPage() {
  return `${heading("Пайдаланушылар", "Пациенттер, дәрігерлер және әкімшілер.", `<button class="button" data-action="add-user">${icon("plus")} Пайдаланушы қосу</button>`)}<section class="panel"><div class="table-scroll"><table><thead><tr><th>Аты-жөні</th><th>Рөлі</th><th>Күйі</th><th>Әрекет</th></tr></thead><tbody>${state.users.map((u) => `<tr><td><div class="row">${avatar(u.name)}<div><strong>${esc(u.name)}</strong><div class="tiny muted">#${u.id}${u.specialty ? " · " + names[u.specialty] : ""}</div></div></div></td><td>${names[u.role]}${u.role === "DOCTOR" ? `<br><button class="text-button tiny" data-action="specialty" data-id="${u.id}">Мамандықты өзгерту</button>` : ""}</td><td><span class="pill ${u.active ? "" : "gray"}">${u.active ? "Белсенді" : "Бұғатталған"}</span></td><td>${u.id !== state.user.id ? `<button class="button secondary compact" data-action="active" data-id="${u.id}" data-active="${!u.active}">${u.active ? "Бұғаттау" : "Белсендіру"}</button>` : "—"}</td></tr>`).join("")}</tbody></table></div></section>`;
}
function schedulesPage() {
  const doctors = state.users.filter((u) => u.role === "DOCTOR" && u.active);
  if (!doctors.some((d) => String(d.id) === selectedDoctor))
    selectedDoctor = String(doctors[0]?.id || "");
  const slots =
    state.schedules.find((s) => String(s.doctorId) === selectedDoctor)
      ?.workSlots || [];
  return `${heading("Дәрігерлер кестесі", "Жұмыс уақытын қосыңыз немесе бос уақытты алып тастаңыз.")}<div class="grid-2"><section class="panel"><h3>Жұмыс аралығын қосу</h3><form id="schedule-form" method="post"><div class="form-field"><label for="schedule-doctor">Дәрігер</label><select name="doctorId" id="schedule-doctor" required>${options(
    doctors,
    (d) => d.id,
    (d) => d.name,
    selectedDoctor,
  )}</select></div><div class="form-field"><label for="schedule-date">Күні</label><input id="schedule-date" name="date" type="date" value="${state.date}" min="${state.date}" required></div><div class="form-grid"><div class="form-field"><label for="schedule-from">Басталуы</label><input id="schedule-from" name="from" type="time" value="09:00" required></div><div class="form-field"><label for="schedule-to">Аяқталуы</label><input id="schedule-to" name="to" type="time" value="18:00" required></div></div><div class="form-field"><label for="schedule-step">Бір қабылдау ұзақтығы</label><select name="step" id="schedule-step"><option value="30">30 минут</option><option value="15">15 минут</option><option value="60">60 минут</option></select></div><div class="form-error" role="alert"></div><button class="button wide" type="submit">Кестеге қосу</button></form></section><section class="panel"><h3>Қолжетімді уақыттар</h3><p class="small">${esc(personName(selectedDoctor))} · тек бос уақытты өшіруге болады.</p>${
    slots.length
      ? `<div class="table-scroll"><table><thead><tr><th>Күні</th><th>Уақыты</th><th>Әрекет</th></tr></thead><tbody>${slots
          .slice(0, 60)
          .map(
            (s) =>
              `<tr><td>${dateLabel(s)}</td><td>${timeLabel(s)}</td><td><button class="text-button small" data-action="remove-slot" data-id="${selectedDoctor}" data-slot="${s}">Алып тастау</button></td></tr>`,
          )
          .join(
            "",
          )}</tbody></table></div>${slots.length > 60 ? '<p class="small spacer-top">Алғашқы 60 бос уақыт көрсетілген.</p>' : ""}`
      : empty("Бұл дәрігерге бос уақыт қосылмаған.", "clock")
  }</section></div>`;
}
function reportsPage() {
  const r = state.report;
  return `${heading("Жүйелік есептер", "Қабылдаулар бойынша жиынтық статистика.", `<a class="button" href="/api/report.csv" download>${icon("download")} CSV жүктеу</a>`)}<div class="stats">${stat("Барлық жазылу", r.total, "Деректер қорындағы жазылулар", "calendar")}${stat("Пациенттер", r.patients, "Жазылған бірегей пациенттер", "users")}${stat("Аяқталған", r.byStatus.COMPLETED || 0, "Сақталған қабылдау", "check")}${stat("Бас тартылған", r.byStatus.CANCELLED || 0, "Босатылған уақыттар", "clock")}</div><div class="grid-2"><section class="panel"><h3>Қабылдау күйлері</h3><div class="report-bars spacer-top">${
    Object.entries(r.byStatus)
      .map(
        ([s, count]) =>
          `<div class="report-bar"><span>${names[s]}</span><progress max="${Math.max(1, r.total)}" value="${count}" aria-label="${names[s]}"></progress><strong>${count}</strong></div>`,
      )
      .join("") || empty("Есепке дерек әлі жоқ.", "chart")
  }</div></section><section class="panel"><h3>Дәрігерлер бойынша</h3><p class="small">Бас тартылған қабылдаулар есептелмейді.</p><div class="report-bars spacer-top">${
    Object.entries(r.byDoctor)
      .map(
        ([id, count]) =>
          `<div class="report-bar"><span>${esc(personName(id))}</span><progress max="${Math.max(1, r.total)}" value="${count}" aria-label="${esc(personName(id))}"></progress><strong>${count}</strong></div>`,
      )
      .join("") || empty("Белсенді жазылу жоқ.", "chart")
  }</div></section></div><p class="info-line spacer-top">${icon("shield")}CSV есебінде идентификатор, күн, дәрігер және күй көрсетіледі. Диагноз бен ем экспортталмайды.</p>`;
}
function auditPage() {
  return `${heading("Аудит журналы", "Соңғы 100 жүйелік әрекет. Толық журнал сервердегі audit.log файлында сақталады.")}<section class="panel"><div class="table-scroll"><table><thead><tr><th>Уақыт (UTC)</th><th>Әрекет</th><th>Орындаушы</th><th>Нысан ID</th></tr></thead><tbody>${state.audit.map((e) => `<tr><td>${esc(e.time.replace("T", " ").slice(0, 19))}</td><td class="audit-action">${esc(e.action)}</td><td>user_${e.actorId}</td><td>#${e.targetId}</td></tr>`).join("")}</tbody></table></div></section>`;
}
function loginModal(register = false) {
  if (state) {
    page = "dashboard";
    renderApp();
    return;
  }
  if (!serverMode) {
    showModal(
      `<h2 id="modal-title">Толық жүйені іске қосу</h2><p>Бұл жарияланған бет — жоба таныстырылымы мен кезек симуляциясы. Тіркелу, рөлдер және SQLite карталары Java серверінде жұмыс істейді.</p><ol class="clean-list"><li>Жоба кодын жүктеңіз.</li><li>Java 25 LTS және Maven орнатыңыз.</li><li>Жоба папкасында төмендегі командаларды орындаңыз.</li></ol><pre class="code-box">mvn test\nmvn package\njava -jar target/damumed-1.0.0.jar --demo</pre><div class="notice-box">Браузерде <strong>http://127.0.0.1:8080</strong> ашыңыз.</div><a class="button wide" href="damumed-source.zip" download>${icon("download")} Java жобасын жүктеу</a>`,
    );
    return;
  }
  showModal(
    `<div class="dialog-logo">${logo()}</div><h2 id="modal-title">${register ? "Пациентті тіркеу" : "Жүйеге қош келдіңіз"}</h2><p>${register ? "Жеке кабинет ашып, дәрігерге жазылыңыз." : "Жеке кабинетіңізге кіру үшін деректерді енгізіңіз."}</p><div class="segmented dialog-tabs"><button data-action="login-tab" class="${register ? "" : "active"}">Кіру</button><button data-action="register-tab" class="${register ? "active" : ""}">Тіркелу</button></div><form id="${register ? "register-form" : "login-form"}" method="post">${register ? '<div class="form-field"><label for="auth-name">Аты-жөніңіз</label><input id="auth-name" name="name" autocomplete="name" minlength="2" maxlength="100" required></div>' : ""}<div class="form-field"><label for="auth-login">Логин</label><input id="auth-login" name="login" autocomplete="username" minlength="3" maxlength="40" pattern="[a-zA-Z0-9_.-]+" required></div><div class="form-field"><label for="auth-password">Құпиясөз</label><input id="auth-password" name="password" type="password" autocomplete="${register ? "new-password" : "current-password"}" ${register ? 'minlength="10"' : ""} maxlength="128" required></div>${register ? '<p class="form-help">Кемінде 10 таңба. Бұл форма тек пациент есебін ашады.</p>' : ""}<div class="form-error" role="alert"></div><button class="button wide" type="submit">${register ? "Тіркелу" : "Кіру"} ${icon("arrow")}</button></form>${demo && !register ? `<div class="demo-accounts"><p><strong>Оқу ортасын тексеру:</strong> рөлді таңдап, «Кіру» батырмасын басыңыз. Құпиясөз: <code>DemoPass2026!</code></p><div class="row"><button class="button secondary compact" data-action="demo-account" data-login="patient">Пациент</button><button class="button secondary compact" data-action="demo-account" data-login="doctor">Дәрігер</button><button class="button secondary compact" data-action="demo-account" data-login="admin">Әкімші</button></div></div>` : ""}`,
  );
}
function bookingModal(id) {
  const doctors = state.users.filter((u) => u.role === "DOCTOR" && u.active);
  if (!doctors.length) {
    toast("Әкімші алдымен дәрігер қоссын.", true);
    return;
  }
  showModal(
    `<h2 id="modal-title">Қабылдауға жазылу</h2><p>Дәрігерді, күнді және бос уақытты таңдаңыз.</p><form id="booking-form" method="post">${
      state.user.role === "ADMIN"
        ? `<div class="form-field"><label for="booking-patient">Пациент</label><select id="booking-patient" name="patientId" required>${options(
            state.users.filter((u) => u.role === "PATIENT" && u.active),
            (u) => u.id,
            (u) => u.name,
          )}</select></div>`
        : ""
    }<div class="form-field"><label for="booking-doctor">Дәрігер</label><select id="booking-doctor" name="doctorId" required>${options(
      doctors,
      (d) => d.id,
      (d) => d.name + " · " + names[d.specialty],
      id || doctors[0].id,
    )}</select></div><div class="form-field"><label for="booking-date">Күні</label><select id="booking-date" required></select></div><div class="form-field"><label>Бос уақыттар</label><div class="slot-list" id="booking-slots"></div><input type="hidden" id="booking-slot" name="slot"></div><p class="form-help">Жазылған дәрігерге медициналық картаңызды қарауға рұқсат беріледі.</p><div class="form-error" role="alert"></div><button class="button wide" type="submit" id="booking-submit">Жазылуды растау</button></form>`,
  );
  updateBookingDates();
}
function updateBookingDates() {
  const slots =
    state.schedules.find(
      (s) => s.doctorId === Number($("#booking-doctor").value),
    )?.workSlots || [];
  const days = [...new Set(slots.map((s) => s.slice(0, 10)))];
  $("#booking-date").innerHTML = options(
    days,
    (d) => d,
    (d) => dateLabel(d),
  );
  updateBookingSlots();
}
function updateBookingSlots() {
  $("#booking-slot").value = "";
  const slots =
    state.schedules
      .find((s) => s.doctorId === Number($("#booking-doctor").value))
      ?.workSlots.filter((s) => s.startsWith($("#booking-date").value)) || [];
  $("#booking-slots").innerHTML = slots.length
    ? slots
        .map(
          (s) =>
            `<button class="slot-button" type="button" data-action="choose-slot" data-slot="${s}" aria-pressed="false">${timeLabel(s)}</button>`,
        )
        .join("")
    : empty("Бұл дәрігерде бос уақыт жоқ. Басқа дәрігерді таңдаңыз.", "clock");
  $("#booking-submit").disabled = !slots.length;
}
function visitModal(id) {
  const a = state.appointments.find((a) => a.id === +id);
  if (!a) return;
  showModal(
    `<h2 id="modal-title">Қабылдауды аяқтау</h2><p>${esc(personName(a.patientId))} · ${dateLabel(a.dateTime)}</p><form id="visit-form" method="post"><input name="appointmentId" type="hidden" value="${a.id}"><div class="form-field"><label for="diagnosis">Диагноз</label><textarea id="diagnosis" name="diagnosis" minlength="2" maxlength="2000" required placeholder="Қабылдау қорытындысы"></textarea></div><div class="form-field"><label for="treatment">Тағайындалған ем</label><textarea id="treatment" name="treatment" minlength="2" maxlength="4000" required placeholder="Дәрігер тағайындауы"></textarea></div><p class="form-help">Сақталғаннан кейін қабылдау аяқталып, пациент кезектен алынады.</p><div class="form-error" role="alert"></div><button type="submit" class="button wide">Нәтижені сақтау ${icon("check")}</button></form>`,
  );
}
function addUserModal() {
  showModal(
    `<h2 id="modal-title">Пайдаланушы қосу</h2><p>Рөл мен бастапқы құпиясөзді белгілеңіз.</p><form id="user-form" method="post"><div class="form-field"><label for="user-name">Аты-жөні</label><input id="user-name" name="name" minlength="2" maxlength="100" required></div><div class="form-grid"><div class="form-field"><label for="user-login">Логин</label><input id="user-login" name="login" minlength="3" maxlength="40" pattern="[a-zA-Z0-9_.-]+" required></div><div class="form-field"><label for="user-role">Рөл</label><select id="user-role" name="role"><option value="PATIENT">Пациент</option><option value="DOCTOR">Дәрігер</option><option value="ADMIN">Әкімші</option></select></div></div><div class="form-field" id="specialty-field" hidden><label for="user-specialty">Мамандық</label><select name="specialty" id="user-specialty">${["THERAPIST", "CARDIOLOGIST", "PEDIATRICIAN", "NEUROLOGIST"].map((s) => `<option value="${s}">${names[s]}</option>`).join("")}</select></div><div class="form-field"><label for="user-password">Бастапқы құпиясөз</label><input name="password" id="user-password" type="password" autocomplete="new-password" minlength="10" maxlength="128" required></div><div class="form-error" role="alert"></div><button class="button wide" type="submit">Пайдаланушыны сақтау</button></form>`,
  );
}
function confirmAction(title, text, action, attrs) {
  showModal(
    `<h2 id="modal-title">${title}</h2><p>${esc(text)}</p><div class="dialog-actions"><button class="button danger" data-action="${action}" ${attrs}>Растау</button><button class="button secondary" data-action="close-modal">Жабу</button></div>`,
  );
}
function renderSimulation() {
  const el = $("#simulation-list");
  if (!el) return;
  let entries = [
    { name: "Мұхамеджан", time: "09:00", priority: 2 },
    { name: "Амир", time: "09:05", priority: 2 },
    { name: "Данияр", time: "09:10", priority: 2 },
    { name: "Айдос", time: "09:15", priority: 1 },
  ].filter((e) => !simulationCalled.includes(e.name));
  if (simulationMode === "priority")
    entries.sort(
      (a, b) => a.priority - b.priority || a.time.localeCompare(b.time),
    );
  el.innerHTML = entries.length
    ? entries
        .map(
          (e, i) =>
            `<div class="queue-card ${e.priority === 1 ? "urgent" : ""}"><span class="index">0${i + 1}</span>${avatar(e.name, e.priority === 1 ? "orange" : "")}<div class="queue-name"><strong>${e.name}</strong><small>${e.time}</small></div><span class="pill ${e.priority === 1 ? "orange" : "gray"}">${e.priority === 1 ? "Шұғыл" : "Жоспарлы"}</span></div>`,
        )
        .join("")
    : empty("Барлық пациент қабылдауға шақырылды.", "check");
  document.querySelectorAll('[data-action="simulation-mode"]').forEach((b) => {
    b.classList.toggle("active", b.dataset.mode === simulationMode);
    b.setAttribute("aria-pressed", String(b.dataset.mode === simulationMode));
  });
  $("#simulation-note").textContent = simulationCalled.length
    ? "Шақырылды: " + simulationCalled.join(" → ")
    : simulationMode === "priority"
      ? "Айдос кейін келгенімен, бірінші қабылданады."
      : "FIFO кезінде Айдос төртінші орында қалады.";
  const button = $('[data-action="simulation-next"]');
  if (button) button.disabled = !entries.length;
  return entries;
}
async function mutate(path, data, message) {
  if (busy) return;
  busy = true;
  try {
    await api(path, data);
    closeModal();
    await refresh();
    toast(message);
  } catch (e) {
    toast(e.message, true);
  } finally {
    busy = false;
  }
}
document.addEventListener("click", async (e) => {
  const b = e.target.closest("[data-action]");
  if (!b) return;
  const a = b.dataset.action;
  if (b.tagName === "A") e.preventDefault();
  try {
    if (a === "home") {
      if (state) {
        page = "dashboard";
        renderApp();
      } else window.scrollTo({ top: 0, behavior: "smooth" });
    } else if (a === "open-login" || a === "login-tab") loginModal(false);
    else if (a === "register-tab") loginModal(true);
    else if (a === "close-modal") closeModal();
    else if (a === "demo-account") {
      $("#auth-login").value = b.dataset.login;
      $("#auth-password").value = "DemoPass2026!";
      $('#login-form button[type="submit"]').focus();
    } else if (a === "page") {
      page = b.dataset.page;
      renderApp();
      window.scrollTo(0, 0);
    } else if (a === "menu") $("#sidebar").classList.toggle("open");
    else if (a === "refresh") {
      await refresh();
      toast("Деректер жаңартылды.");
    } else if (a === "logout") {
      await api("logout", {});
      state = null;
      csrf = "";
      recordPatient = "";
      selectedDoctor = "";
      renderPublic();
    } else if (a === "book") bookingModal(b.dataset.id);
    else if (a === "choose-slot") {
      $("#booking-slot").value = b.dataset.slot;
      document.querySelectorAll(".slot-button").forEach((s) => {
        s.classList.toggle("selected", s === b);
        s.setAttribute("aria-pressed", String(s === b));
      });
    } else if (a === "checkin")
      await mutate(
        "check-in",
        { id: Number(b.dataset.id) },
        "Кезекке қосылдыңыз.",
      );
    else if (a === "cancel")
      confirmAction(
        "Жазылудан бас тарту",
        "Қабылдау босатылып, кезектегі талон алынады.",
        "confirm-cancel",
        `data-id="${b.dataset.id}"`,
      );
    else if (a === "confirm-cancel")
      await mutate(
        "cancel",
        { id: Number(b.dataset.id) },
        "Жазылу тоқтатылды.",
      );
    else if (a === "next")
      await mutate("next", {}, "Келесі пациент қабылдауға шақырылды.");
    else if (a === "visit") visitModal(b.dataset.id);
    else if (a === "open-record") {
      recordPatient = b.dataset.id;
      page = "records";
      renderApp();
    } else if (a === "add-user") addUserModal();
    else if (a === "specialty") {
      const d = person(b.dataset.id);
      showModal(
        `<h2 id="modal-title">Мамандықты өзгерту</h2><p>${esc(d.name)}</p><form id="specialty-form" method="post"><input type="hidden" name="id" value="${d.id}"><div class="form-field"><label for="edit-specialty">Мамандық</label><select id="edit-specialty" name="specialty">${["THERAPIST", "CARDIOLOGIST", "PEDIATRICIAN", "NEUROLOGIST"].map((s) => `<option value="${s}" ${d.specialty === s ? "selected" : ""}>${names[s]}</option>`).join("")}</select></div><div class="form-error" role="alert"></div><button class="button wide" type="submit">Сақтау</button></form>`,
      );
    } else if (a === "active")
      confirmAction(
        "Есептік жазбаны өзгерту",
        personName(b.dataset.id) +
          " — " +
          (b.dataset.active === "true" ? "белсендіру" : "бұғаттау"),
        "confirm-active",
        `data-id="${b.dataset.id}" data-active="${b.dataset.active}"`,
      );
    else if (a === "confirm-active")
      await mutate(
        "user-active",
        { id: Number(b.dataset.id), active: b.dataset.active === "true" },
        "Пайдаланушы күйі жаңартылды.",
      );
    else if (a === "remove-slot")
      await mutate(
        "remove-slot",
        { doctorId: Number(b.dataset.id), slot: b.dataset.slot },
        "Бос уақыт алынып тасталды.",
      );
    else if (a === "diagram")
      showModal(
        `<h2 id="modal-title">${esc(b.dataset.title)} диаграммасы</h2><p>Авторлар ұсынған түпнұсқа UML.</p><img src="diagrams/${esc(b.dataset.file)}" alt="${esc(b.dataset.title)} диаграммасы"><a class="text-button spacer-top" href="diagrams/${esc(b.dataset.file)}" target="_blank" rel="noopener">Түпнұсқа өлшемінде ашу ${icon("expand")}</a>`,
        true,
      );
    else if (a === "simulation-mode") {
      simulationMode = b.dataset.mode;
      simulationCalled = [];
      renderSimulation();
    } else if (a === "simulation-next") {
      const list = renderSimulation();
      if (list.length) simulationCalled.push(list[0].name);
      renderSimulation();
    } else if (a === "simulation-reset") {
      simulationCalled = [];
      renderSimulation();
    }
  } catch (err) {
    toast(err.message, true);
  }
});
document.addEventListener("submit", async (e) => {
  const f = e.target;
  if (!f.id) return;
  e.preventDefault();
  if (busy) return;
  const data = Object.fromEntries(new FormData(f)),
    error = f.querySelector(".form-error"),
    button = f.querySelector('button[type="submit"]');
  if (error) error.textContent = "";
  if (f.id === "booking-form" && !data.slot) {
    error.textContent = "Бос уақытты таңдаңыз.";
    return;
  }
  busy = true;
  if (button) button.disabled = true;
  try {
    if (f.id === "login-form") {
      const r = await api("login", data);
      csrf = r.csrf;
      page = "dashboard";
      closeModal();
      await refresh();
    } else if (f.id === "register-form") {
      await api("register", data);
      loginModal();
      $("#auth-login").value = data.login;
      toast("Тіркелдіңіз. Енді жүйеге кіріңіз.");
    } else {
      const paths = {
        "booking-form": "appointments",
        "visit-form": "visits",
        "user-form": "users",
        "schedule-form": "schedules",
        "specialty-form": "specialty",
      };
      if (paths[f.id]) {
        await api(paths[f.id], data);
        closeModal();
        await refresh();
        toast("Деректер сақталды.");
      }
    }
  } catch (err) {
    if (error && document.contains(error)) error.textContent = err.message;
    else toast(err.message, true);
  } finally {
    busy = false;
    if (button) button.disabled = false;
  }
});
document.addEventListener("change", async (e) => {
  const el = e.target;
  try {
    if (el.id === "booking-doctor") updateBookingDates();
    if (el.id === "booking-date") updateBookingSlots();
    if (el.id === "record-patient") {
      recordPatient = el.value;
      renderPage();
    }
    if (el.id === "queue-doctor") {
      selectedDoctor = el.value;
      renderPage();
    }
    if (el.id === "schedule-doctor") {
      selectedDoctor = el.value;
      renderPage();
    }
    if (el.id === "user-role")
      $("#specialty-field").hidden = el.value !== "DOCTOR";
    if (el.id === "status-filter") filterAppointments();
    if (el.dataset.triage)
      await mutate(
        "triage",
        { id: Number(el.dataset.triage), urgency: el.value },
        "Басымдық жаңартылды.",
      );
  } catch (err) {
    toast(err.message, true);
  }
});
function filterAppointments() {
  const q = $("#appointment-search")?.value.toLowerCase() || "",
    s = $("#status-filter")?.value || "";
  let found = 0;
  document.querySelectorAll("tr[data-search]").forEach((r) => {
    r.hidden = !(
      r.dataset.search.includes(q) &&
      (!s || r.dataset.status === s)
    );
    if (!r.hidden) found++;
  });
  if ($("#filter-empty")) $("#filter-empty").hidden = found > 0;
}
document.addEventListener("input", (e) => {
  if (e.target.id === "appointment-search") filterAppointments();
});
modal.addEventListener("click", (e) => {
  if (e.target === modal) {
    const r = modal.getBoundingClientRect();
    if (
      e.clientX < r.left ||
      e.clientX > r.right ||
      e.clientY < r.top ||
      e.clientY > r.bottom
    )
      closeModal();
  }
});
async function init() {
  try {
    const health = await api("health");
    serverMode = health.mode === "java";
    demo = health.demo;
    try {
      await refresh(false);
    } catch (e) {
      if (e.status !== 401) throw e;
    }
  } catch {
    serverMode = false;
  }
  renderApp();
}
init();
setInterval(async () => {
  if (
    !state ||
    busy ||
    modal.open ||
    document.hidden ||
    document.activeElement?.closest("form") ||
    ["records", "project", "appointments", "schedules"].includes(page)
  )
    return;
  try {
    await refresh();
  } catch (e) {
    if (e.status === 401) {
      state = null;
      renderPublic();
      toast("Сессия аяқталды. Қайта кіріңіз.", true);
    }
  }
}, 15000);
