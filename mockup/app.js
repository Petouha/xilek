import { closeOnBackdrop } from "./lib/diode.js";
import { digits, format, parse, setMoneyStyle } from "./lib/money.js";

setMoneyStyle({ prefix: "", suffix: "\u00a0€", group: "\u00a0", decimal: "," });

const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const DAY = 86400000;
// The mockup lives on December 22, 2026, so that its numbers stay right whatever day it is opened.
const TODAY = "2026-12-22";
const time = (iso) => Date.parse(`${iso}T12:00:00Z`);
const show = (iso, options = { day: "numeric", month: "long" }) => new Date(time(iso)).toLocaleDateString("fr-FR", { timeZone: "UTC", ...options });
const between = (a, b) => Math.round((time(b) - time(a)) / DAY);
const SAVINGS = "eco";

const demo = () => ({
  theme: "dark",
  savedBefore: 109000,
  month: { name: "Janvier", start: "2026-12-21", next: "2027-01-27", budget: 200000 },
  classes: [
    { id: "charges", name: "Charges", dot: "⌂", limit: 0, tags: ["Loyer", "Forfait mobile", "Navigo"] },
    { id: "quotidien", name: "Quotidien", dot: "◡", limit: 40000, tags: ["Courses", "Pharmacie", "Maison"] },
    { id: "loisirs", name: "Loisirs", dot: "☼", limit: 0, tags: ["Restos", "Sorties", "Shopping", "Voyages", "Abonnements"] },
    { id: "imprevus", name: "Imprévus", dot: "⚡", limit: 0, tags: ["Santé", "Réparation", "Cadeau", "Administratif"] },
    { id: SAVINGS, name: "Économies", dot: "◈", limit: 0, tags: ["Épargne", "Vacances"] },
  ],
  // What comes back every month, offered on payday.
  habits: [{ cls: "charges", tag: "Loyer", cents: 60000 }, { cls: "charges", tag: "Forfait mobile", cents: 1200 }, { cls: "charges", tag: "Navigo", cents: 9000 }, { cls: SAVINGS, tag: "Épargne", cents: 15000 }],
  // kind: out (expense), in (money received), take (withdrawn from savings)
  moves: [
    { id: 1, kind: "out", cls: "charges", tag: "Loyer", cents: 60000, date: "2026-12-21", note: "" },
    { id: 2, kind: "out", cls: "charges", tag: "Forfait mobile", cents: 1200, date: "2026-12-21", note: "" },
    { id: 3, kind: "out", cls: "charges", tag: "Navigo", cents: 9000, date: "2026-12-21", note: "" },
    { id: 4, kind: "out", cls: SAVINGS, tag: "Épargne", cents: 15000, date: "2026-12-21", note: "" },
    { id: 5, kind: "out", cls: "quotidien", tag: "Courses", cents: 6180, date: "2026-12-21", note: "" },
    { id: 6, kind: "out", cls: "imprevus", tag: "Cadeau", cents: 4500, date: "2026-12-22", note: "Noël" },
    { id: 7, kind: "out", cls: "loisirs", tag: "Restos", cents: 1450, date: "2026-12-22", note: "midi avec l'équipe" },
  ],
  latest: 7,
});

const KEY = "xilek-maquette-2";
let data = demo();
try { data = JSON.parse(localStorage.getItem(KEY)) ?? data; } catch {}
let view = { name: "month" };
let draft = null;
let before = null;
let pay = null;
const copy = () => structuredClone(data);
const save = () => { try { localStorage.setItem(KEY, JSON.stringify(data)); } catch {} };

// ---- computations ----
const cls = (id) => data.classes.find((c) => c.id === id);
const sum = (moves) => moves.reduce((total, m) => total + m.cents, 0);
const habit = (id, tag) => data.habits.find((h) => h.cls === id && h.tag === tag);
const movesOf = (id, tag) => data.moves.filter((m) => m.kind === "out" && m.cls === id && m.tag === tag);
const spentIn = (id) => sum(data.moves.filter((m) => m.kind === "out" && m.cls === id));
function totals() {
  const of = (kind) => sum(data.moves.filter((m) => m.kind === kind));
  const total = data.month.budget + of("in") + of("take");
  const reserved = data.classes.reduce((r, c) => r + (c.limit ? Math.max(0, c.limit - spentIn(c.id)) : 0), 0);
  const last = data.moves.find((m) => m.id === data.latest && m.kind === "out");
  const spent = of("out");
  const days = Math.max(1, between(TODAY, data.month.next));
  const left = total - spent - reserved;
  return { total, reserved, spent, latest: last?.cents ?? 0, left, days, saved: data.savedBefore + spentIn(SAVINGS) - of("take") };
}

// ---- parts of screens ----
const back = (title, to = "month") => `<header class="head back"><button type="button" class="diode-icon-button" aria-label="Retour" data-go="${to}"><diode-icon name="chevron-left"></diode-icon></button><h1 class="diode-title">${esc(title)}</h1></header>`;
const sign = (m) => (m.kind === "out" ? "" : "+ ") + format(m.cents);
function moveRow(m, withClass = true) {
  const title = m.kind === "in" ? "Argent reçu" : m.kind === "take" ? "Retiré des économies" : m.tag || cls(m.cls).name;
  const under = [withClass && m.kind === "out" && m.tag ? cls(m.cls).name : "", m.note].filter(Boolean).join(", ");
  return `<button type="button" class="diode-row" data-edit="${m.id}"><span class="what">${esc(title)}${under ? `<small>${esc(under)}</small>` : ""}</span><b>${sign(m)}</b></button>`;
}
function byDay(moves, withClass) {
  const days = [...new Set(moves.map((m) => m.date))].sort().reverse();
  return days.map((d) => `<p class="diode-support label">${d === TODAY ? "Aujourd'hui" : show(d, { weekday: "long", day: "numeric", month: "long" })}</p><section class="diode-list">${moves.filter((m) => m.date === d).sort((a, b) => b.id - a.id).map((m) => moveRow(m, withClass)).join("")}</section>`).join("");
}
const legend = `<ul class="diode-legend"><li><i></i>Libre</li><li><i data-tone="dim"></i>Réservé</li><li><i data-tone="signal"></i>Dernier ajout</li><li><i data-tone="unlit"></i>Dépensé</li></ul>`;

const views = {
  month() {
    const t = totals(), m = data.month, over = t.left < 0;
    const length = Math.max(1, between(m.start, m.next)), day = Math.min(length, between(m.start, TODAY) + 1);
    return `<header class="head"><h1 class="diode-title">${esc(m.name)}</h1><p class="diode-support">Payé le ${show(m.start)}</p></header>
    <div class="diode-tiles">
      <section class="diode-tile diode-tile--banner ${over ? "" : "diode-tile--now"}">
        <div class="left"><diode-dots large class="${over ? "diode-over" : ""}" text="${digits(Math.abs(t.left))}" label="${format(Math.abs(t.left))}"></diode-dots><p class="diode-body">${over ? "de trop" : "à dépenser"} sur ${format(t.total)}</p></div>
        <diode-grid total="${t.total}" unlit="${t.spent - t.latest}" signal="${t.latest}" dim="${t.reserved}" label="${format(t.spent)} dépensés, ${format(t.reserved)} réservés"></diode-grid>${over ? "" : legend}
      </section>
      <button type="button" class="diode-tile diode-tile--dial" data-do="paid"><diode-dial value="${day}" total="${length}" figure="${t.days}" text="jours" label="${t.days} jours avant la paie, prévue le ${show(m.next)}. Je suis payé"></diode-dial></button>
      <button type="button" class="diode-tile diode-tile--square" data-go="class" data-id="${SAVINGS}"><diode-dots text="Économies"></diode-dots><span><span class="diode-title">${format(t.saved)}</span><br><span class="diode-support">+ ${format(spentIn(SAVINGS))} ce mois-ci</span></span></button>
    </div>
    <section class="diode-list">${data.classes.filter((c) => c.id !== SAVINGS).map((c) => {
      const used = spentIn(c.id);
      return `<button type="button" class="diode-row" data-go="class" data-id="${c.id}" style="padding-block:16px"><diode-dots text="${c.dot}" label=""></diode-dots><span class="group-body"><span><span>${esc(c.name)}</span><b>${format(used)}</b></span>${c.limit ? `<diode-meter progress="${used / c.limit}"></diode-meter><small class="${used > c.limit ? "diode-error" : "diode-support"}" style="padding:0">${used > c.limit ? `Dépassé de ${format(used - c.limit)}` : `Encore ${format(c.limit - used)} sur ${format(c.limit)}`}</small>` : ""}</span></button>`;
    }).join("")}</section>
    <div class="label"><h2 class="diode-heading">Derniers mouvements</h2><button type="button" class="link" data-go="all">Tout voir</button></div>
    <section class="diode-list">${[...data.moves].sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id).slice(0, 4).map((x) => moveRow(x)).join("") || '<p class="diode-row empty">Rien pour l\'instant. Touche + pour commencer.</p>'}</section>`;
  },
  all: () => back("Mouvements") + (byDay(data.moves, true) || '<p class="empty">Rien pour l\'instant.</p>'),
  class({ id }) {
    const c = cls(id), eco = id === SAVINGS, used = spentIn(id), t = totals();
    const moves = data.moves.filter((m) => (m.kind === "out" && m.cls === id) || (eco && m.kind === "take"));
    return back(c.name) + `<div class="big"><p class="diode-display">${format(eco ? t.saved : used)}</p><p class="diode-support">${eco ? `${format(data.savedBefore)} au début du mois` : c.limit ? (used > c.limit ? `Enveloppe dépassée de ${format(used - c.limit)}` : `Encore ${format(c.limit - used)} sur ${format(c.limit)}`) : "dépensés ce mois-ci"}</p></div>
    ${eco ? `<div class="two"><button type="button" class="diode-button" data-do="add" data-cls="${SAVINGS}">Mettre de côté</button><button type="button" class="diode-button diode-button--quiet" data-do="take">Retirer</button></div>` : `<section class="diode-list"><button type="button" class="diode-row" data-do="limit"><span>Enveloppe</span><b>${c.limit ? format(c.limit) : "Aucune"}</b></button></section>`}
    <p class="diode-support label">Lignes</p>
    <section class="diode-list">${c.tags.map((tag) => {
      const cents = sum(moves.filter((m) => m.kind === "out" && m.tag === tag));
      return `<button type="button" class="diode-row ${cents ? "" : "diode-row--todo"}" data-do="open-tag" data-tag="${esc(tag)}"><span class="what">${esc(tag)}${habit(id, tag) ? "<small>Chaque mois</small>" : ""}</span><b>${cents ? format(cents) : "Rien"}</b></button>`;
    }).join("")}<button type="button" class="diode-row diode-row--todo" data-do="tag-sheet"><diode-icon name="plus" style="width:20px"></diode-icon><span>Nouvelle ligne</span></button></section>
    ${byDay(moves.filter((m) => m.kind === "take" || !c.tags.includes(m.tag)), false)}`;
  },
  settings() {
    const t = totals();
    return back("Réglages") + `<section class="diode-list"><button type="button" class="diode-row" data-do="paid"><span class="what">Je suis payé<small>Ferme ${esc(data.month.name)} et commence le mois suivant</small></span><diode-icon name="chevron-right"></diode-icon></button></section>
    <section class="diode-list"><label class="diode-row"><span>Thème clair</span><input type="checkbox" role="switch" class="diode-switch" id="light" ${data.theme === "light" ? "checked" : ""}></label></section>
    <p class="diode-support label">Le widget de l'écran d'accueil</p>
    <div class="diode-tiles"><div class="diode-tile diode-tile--banner widget"><div class="left"><diode-dots text="${digits(Math.abs(t.left))}" label="${format(t.left)}"></diode-dots><p class="diode-support">${esc(data.month.name)}, ${t.days} jours</p></div><button type="button" class="diode-icon-button" aria-label="Ajouter" data-do="add"><diode-icon name="plus"></diode-icon></button></div></div>
    <p class="diode-support label">La maquette</p>
    <section class="diode-list"><button type="button" class="diode-row" data-do="reset"><span>Remettre l'exemple de départ</span><diode-icon name="restart"></diode-icon></button></section>`;
  },
  paid() {
    const free = pay.budget - pay.habits.reduce((r, h) => r + (h.on ? h.cents : 0), 0);
    return back("Je suis payé", pay.from) + `<button type="button" class="amount big" data-do="pay-amount"><span class="diode-display">${format(pay.budget)}</span><span class="diode-support">Touche pour changer le montant</span></button>
    <div class="diode-field"><label for="p-name">Nom du mois</label><input id="p-name" class="diode-input" data-pay="name" value="${esc(pay.name)}" autocomplete="off"></div>
    <div class="two"><div class="diode-field"><label for="p-start">Payé le</label><input id="p-start" type="date" class="diode-input" data-pay="start" value="${pay.start}"></div><div class="diode-field"><label for="p-next">Prochaine paie, vers le</label><input id="p-next" type="date" class="diode-input" data-pay="next" value="${pay.next}"></div></div>
    <p class="diode-support label">Ce qui revient chaque mois, déduit tout de suite</p>
    <section class="diode-list">${pay.habits.map((h, i) => `<label class="diode-row"><input type="checkbox" class="diode-check" data-habit="${i}" ${h.on ? "checked" : ""}><span>${esc(h.tag)}</span><input class="cents" inputmode="decimal" aria-label="Montant de ${esc(h.tag)}" data-habit-cents="${i}" value="${format(h.cents)}"></label>`).join("")}</section>
    <p class="diode-body" style="padding:8px 6px">Il te restera <b style="font-weight:500">${format(free)}</b>.</p>
    <button type="button" class="diode-button diode-button--primary diode-button--wide" data-do="start-month" ${pay.budget > 0 ? "" : "disabled"}>Commencer ${esc(pay.name.toLowerCase())}</button>`;
  },
};

function draw(keepScroll = false) {
  const y = keepScroll ? scrollY : 0;
  document.documentElement.dataset.theme = data.theme;
  $("view").innerHTML = views[view.name](view);
  const current = (name) => (view.name === name ? 'aria-current="page"' : "");
  $("bar").innerHTML = view.name === "paid" ? "" : `<nav class="diode-glass" aria-label="Navigation"><button type="button" class="diode-icon-button" aria-label="Le mois" data-go="month" ${current("month")}><diode-icon name="home"></diode-icon></button><button type="button" class="diode-icon-button" aria-label="Réglages" data-go="settings" ${current("settings")}><diode-icon name="settings"></diode-icon></button></nav><button type="button" class="diode-icon-button" aria-label="Ajouter" data-do="add" data-cls="${view.name === "class" ? view.id : ""}"><diode-icon name="plus"></diode-icon></button>`;
  $("undo").hidden = !before;
  if (before) $("undo").firstElementChild.textContent = before.text;
  scrollTo(0, y);
}
function go(next) { view = next; before = null; draw(); }
function change(text, edit) {
  const old = copy();
  edit();
  save();
  before = text ? { data: old, text } : null;
  draw(true);
}

// ---- sheet: amount, then category, then details ----
const sheetHead = (title, step) => `<header><span>${esc(title)}</span>${step ? `<button type="button" class="diode-icon-button" aria-label="Étape précédente" data-step="${step}" style="margin-left:auto"><diode-icon name="chevron-left"></diode-icon></button>` : ""}<button type="button" class="diode-icon-button" aria-label="Fermer" data-do="close"><diode-icon name="close"></diode-icon></button></header>`;
const steps = {
  amount() {
    const income = draft.kind === "in";
    return sheetHead(draft.line ? draft.name : draft.id ? "Changer le montant" : draft.kind === "take" ? "Retirer des économies" : draft.purpose ?? "Ajouter") +
      (draft.id || draft.kind === "take" || draft.purpose || draft.cls ? "" : `<fieldset class="diode-segmented" aria-label="Sens"><label><input type="radio" name="kind" value="out" ${income ? "" : "checked"}>Dépense</label><label><input type="radio" name="kind" value="in" ${income ? "checked" : ""}>Argent reçu</label></fieldset>`) +
      `<p class="diode-display" id="typed" role="status"></p><diode-keypad erase="Effacer" decimal="Virgule" value="${draft.typed}"></diode-keypad><button type="button" class="diode-button diode-button--primary" id="next" data-do="next">${draft.purpose || draft.id || draft.line ? "Valider" : "Continuer"}</button>`;
  },
  class: () => sheetHead(`${format(draft.cents)}, pour quoi ?`, "amount") + `<div class="classes">${data.classes.map((c) => `<button type="button" data-pick="${c.id}"><diode-dots text="${c.dot}" label=""></diode-dots>${esc(c.name)}</button>`).join("")}</div>`,
  details() {
    const c = draft.kind === "out" ? cls(draft.cls) : null;
    const title = c ? c.name : draft.kind === "in" ? "Argent reçu" : "Retirer des économies";
    return sheetHead(title, draft.id ? "" : draft.fixed || !c ? "amount" : "class") + `<button type="button" class="amount diode-display" data-step="amount" aria-label="Changer le montant, ${format(draft.cents)}">${format(draft.cents)}</button>` +
      (c ? `<fieldset class="diode-chips" aria-label="Tag, facultatif">${c.tags.map((tag) => `<label class="diode-chip"><input type="radio" name="tag" value="${esc(tag)}" ${tag === draft.tag ? "checked" : ""}>${esc(tag)}</label>`).join("")}<button type="button" class="diode-button diode-button--quiet" style="min-height:48px;padding:10px 18px" data-do="new-tag"><diode-icon name="plus" style="width:18px;height:18px"></diode-icon>Tag</button></fieldset><div class="diode-field" id="new-tag" hidden><label for="tag-name">Nouveau tag pour ${esc(c.name)}</label><input id="tag-name" class="diode-input sheet-input" maxlength="24" autocomplete="off" enterkeyhint="done"></div>` : "") +
      `<div class="diode-field"><label for="note">Note, facultative</label><input id="note" class="diode-input sheet-input" maxlength="80" autocomplete="off" value="${esc(draft.note)}"></div><div class="diode-field"><label for="date">Date</label><input id="date" type="date" class="diode-input sheet-input" value="${draft.date}" max="${TODAY}"></div>
      <button type="button" class="diode-button diode-button--primary" data-do="commit">${draft.id ? "Enregistrer" : "Ajouter"}</button>${draft.id ? '<button type="button" class="diode-button diode-button--danger" data-do="delete">Supprimer</button>' : ""}`;
  },
  line() {
    const moves = movesOf(draft.cls, draft.old).sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id);
    const several = moves.length > 1;
    return sheetHead(cls(draft.cls).name) + (several
      ? `<p class="diode-display">${format(sum(moves))}</p><section class="diode-list sheet-list">${moves.map((m) => `<button type="button" class="diode-row" data-edit="${m.id}"><span class="what">${show(m.date)}${m.note ? `<small>${esc(m.note)}</small>` : ""}</span><b>${format(m.cents)}</b></button>`).join("")}</section>`
      : `<button type="button" class="amount" data-step="amount"><span class="diode-display">${format(draft.cents)}</span><br><span class="diode-support">Touche pour changer le montant</span></button>`) +
      `<div class="diode-field"><label for="line-name">Nom</label><input id="line-name" class="diode-input sheet-input" maxlength="24" autocomplete="off" value="${esc(draft.name)}"></div>
      <section class="diode-list sheet-list"><label class="diode-row"><span>Revient chaque mois</span><input type="checkbox" role="switch" class="diode-switch" id="line-habit" ${draft.habit ? "checked" : ""}></label></section>
      <button type="button" class="diode-button diode-button--primary" data-do="save-line">Enregistrer</button>
      <div class="two"><button type="button" class="diode-button" data-do="add-to-line">Ajouter</button><button type="button" class="diode-button diode-button--danger" data-do="drop-tag">Supprimer</button></div>`;
  },
  tag: () => sheetHead("Nouvelle ligne") + `<div class="diode-field"><label for="tag-name">Nom, dans ${esc(cls(view.id).name)}</label><input id="tag-name" class="diode-input sheet-input" maxlength="24" autocomplete="off" enterkeyhint="done"></div><button type="button" class="diode-button diode-button--primary" data-do="save-tag">Ajouter</button>`,
};
function step(name) {
  if (name === "amount" && draft.cents) draft.typed = digits(draft.cents).replace(/\s/g, "");
  draft.step = name;
  $("sheet").setAttribute("aria-label", "Ajouter");
  $("sheet").innerHTML = steps[name]();
  if (name === "amount") typed();
  if (!$("sheet").open) {
    $("sheet").showModal();
    // Otherwise the focus goes to the close button, with its outline.
    $("sheet").focus();
  }
}
function typed() {
  $("typed").textContent = `${draft.typed || "0"}\u00a0€`;
  $("next").disabled = !(parse(draft.typed) > 0) && draft.purpose !== "Enveloppe" && !draft.line;
}
const open = (extra = {}) => { before = null; $("undo").hidden = true; draft = { kind: "out", cls: "", tag: "", note: "", date: TODAY, cents: 0, typed: "", ...extra }; step("amount"); };
function addTag(name) {
  const clean = name.trim();
  const c = cls(draft?.cls || view.id);
  if (!clean) return "";
  const known = c.tags.find((t) => t.toLowerCase() === clean.toLowerCase());
  if (!known) c.tags.push(clean);
  save();
  return known ?? clean;
}
function takeNewTag() {
  const input = $("tag-name");
  if (draft.step === "details" && input && !$("new-tag").hidden && input.value.trim()) draft.tag = addTag(input.value);
}

const actions = {
  add: ({ cls: id }) => open(id ? { cls: id, fixed: true } : {}),
  take: () => open({ kind: "take", fixed: true }),
  close: () => $("sheet").close(),
  undo() { data = before.data; before = null; save(); draw(true); },
  next() {
    const cents = parse(draft.typed) ?? 0;
    if (draft.purpose === "Enveloppe") { $("sheet").close(); change("Enveloppe modifiée", () => { cls(view.id).limit = cents; }); return; }
    if (draft.purpose) { pay.budget = cents; $("sheet").close(); draw(true); return; }
    draft.cents = cents;
    if (draft.line) return step("line");
    step(draft.id || draft.cls || draft.kind !== "out" ? "details" : "class");
  },
  "new-tag"() { $("new-tag").hidden = false; $("tag-name").focus(); },
  "tag-sheet"() { draft = { step: "tag" }; step("tag"); $("tag-name").focus(); },
  "save-tag"() { const name = $("tag-name").value; $("sheet").close(); draft = null; if (name.trim()) change(`Ligne ${name.trim()} ajoutée`, () => addTag(name)); },
  "open-tag"({ tag }) {
    const moves = movesOf(view.id, tag);
    before = null;
    draft = { line: true, cls: view.id, old: tag, name: tag, habit: !!habit(view.id, tag), cents: sum(moves), typed: "" };
    step("line");
  },
  "add-to-line"() { const { cls: id, old } = draft; $("sheet").close(); open({ cls: id, tag: old, fixed: true }); },
  "save-line"() {
    const { cls: id, old, habit: monthly, cents } = draft;
    const name = draft.name.trim() || old;
    $("sheet").close();
    change(`${name} enregistré`, () => {
      const c = cls(id), moves = movesOf(id, old);
      c.tags = [...new Set(c.tags.map((t) => (t === old ? name : t)))];
      if (moves.length === 1 && cents) moves[0].cents = cents;
      else if (moves.length === 1) data.moves = data.moves.filter((m) => m !== moves[0]);
      else if (!moves.length && cents) {
        data.latest = Math.max(0, ...data.moves.map((m) => m.id)) + 1;
        data.moves.push({ id: data.latest, kind: "out", cls: id, tag: name, note: "", date: TODAY, cents });
      }
      for (const m of moves) m.tag = name;
      const usual = moves.length > 1 ? habit(id, old)?.cents ?? moves.at(-1).cents : cents;
      data.habits = data.habits.filter((h) => !(h.cls === id && h.tag === old));
      if (monthly) data.habits.push({ cls: id, tag: name, cents: usual });
    });
  },
  "drop-tag"() {
    const { cls: id, old } = draft;
    $("sheet").close();
    change(`Ligne ${old} supprimée`, () => {
      const c = cls(id);
      c.tags = c.tags.filter((t) => t !== old);
      // The expenses stay in the category: deleting a name must not give money back.
      for (const m of movesOf(id, old)) m.tag = "";
      data.habits = data.habits.filter((h) => !(h.cls === id && h.tag === old));
    });
  },
  commit() {
    takeNewTag();
    const { id, kind, cls: c, tag, note, date, cents } = draft;
    $("sheet").close();
    change(id ? "Modification enregistrée" : kind === "take" ? `${format(cents)} retirés des économies` : `${format(cents)} ajoutés`, () => {
      const move = { id: id ?? Math.max(0, ...data.moves.map((m) => m.id)) + 1, kind, cls: c, tag, note: note.trim(), date, cents };
      data.moves = id ? data.moves.map((m) => (m.id === id ? move : m)) : [...data.moves, move];
      data.latest = move.id;
      // The tag just used moves to the front.
      if (kind === "out" && tag) { const k = cls(c); k.tags = [tag, ...k.tags.filter((t) => t !== tag)]; }
    });
  },
  delete() { const { id, cents } = draft; $("sheet").close(); change(`${format(cents)} supprimés`, () => { data.moves = data.moves.filter((m) => m.id !== id); }); },
  limit() { const c = cls(view.id); open({ purpose: "Enveloppe", typed: c.limit ? digits(c.limit).replace(/\s/g, "") : "" }); },
  paid() {
    const names = ["Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"];
    const start = new Date(time(TODAY)), shift = start.getUTCDate() >= 15 ? 1 : 0;
    const next = new Date(Date.UTC(start.getUTCFullYear(), start.getUTCMonth() + 1, 27)).toISOString().slice(0, 10);
    pay = { from: view.name === "settings" ? "settings" : "month", name: names[(start.getUTCMonth() + shift) % 12], start: TODAY, next, budget: data.month.budget, habits: data.habits.map((h) => ({ ...h, on: true })) };
    go({ name: "paid" });
  },
  "pay-amount": () => open({ purpose: "Montant de la paie", typed: digits(pay.budget).replace(/\s/g, "") }),
  "start-month"() {
    const saved = totals().saved, kept = pay;
    change(`${kept.name} commence`, () => {
      data.savedBefore = saved;
      data.month = { name: kept.name, start: kept.start, next: kept.next, budget: kept.budget };
      data.moves = kept.habits.filter((h) => h.on && h.cents > 0).map((h, i) => ({ id: i + 1, kind: "out", cls: h.cls, tag: h.tag, cents: h.cents, date: kept.start, note: "" }));
      data.habits = kept.habits.map(({ cls: id, tag, cents }) => ({ cls: id, tag, cents }));
      data.latest = 0;
      view = { name: "month" };
    });
    scrollTo(0, 0);
  },
  reset() { change("Exemple remis", () => { data = { ...demo(), theme: data.theme }; }); },
};

document.addEventListener("click", ({ target }) => {
  const el = target.closest("[data-go], [data-do], [data-edit], [data-pick], [data-step]");
  if (!el) return;
  const { go: to, do: action, edit, pick, step: name, id } = el.dataset;
  if (to) go({ name: to, id });
  else if (action) actions[action](el.dataset);
  else if (edit) { const m = data.moves.find((x) => x.id === Number(edit)); before = null; draft = { ...m, fixed: true }; step("details"); }
  else if (pick) { draft.cls = pick; draft.tag = ""; step("details"); }
  else if (name) { takeNewTag(); step(name); }
});
$("sheet").addEventListener("input", ({ target, detail }) => {
  if (target.matches("diode-keypad")) { draft.typed = detail.value; typed(); }
  if (target.id === "line-name") draft.name = target.value;
  if (target.id === "line-habit") draft.habit = target.checked;
  if (target.id === "note") draft.note = target.value;
  if (target.id === "date" && target.value) draft.date = target.value;
  if (target.name === "tag") draft.tag = target.value;
  if (target.name === "kind") draft.kind = target.value;
});
$("sheet").addEventListener("keydown", (event) => {
  if (event.key !== "Enter" || event.target.id !== "tag-name") return;
  event.preventDefault();
  if (draft.step === "tag") actions["save-tag"]();
  else { takeNewTag(); step("details"); }
});
$("view").addEventListener("change", ({ target }) => {
  if (target.id === "light") { data.theme = target.checked ? "light" : "dark"; save(); draw(true); }
  if (target.dataset.pay && target.value.trim()) { pay[target.dataset.pay] = target.value.trim(); draw(true); }
  if (target.dataset.habit) { pay.habits[target.dataset.habit].on = target.checked; draw(true); }
  if (target.dataset.habitCents) { const cents = parse(target.value); if (cents != null) pay.habits[target.dataset.habitCents].cents = cents; draw(true); }
});
closeOnBackdrop($("sheet"));
draw();
