// TetraPad page script. The host wraps this in a function and supplies CSS (the text of page.css).
// It watches the page's own state classes and adds one menu entry. It never patches, wraps or calls TETR.IO's code.

const post = (msg) => { try { TetraPad.postMessage(JSON.stringify(msg)); } catch { /* bridge not available */ } };
const byId = (id) => document.getElementById(id);
const env = { l: 0, r: 0, t: 0, b: 0, ime: 0, scale: 1 };

function applyEnv() {
  const root = document.documentElement;
  if (!root) return;
  root.dataset.tp = '';
  for (const k of ['l', 'r', 't', 'b', 'ime']) root.style.setProperty('--tp-' + k, env[k] + 'px');
  root.style.setProperty('--tp-scale', env.scale);
  // The screen's short side, not innerHeight: opening the keyboard must not shrink the text.
  root.style.setProperty('--tp-h', Math.min(screen.width, screen.height) + 'px');
}

function addStyle() {
  if (byId('tetrapad-css')) return;
  const style = document.createElement('style');
  style.id = 'tetrapad-css';
  style.textContent = CSS;
  (document.head ?? document.documentElement).append(style);
}

let lastState = '', wasPlaying = false;
function reportState() {
  const on = (c) => document.body.classList.contains(c);
  const menus = byId('menus');
  const playing = on('ingame_phys') && !on('spectating');
  if (playing && !wasPlaying) focusGame();
  wasPlaying = playing;
  const state = JSON.stringify({
    t: 'state',
    playing,
    chat: on('chatfocus'),
    drawer: 'tpDrawer' in document.documentElement.dataset,  // Zen's settings are open and need the touches
    spectating: on('spectating'),
    multi: on('inmulti') || on('inmultizen') || on('inzenith'),
    menu: menus && !menus.classList.contains('hidden') ? menus.dataset.menuType ?? 'none' : 'none',
    banner,
  });
  if (state !== lastState) post(JSON.parse(lastState = state));
}

// Keys go where the focus is, and a tap on an ad (its close button, say) leaves it in the ad's frame.
const adHasFocus = () => document.activeElement?.tagName === 'IFRAME';
function focusGame() {
  if (adHasFocus()) document.activeElement.blur();
  window.focus();
}

// Zen's settings drawer: its tab toggles it, a touch anywhere else closes it.
function toggleDrawer(event) {
  const panel = byId('zen_panel');
  const inside = panel?.contains(event.target), onTab = event.target === panel && event.clientX < panel.getBoundingClientRect().left;
  showDrawer(!!inside && !(onTab && 'tpDrawer' in document.documentElement.dataset));
}
function showDrawer(open) {
  document.documentElement.toggleAttribute('data-tp-drawer', open);
  reportState();
}

// The key scheme, read from the Config screen's own markup, so the buttons always press what TETR.IO expects.
let lastBinds = '';
function reportBinds() {
  const style = ['guideline', 'wasd', 'custom'].find((s) => byId('controls_keybinds_style_' + s)?.classList.contains('pressed'));
  if (!style) return;
  const custom = {};
  if (style === 'custom') {
    for (const el of document.querySelectorAll('.keybind_custom[data-scope=game]')) {
      const label = (el.dataset.value ?? '').trim();
      if (label && label !== '[NOT SET]') (custom[el.dataset.key] ??= []).push(label);
    }
  }
  const binds = JSON.stringify({ t: 'binds', style, custom });
  if (binds !== lastBinds) post(JSON.parse(lastBinds = binds));
}

function addEntry() {
  if (byId('tetrapad_entry')) return true;
  const view = document.querySelector('[data-menuview=config]');
  if (!view) return false;
  const entry = document.createElement('div');
  entry.id = 'tetrapad_entry';
  entry.className = 'scroller_item scroller_item_config has_description ns';
  entry.append(document.createElement('h1'), document.createElement('p'));
  entry.children[0].textContent = 'TOUCH CONTROLS';
  entry.children[1].textContent = 'move, resize and restyle the on-screen buttons';
  entry.addEventListener('click', () => post({ t: 'open' }));
  const account = byId('config_account');
  if (account?.parentElement === view) account.after(entry); else view.prepend(entry);
  return true;
}

// Setting descriptions are title="" tooltips, which Android never shows: show the tapped setting's instead.
const DESCRIBED = ':is(#menus :is(.room_config_row, .room_config_slider, .checkbox, .stat, .handling_item, [data-menuview^=config] :is(.control_button, td)), #zen_panel .panel_option)[title]';
let tipTimer = 0;
function describe(event) {
  const text = event.target.closest?.(DESCRIBED)?.title.trim();
  let tip = byId('tetrapad_tip');
  if (!tip) {
    if (!text) return;
    tip = document.createElement('div');
    tip.id = 'tetrapad_tip';
    document.body.append(tip);
  }
  clearTimeout(tipTimer);
  if (text) {
    tip.textContent = text;
    tipTimer = setTimeout(() => tip.classList.remove('shown'), 2500 + text.length * 45);
  }
  tip.classList.toggle('shown', !!text);
}

// Sliders. Chromium moves a slider the instant a finger lands on it, so scrolling a settings page would change settings
// on the way. page.css makes the inputs untouchable; here they move on a tap or once the touch is clearly sideways.
let slide = null;
function moveSlider(x) {
  const { input } = slide;
  const box = input.getBoundingClientRect();
  const thumb = parseFloat(getComputedStyle(input).fontSize) * (input.classList.contains('range') ? 1.5 : 1);
  const low = +(input.min || 0), high = +(input.max || 100);
  let at = Math.min(Math.max((x - box.left - thumb / 2) / (box.width - thumb), 0), 1);
  if (getComputedStyle(input).direction === 'rtl') at = 1 - at;
  const before = input.value;
  input.value = low + at * (high - low);
  if (input.value === before) return;
  slide.changed = true;
  input.dispatchEvent(new Event('input', { bubbles: true }));
}
const sliderTouch = {
  pointerdown(event) {
    slide = null;
    const row = event.isPrimary && event.target.closest?.(':has(> input[type=range])');
    if (!row) return;
    const input = [...row.children].find((child) => {
      const box = child.getBoundingClientRect();
      return child.type === 'range' && !child.disabled && event.clientX >= box.left - 12 && event.clientX <= box.right + 12 && event.clientY >= box.top && event.clientY <= box.bottom;
    });
    if (input) slide = { input, id: event.pointerId, x: event.clientX, active: false, changed: false };
  },
  pointermove(event) {
    if (slide?.id !== event.pointerId) return;
    slide.active ||= Math.abs(event.clientX - slide.x) > 8;
    if (slide.active) moveSlider(event.clientX);
  },
  pointerup(event) {
    if (slide?.id !== event.pointerId) return;
    moveSlider(event.clientX);
    if (slide.changed) slide.input.dispatchEvent(new Event('change', { bubbles: true }));
    slide = null;
  },
  // The browser took the touch over to scroll.
  pointercancel(event) { if (slide?.id === event.pointerId) slide = null; },
};

// Ads that scripts pin to the screen's bottom edge. During a game page.css moves them to the top, and the game makes room:
// it shifts down by what a banner needs, and shrinks only if it can't fit.
let banner = 0;
const maybeAds = new Set();
const adSize = new ResizeObserver(fitGame), adChange = new MutationObserver(fitGame);
function watchForAds(nodes) {
  for (const el of nodes) {
    if (el?.nodeType !== Node.ELEMENT_NODE) continue;
    maybeAds.add(el);
    adSize.observe(el);
    adChange.observe(el, { subtree: true, childList: true, attributeFilter: ['class', 'style'] });
  }
  fitGame();
}
function bannerHeight() {
  let highest = 0;
  for (const el of maybeAds) {
    if (!el.isConnected) { maybeAds.delete(el); continue; }
    const { position, visibility } = getComputedStyle(el), height = el.offsetHeight;
    if (position !== 'fixed' || visibility === 'hidden' || height < 20 || height > innerHeight / 2 || !el.querySelector('iframe')) continue;
    el.dataset.tpAd = '';
    if (el.offsetWidth > innerWidth / 3) highest = Math.max(highest, height);  // anything narrower fits beside the board
  }
  return highest;
}
function fitGame() {
  const root = document.documentElement.style;
  banner = bannerHeight();
  reportState();
  if (!banner) { for (const name of ['--tp-ad', '--tp-ad-y', '--tp-ad-s']) root.removeProperty(name); return; }
  root.setProperty('--tp-ad', banner + env.t + 'px');
  // Where the board sits on screen, with two rows for spawning pieces, as fractions of the height at the player's board zoom.
  const zoom = +byId('video_zoom')?.value || 1, top = .502 - .39 * zoom, bottom = .502 + .33 * zoom;
  const scale = Math.min(1, (innerHeight - banner) / ((bottom - top) * innerHeight));
  root.setProperty('--tp-ad-s', scale);
  root.setProperty('--tp-ad-y', Math.max(0, banner + env.t - top * innerHeight * scale) + 'px');
}

// The menus' small video ad slides in from the right and stays, on top of the buttons there. page.css gives it a place of its
// own on the left, full size, while this says when it is out and how much the menu has to move over for it.
let roomTimer = 0;
function placeVideoAd() {
  const ad = document.querySelector('#primisPlayerContainerDiv [id^=primis_player]');
  const right = ad?.style.position === 'fixed' ? parseFloat(ad.style.right) : NaN;  // 0 when it is out, -300px when it waits off-screen
  if (ad && isNaN(right)) delete ad.dataset.tpVideo;  // not the way we know it: leave it where the site puts it
  const out = right > -100;
  if (!isNaN(right)) ad.dataset.tpVideo = out ? 'out' : 'waiting';
  const root = document.documentElement;
  if (out) {
    clearTimeout(roomTimer);
    roomTimer = 0;
    root.style.setProperty('--tp-video', (parseFloat(ad.style.width) || ad.offsetWidth) + 'px');
    root.dataset.tpVideo = '';
  } else if ('tpVideo' in root.dataset) {
    // Between two ads it leaves for half a second. The menu shouldn't jump back and forth for that.
    roomTimer ||= setTimeout(() => { roomTimer = 0; delete root.dataset.tpVideo; }, 2000);
  }
}
function watchVideoAd() {
  const container = byId('primisPlayerContainerDiv');
  if (!container) return false;
  new MutationObserver(placeVideoAd).observe(container, { subtree: true, childList: true, attributeFilter: ['style'] });
  placeVideoAd();
  return true;
}

// Files TETR.IO offers for download (replays, settings). Android is told only the blob: address, so the name, and the
// contents before the page can discard them, come from the browser's own download event.
const files = new Map();
const readBlob = (url) => fetch(url).then((reply) => reply.blob()).catch(() => null);
window.navigation?.addEventListener('navigate', (event) => {
  const { url } = event.destination;
  if (event.downloadRequest !== null && url.startsWith('blob:')) files.set(url, { name: event.downloadRequest, blob: readBlob(url) });
});

function start() {
  addStyle();
  applyEnv();
  const menus = byId('menus');
  new MutationObserver(reportState).observe(document.body, { attributes: true, attributeFilter: ['class'] });
  if (menus) new MutationObserver(reportState).observe(menus, { attributes: true, attributeFilter: ['class', 'data-menu-type'] });
  const binds = new MutationObserver(reportBinds);
  for (const el of document.querySelectorAll('.controls_keybinds_style, .keybind_custom')) {
    binds.observe(el, { attributes: true, attributeFilter: ['class', 'data-value'] });
  }
  new MutationObserver((records) => watchForAds(records.flatMap((record) => [...record.addedNodes]))).observe(document.body, { childList: true });
  watchForAds([byId('ceriad-ingame-bottom_rail')]);
  addEventListener('resize', fitGame);
  if (menus && !watchVideoAd()) {  // its container is added a while after the page has loaded
    new MutationObserver((_, watcher) => { if (watchVideoAd()) watcher.disconnect(); }).observe(document.body, { subtree: true, childList: true });
  }
  addEventListener('blur', () => setTimeout(() => { if (wasPlaying && adHasFocus()) focusGame(); }));
  document.addEventListener('pointerdown', toggleDrawer, true);
  document.addEventListener('click', describe, true);
  for (const type in sliderTouch) document.addEventListener(type, sliderTouch[type], true);
  reportState();
  reportBinds();
  post({ t: 'ready', entry: !!menus && addEntry() });
}

window.__tetrapad = {
  setEnv(next) { Object.assign(env, next); applyEnv(); },

  // Android's Back. Returns "home" when there is nothing left to go back to, "escape" when the app should send
  // TETR.IO's own menu-back key (dialogs, prompts), otherwise what it did.
  back() {
    if ('tpDrawer' in document.documentElement.dataset) { showDrawer(false); return 'back'; }
    const dialogOpen = [...document.querySelectorAll('#dialogs:not(.hidden), .oob_modal:not(.hidden)')].some((e) => e.offsetWidth && !e.classList.contains('handled'));
    if (dialogOpen) return 'escape';
    const watching = ['replay', 'spectate'].find((id) => byId(id) && !byId(id).classList.contains('hidden'));
    if (watching === 'replay') { byId('exit_replay')?.click(); return 'back'; }
    if (watching) return 'escape';
    const chooser = byId('list_request');
    const button = chooser && !chooser.classList.contains('hidden') ? byId('list_request_back') : byId('back');
    if (button && !button.classList.contains('hidden')) { button.click(); return 'back'; }
    const menu = byId('menus')?.dataset.menuType;
    return !menu || menu === 'none' || menu === 'home' ? 'home' : 'escape';
  },

  // Replies with a "file" message; an empty b64 means the file could not be read.
  async saveBlob(url) {
    if (!String(url).startsWith('blob:' + location.origin)) return;
    const { name, blob: reading } = files.get(url) ?? { name: '', blob: readBlob(url) };
    files.delete(url);
    const blob = await reading;
    if (!blob) return post({ t: 'file', name, mime: '', b64: '' });
    const reader = new FileReader();
    reader.onload = () => post({ t: 'file', name, mime: blob.type, b64: String(reader.result).split(',')[1] ?? '' });
    reader.readAsDataURL(blob);
  },
};

// Style the page as early as possible, so the desktop layout never flashes up. At document start <html> may not exist yet.
const early = () => { addStyle(); applyEnv(); };
if (document.documentElement) early();
else new MutationObserver((_, watcher) => { if (document.documentElement) { watcher.disconnect(); early(); } }).observe(document, { childList: true });
if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start, { once: true }); else start();
