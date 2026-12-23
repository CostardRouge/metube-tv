// The television of the first screen: what each key does, as the app does it
// (PlayerLogic.kt's backStep, MainActivity's BackHandler). The film is one
// <video> throughout; only its place changes. Without this script the page
// shows a still, and no remote.

const demo = document.getElementById("demo");
const tv = demo.querySelector(".tv");
const film = document.getElementById("film");
const under = document.getElementById("under");
const remote = document.getElementById("remote");
const status = document.getElementById("status");
const words = JSON.parse(document.getElementById("states").textContent);
const keys = [...remote.querySelectorAll("button")];
const calm = matchMedia("(prefers-reduced-motion: reduce)");

const anyArrow = (to) => ({ up: to, down: to, left: to, right: to });
const STATES = {
  play: { runs: true, keys: { back: "mini", ok: "controls", ...anyArrow("controls") } },
  controls: { runs: true, keys: { back: "play", ok: "paused" } },
  paused: { keys: { back: "still", ok: "controls" } },
  still: { keys: { back: "home", ok: "paused", ...anyArrow("paused") } },
  mini: { runs: true, screen: "mini", keys: { back: "window", ok: "controls" } },
  window: { runs: true, screen: "window", keys: { back: "home", ok: "controls" } },
  home: { screen: "home", keys: { back: "menu", ok: "controls", down: "rows", left: "menu" } },
  rows: { screen: "rows", keys: { back: "menu", up: "home", left: "menu" } },
  menu: { screen: "menu", keys: { ok: "home", right: "home" } },
};

const pictures = {};
for (const name of ["mini", "window", "home", "rows", "menu"]) {
  pictures[name] = new Image();
  pictures[name].src = `${demo.dataset.screens}${name}.webp`;
}

let state = "play";
let hiding = 0;
let seen = true;

function run() {
  if (STATES[state].runs && seen && !calm.matches) film.play().catch(() => {});
  else film.pause();
}

function show(next) {
  state = next;
  const { screen, keys: live } = STATES[next];
  if (screen) under.src = pictures[screen].src;
  tv.dataset.state = next;
  status.textContent = words[next];
  for (const key of keys) key.setAttribute("aria-disabled", String(!live[key.dataset.key]));
  run();
  // The app hides its controls after 5 s when the video plays.
  clearTimeout(hiding);
  if (next === "controls") hiding = setTimeout(() => show("play"), 5000);
}

function press(name) {
  const next = STATES[state].keys[name];
  remote.classList.add("used");
  if (next) show(next);
}

for (const key of keys) key.addEventListener("click", () => press(key.dataset.key));

const KEYBOARD = { ArrowUp: "up", ArrowDown: "down", ArrowLeft: "left", ArrowRight: "right", Escape: "back", Backspace: "back" };
demo.addEventListener("keydown", (event) => {
  const name = KEYBOARD[event.key];
  if (!name || event.metaKey || event.ctrlKey || event.altKey) return;
  event.preventDefault();
  press(name);
});

new IntersectionObserver(([entry]) => {
  seen = entry.isIntersecting;
  run();
}).observe(tv);
calm.addEventListener("change", run);

remote.hidden = false;
show("play");
