import { closeOnBackdrop } from "./lib/diode.js";
import { digits, format, parse, setMoneyStyle } from "./lib/money.js";

setMoneyStyle({ prefix: "€", suffix: "", group: ",", decimal: "." });

const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const DAY = 86400000;
// The mockup lives on December 22, 2026, so that its numbers stay right whatever day it is opened.
const TODAY = "2026-12-22";
const time = (iso) => Date.parse(`${iso}T12:00:00Z`);
const show = (iso, options = { day: "numeric", month: "long" }) => new Date(time(iso)).toLocaleDateString("en-US", { timeZone: "UTC", ...options });
const between = (a, b) => Math.round((time(b) - time(a)) / DAY);
const SAVINGS = "eco";

const demo = () => ({
  theme: "dark",
  savedBefore: 109000,
  month: { name: "January", start: "2026-12-21", next: "2027-01-27", budget: 200000 },
  classes: [
    { id: "charges", name: "Bills", dot: "⌂", limit: 0, tags: ["Rent", "Phone plan", "Transit pass"] },
    { id: "quotidien", name: "Daily", dot: "◡", limit: 40000, tags: ["Groceries", "Pharmacy", "Home"] },
    { id: "loisirs", name: "Leisure", dot: "☼", limit: 0, tags: ["Restaurants", "Going out", "Shopping", "Travel", "Subscriptions"] },
    { id: "imprevus", name: "Unexpected", dot: "⚡", limit: 0, tags: ["Health", "Repairs", "Gifts", "Paperwork"] },
    { id: SAVINGS, name: "Savings", dot: "◈", limit: 0, tags: ["Savings account", "Holidays"] },
  ],
  // What comes back every month, offered on payday.
  habits: [{ cls: "charges", tag: "Rent", cents: 60000 }, { cls: "charges", tag: "Phone plan", cents: 1200 }, { cls: "charges", tag: "Transit pass", cents: 9000 }, { cls: SAVINGS, tag: "Savings account", cents: 15000 }],
  // kind: out (expense), in (money received), take (withdrawn from savings)
  moves: [
    { id: 1, kind: "out", cls: "charges", tag: "Rent", cents: 60000, date: "2026-12-21", note: "" },
    { id: 2, kind: "out", cls: "charges", tag: "Phone plan", cents: 1200, date: "2026-12-21", note: "" },
    { id: 3, kind: "out", cls: "charges", tag: "Transit pass", cents: 9000, date: "2026-12-21", note: "" },
    { id: 4, kind: "out", cls: SAVINGS, tag: "Savings account", cents: 15000, date: "2026-12-21", note: "" },
    { id: 5, kind: "out", cls: "quotidien", tag: "Groceries", cents: 6180, date: "2026-12-21", note: "" },
    { id: 6, kind: "out", cls: "imprevus", tag: "Gifts", cents: 4500, date: "2026-12-22", note: "Christmas" },
    { id: 7, kind: "out", cls: "loisirs", tag: "Restaurants", cents: 1450, date: "2026-12-22", note: "lunch with the team" },
  ],
  latest: 7,
});

const KEY = "xilek-mockup";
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
const back = (title, to = "month") => `<header class="head back"><button type="button" class="diode-icon-button" aria-label="Back" data-go="${to}"><diode-icon name="chevron-left"></diode-icon></button><h1 class="diode-title">${esc(title)}</h1></header>`;
const sign = (m) => (m.kind === "out" ? "" : "+ ") + format(m.cents);
function moveRow(m, withClass = true) {
  const title = m.kind === "in" ? "Money received" : m.kind === "take" ? "Withdrawn from savings" : m.tag || cls(m.cls).name;
  const under = [withClass && m.kind === "out" && m.tag ? cls(m.cls).name : "", m.note].filter(Boolean).join(", ");
  return `<button type="button" class="diode-row" data-edit="${m.id}"><span class="what">${esc(title)}${under ? `<small>${esc(under)}</small>` : ""}</span><b>${sign(m)}</b></button>`;
}
function byDay(moves, withClass) {
  const days = [...new Set(moves.map((m) => m.date))].sort().reverse();
  return days.map((d) => `<p class="diode-support label">${d === TODAY ? "Today" : show(d, { weekday: "long", day: "numeric", month: "long" })}</p><section class="diode-list">${moves.filter((m) => m.date === d).sort((a, b) => b.id - a.id).map((m) => moveRow(m, withClass)).join("")}</section>`).join("");
}
const legend = `<ul class="diode-legend"><li><i></i>Free</li><li><i data-tone="dim"></i>Reserved</li><li><i data-tone="signal"></i>Latest</li><li><i data-tone="unlit"></i>Spent</li></ul>`;

const views = {
  month() {
    const t = totals(), m = data.month, over = t.left < 0;
    const length = Math.max(1, between(m.start, m.next)), day = Math.min(length, between(m.start, TODAY) + 1);
    return `<header class="head"><h1 class="diode-title">${esc(m.name)}</h1><p class="diode-support">Paid on ${show(m.start)}</p></header>
    <div class="diode-tiles">
      <section class="diode-tile diode-tile--banner ${over ? "" : "diode-tile--now"}">
        <div class="left"><diode-dots large class="${over ? "diode-over" : ""}" text="${digits(Math.abs(t.left))}" label="${format(Math.abs(t.left))}"></diode-dots><p class="diode-body">${over ? "over your" : "left to spend out of"} ${format(t.total)}</p></div>
        <diode-grid total="${t.total}" unlit="${t.spent - t.latest}" signal="${t.latest}" dim="${t.reserved}" label="${format(t.spent)} spent, ${format(t.reserved)} reserved"></diode-grid>${over ? "" : legend}
      </section>
      <button type="button" class="diode-tile diode-tile--dial" data-do="paid"><diode-dial value="${day}" total="${length}" figure="${t.days}" text="days" label="${t.days} days before payday, expected on ${show(m.next)}. I got paid"></diode-dial></button>
      <button type="button" class="diode-tile diode-tile--square" data-go="class" data-id="${SAVINGS}"><diode-dots text="Savings"></diode-dots><span><span class="diode-title">${format(t.saved)}</span><br><span class="diode-support">+ ${format(spentIn(SAVINGS))} this month</span></span></button>
    </div>
    <section class="diode-list">${data.classes.filter((c) => c.id !== SAVINGS).map((c) => {
      const used = spentIn(c.id);
      return `<button type="button" class="diode-row" data-go="class" data-id="${c.id}" style="padding-block:16px"><diode-dots text="${c.dot}" label=""></diode-dots><span class="group-body"><span><span>${esc(c.name)}</span><b>${format(used)}</b></span>${c.limit ? `<diode-meter progress="${used / c.limit}"></diode-meter><small class="${used > c.limit ? "diode-error" : "diode-support"}" style="padding:0">${used > c.limit ? `Over by ${format(used - c.limit)}` : `${format(c.limit - used)} left of ${format(c.limit)}`}</small>` : ""}</span></button>`;
    }).join("")}</section>
    <div class="label"><h2 class="diode-heading">Latest movements</h2><button type="button" class="link" data-go="all">See all</button></div>
    <section class="diode-list">${[...data.moves].sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id).slice(0, 4).map((x) => moveRow(x)).join("") || '<p class="diode-row empty">Nothing yet. Tap + to start.</p>'}</section>`;
  },
  all: () => back("Movements") + (byDay(data.moves, true) || '<p class="empty">Nothing yet.</p>'),
  class({ id }) {
    const c = cls(id), eco = id === SAVINGS, used = spentIn(id), t = totals();
    const moves = data.moves.filter((m) => (m.kind === "out" && m.cls === id) || (eco && m.kind === "take"));
    return back(c.name) + `<div class="big"><p class="diode-display">${format(eco ? t.saved : used)}</p><p class="diode-support">${eco ? `${format(data.savedBefore)} at the start of the month` : c.limit ? (used > c.limit ? `Envelope exceeded by ${format(used - c.limit)}` : `${format(c.limit - used)} left of ${format(c.limit)}`) : "spent this month"}</p></div>
    ${eco ? `<div class="two"><button type="button" class="diode-button" data-do="add" data-cls="${SAVINGS}">Set aside</button><button type="button" class="diode-button diode-button--quiet" data-do="take">Withdraw</button></div>` : `<section class="diode-list"><button type="button" class="diode-row" data-do="limit"><span>Envelope</span><b>${c.limit ? format(c.limit) : "None"}</b></button></section>`}
    <p class="diode-support label">Lines</p>
    <section class="diode-list">${c.tags.map((tag) => {
      const cents = sum(moves.filter((m) => m.kind === "out" && m.tag === tag));
      return `<button type="button" class="diode-row ${cents ? "" : "diode-row--todo"}" data-do="open-tag" data-tag="${esc(tag)}"><span class="what">${esc(tag)}${habit(id, tag) ? "<small>Every month</small>" : ""}</span><b>${cents ? format(cents) : "Nothing"}</b></button>`;
    }).join("")}<button type="button" class="diode-row diode-row--todo" data-do="tag-sheet"><diode-icon name="plus" style="width:20px"></diode-icon><span>New line</span></button></section>
    ${byDay(moves.filter((m) => m.kind === "take" || !c.tags.includes(m.tag)), false)}`;
  },
  settings() {
    const t = totals();
    return back("Settings") + `<section class="diode-list"><button type="button" class="diode-row" data-do="paid"><span class="what">I got paid<small>Closes ${esc(data.month.name)} and starts the next month</small></span><diode-icon name="chevron-right"></diode-icon></button></section>
    <section class="diode-list"><label class="diode-row"><span>Light theme</span><input type="checkbox" role="switch" class="diode-switch" id="light" ${data.theme === "light" ? "checked" : ""}></label></section>
    <p class="diode-support label">The home screen widget</p>
    <div class="diode-tiles"><div class="diode-tile diode-tile--banner widget"><div class="left"><diode-dots text="${digits(Math.abs(t.left))}" label="${format(t.left)}"></diode-dots><p class="diode-support">${esc(data.month.name)}, ${t.days} days</p></div><button type="button" class="diode-icon-button" aria-label="Add" data-do="add"><diode-icon name="plus"></diode-icon></button></div></div>
    <p class="diode-support label">The mockup</p>
    <section class="diode-list"><button type="button" class="diode-row" data-do="reset"><span>Put the starting example back</span><diode-icon name="restart"></diode-icon></button></section>`;
  },
  paid() {
    const free = pay.budget - pay.habits.reduce((r, h) => r + (h.on ? h.cents : 0), 0);
    return back("I got paid", pay.from) + `<button type="button" class="amount big" data-do="pay-amount"><span class="diode-display">${format(pay.budget)}</span><span class="diode-support">Tap to change the amount</span></button>
    <div class="diode-field"><label for="p-name">Name of the month</label><input id="p-name" class="diode-input" data-pay="name" value="${esc(pay.name)}" autocomplete="off"></div>
    <div class="two"><div class="diode-field"><label for="p-start">Paid on</label><input id="p-start" type="date" class="diode-input" data-pay="start" value="${pay.start}"></div><div class="diode-field"><label for="p-next">Next payday, around</label><input id="p-next" type="date" class="diode-input" data-pay="next" value="${pay.next}"></div></div>
    <p class="diode-support label">What comes back every month, counted right away</p>
    <section class="diode-list">${pay.habits.map((h, i) => `<label class="diode-row"><input type="checkbox" class="diode-check" data-habit="${i}" ${h.on ? "checked" : ""}><span>${esc(h.tag)}</span><input class="cents" inputmode="decimal" aria-label="Amount of ${esc(h.tag)}" data-habit-cents="${i}" value="${format(h.cents)}"></label>`).join("")}</section>
    <p class="diode-body" style="padding:8px 6px">You will have <b style="font-weight:500">${format(free)}</b> left.</p>
    <button type="button" class="diode-button diode-button--primary diode-button--wide" data-do="start-month" ${pay.budget > 0 ? "" : "disabled"}>Start ${esc(pay.name)}</button>`;
  },
};

function draw(keepScroll = false) {
  const y = keepScroll ? scrollY : 0;
  document.documentElement.dataset.theme = data.theme;
  $("view").innerHTML = views[view.name](view);
  const current = (name) => (view.name === name ? 'aria-current="page"' : "");
  $("bar").innerHTML = view.name === "paid" ? "" : `<nav class="diode-glass" aria-label="Navigation"><button type="button" class="diode-icon-button" aria-label="The month" data-go="month" ${current("month")}><diode-icon name="home"></diode-icon></button><button type="button" class="diode-icon-button" aria-label="Settings" data-go="settings" ${current("settings")}><diode-icon name="settings"></diode-icon></button></nav><button type="button" class="diode-icon-button" aria-label="Add" data-do="add" data-cls="${view.name === "class" ? view.id : ""}"><diode-icon name="plus"></diode-icon></button>`;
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
const sheetHead = (title, step) => `<header><span>${esc(title)}</span>${step ? `<button type="button" class="diode-icon-button" aria-label="Previous step" data-step="${step}" style="margin-left:auto"><diode-icon name="chevron-left"></diode-icon></button>` : ""}<button type="button" class="diode-icon-button" aria-label="Close" data-do="close"><diode-icon name="close"></diode-icon></button></header>`;
const steps = {
  amount() {
    const income = draft.kind === "in";
    return sheetHead(draft.line ? draft.name : draft.id ? "Change the amount" : draft.kind === "take" ? "Withdraw from savings" : draft.purpose ?? "Add") +
      (draft.id || draft.kind === "take" || draft.purpose || draft.cls ? "" : `<fieldset class="diode-segmented" aria-label="Kind"><label><input type="radio" name="kind" value="out" ${income ? "" : "checked"}>Expense</label><label><input type="radio" name="kind" value="in" ${income ? "checked" : ""}>Money received</label></fieldset>`) +
      `<p class="diode-display" id="typed" role="status"></p><diode-keypad erase="Erase" decimal="Decimal point" value="${draft.typed}"></diode-keypad><button type="button" class="diode-button diode-button--primary" id="next" data-do="next">${draft.purpose || draft.id || draft.line ? "Done" : "Continue"}</button>`;
  },
  class: () => sheetHead(`${format(draft.cents)}, for what?`, "amount") + `<div class="classes">${data.classes.map((c) => `<button type="button" data-pick="${c.id}"><diode-dots text="${c.dot}" label=""></diode-dots>${esc(c.name)}</button>`).join("")}</div>`,
  details() {
    const c = draft.kind === "out" ? cls(draft.cls) : null;
    const title = c ? c.name : draft.kind === "in" ? "Money received" : "Withdraw from savings";
    return sheetHead(title, draft.id ? "" : draft.fixed || !c ? "amount" : "class") + `<button type="button" class="amount diode-display" data-step="amount" aria-label="Change the amount, ${format(draft.cents)}">${format(draft.cents)}</button>` +
      (c ? `<fieldset class="diode-chips" aria-label="Tag, optional">${c.tags.map((tag) => `<label class="diode-chip"><input type="radio" name="tag" value="${esc(tag)}" ${tag === draft.tag ? "checked" : ""}>${esc(tag)}</label>`).join("")}<button type="button" class="diode-button diode-button--quiet" style="min-height:48px;padding:10px 18px" data-do="new-tag"><diode-icon name="plus" style="width:18px;height:18px"></diode-icon>Tag</button></fieldset><div class="diode-field" id="new-tag" hidden><label for="tag-name">New tag for ${esc(c.name)}</label><input id="tag-name" class="diode-input sheet-input" maxlength="24" autocomplete="off" enterkeyhint="done"></div>` : "") +
      `<div class="diode-field"><label for="note">Note, optional</label><input id="note" class="diode-input sheet-input" maxlength="80" autocomplete="off" value="${esc(draft.note)}"></div><div class="diode-field"><label for="date">Date</label><input id="date" type="date" class="diode-input sheet-input" value="${draft.date}" max="${TODAY}"></div>
      <button type="button" class="diode-button diode-button--primary" data-do="commit">${draft.id ? "Save" : "Add"}</button>${draft.id ? '<button type="button" class="diode-button diode-button--danger" data-do="delete">Delete</button>' : ""}`;
  },
  line() {
    const moves = movesOf(draft.cls, draft.old).sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id);
    const several = moves.length > 1;
    return sheetHead(cls(draft.cls).name) + (several
      ? `<p class="diode-display">${format(sum(moves))}</p><section class="diode-list sheet-list">${moves.map((m) => `<button type="button" class="diode-row" data-edit="${m.id}"><span class="what">${show(m.date)}${m.note ? `<small>${esc(m.note)}</small>` : ""}</span><b>${format(m.cents)}</b></button>`).join("")}</section>`
      : `<button type="button" class="amount" data-step="amount"><span class="diode-display">${format(draft.cents)}</span><br><span class="diode-support">Tap to change the amount</span></button>`) +
      `<div class="diode-field"><label for="line-name">Name</label><input id="line-name" class="diode-input sheet-input" maxlength="24" autocomplete="off" value="${esc(draft.name)}"></div>
      <section class="diode-list sheet-list"><label class="diode-row"><span>Comes back every month</span><input type="checkbox" role="switch" class="diode-switch" id="line-habit" ${draft.habit ? "checked" : ""}></label></section>
      <button type="button" class="diode-button diode-button--primary" data-do="save-line">Save</button>
      <div class="two"><button type="button" class="diode-button" data-do="add-to-line">Add</button><button type="button" class="diode-button diode-button--danger" data-do="drop-tag">Delete</button></div>`;
  },
  tag: () => sheetHead("New line") + `<div class="diode-field"><label for="tag-name">Name, in ${esc(cls(view.id).name)}</label><input id="tag-name" class="diode-input sheet-input" maxlength="24" autocomplete="off" enterkeyhint="done"></div><button type="button" class="diode-button diode-button--primary" data-do="save-tag">Add</button>`,
};
function step(name) {
  if (name === "amount" && draft.cents) draft.typed = digits(draft.cents).replace(/,/g, "");
  draft.step = name;
  $("sheet").setAttribute("aria-label", "Add");
  $("sheet").innerHTML = steps[name]();
  if (name === "amount") typed();
  if (!$("sheet").open) {
    $("sheet").showModal();
    // Otherwise the focus goes to the close button, with its outline.
    $("sheet").focus();
  }
}
function typed() {
  $("typed").textContent = `€${draft.typed || "0"}`;
  $("next").disabled = !(parse(draft.typed) > 0) && draft.purpose !== "Envelope" && !draft.line;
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
    if (draft.purpose === "Envelope") { $("sheet").close(); change("Envelope changed", () => { cls(view.id).limit = cents; }); return; }
    if (draft.purpose) { pay.budget = cents; $("sheet").close(); draw(true); return; }
    draft.cents = cents;
    if (draft.line) return step("line");
    step(draft.id || draft.cls || draft.kind !== "out" ? "details" : "class");
  },
  "new-tag"() { $("new-tag").hidden = false; $("tag-name").focus(); },
  "tag-sheet"() { draft = { step: "tag" }; step("tag"); $("tag-name").focus(); },
  "save-tag"() { const name = $("tag-name").value; $("sheet").close(); draft = null; if (name.trim()) change(`Line ${name.trim()} added`, () => addTag(name)); },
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
    change(`${name} saved`, () => {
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
    change(`Line ${old} deleted`, () => {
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
    change(id ? "Change saved" : kind === "take" ? `${format(cents)} withdrawn from savings` : `${format(cents)} added`, () => {
      const move = { id: id ?? Math.max(0, ...data.moves.map((m) => m.id)) + 1, kind, cls: c, tag, note: note.trim(), date, cents };
      data.moves = id ? data.moves.map((m) => (m.id === id ? move : m)) : [...data.moves, move];
      data.latest = move.id;
      // The tag just used moves to the front.
      if (kind === "out" && tag) { const k = cls(c); k.tags = [tag, ...k.tags.filter((t) => t !== tag)]; }
    });
  },
  delete() { const { id, cents } = draft; $("sheet").close(); change(`${format(cents)} deleted`, () => { data.moves = data.moves.filter((m) => m.id !== id); }); },
  limit() { const c = cls(view.id); open({ purpose: "Envelope", typed: c.limit ? digits(c.limit).replace(/,/g, "") : "" }); },
  paid() {
    const names = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];
    const start = new Date(time(TODAY)), shift = start.getUTCDate() >= 15 ? 1 : 0;
    const next = new Date(Date.UTC(start.getUTCFullYear(), start.getUTCMonth() + 1, 27)).toISOString().slice(0, 10);
    pay = { from: view.name === "settings" ? "settings" : "month", name: names[(start.getUTCMonth() + shift) % 12], start: TODAY, next, budget: data.month.budget, habits: data.habits.map((h) => ({ ...h, on: true })) };
    go({ name: "paid" });
  },
  "pay-amount": () => open({ purpose: "Pay amount", typed: digits(pay.budget).replace(/,/g, "") }),
  "start-month"() {
    const saved = totals().saved, kept = pay;
    change(`${kept.name} starts`, () => {
      data.savedBefore = saved;
      data.month = { name: kept.name, start: kept.start, next: kept.next, budget: kept.budget };
      data.moves = kept.habits.filter((h) => h.on && h.cents > 0).map((h, i) => ({ id: i + 1, kind: "out", cls: h.cls, tag: h.tag, cents: h.cents, date: kept.start, note: "" }));
      data.habits = kept.habits.map(({ cls: id, tag, cents }) => ({ cls: id, tag, cents }));
      data.latest = 0;
      view = { name: "month" };
    });
    scrollTo(0, 0);
  },
  reset() { change("Example restored", () => { data = { ...demo(), theme: data.theme }; }); },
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
