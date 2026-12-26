import { LocalStorage } from '@zos/storage'
import { getDeviceInfo, SCREEN_SHAPE_ROUND } from '@zos/device'
import { createWidget, widget, align, text_style } from '@zos/ui'
import { set as setAlarm, cancel as cancelAlarm, getAllAlarms } from '@zos/alarm'
import { getLanguage } from '@zos/settings'
import { compute, METHODS, COUNTRY } from './calc'
import { CITIES, SIZES } from './data'

const store = new LocalStorage()
const dev = getDeviceInfo()
export const ROUND = dev.screenShape === SCREEN_SHAPE_ROUND
export const K = dev.width / 480            // every coordinate below is on a 480-wide screen
export const H = Math.round(dev.height / K)
const SET = ROUND ? (dev.width >= 450 ? 'r480' : 'r416') : dev.width >= 380 ? 's390' : 's320'
export const s = (v) => Math.round(v * K)
export const NAMES = ['fajr', 'sunrise', 'dhuhr', 'asr', 'maghrib', 'isha']
export const COL = { bg: 0x140d1c, card: 0x33234a, press: 0x4a3368, purple: 0x7137a8, orange: 0xf28a32, white: 0xffffff, lav: 0xc9b6e4 }

/* ---------- settings ---------- */
export const cfg = (() => {
  let c = {}
  try { c = JSON.parse(store.getItem('cfg', '{}')) || {} } catch (e) {}
  let ar = true
  try { ar = getLanguage() !== 2 } catch (e) {}   // 2 = en-US, any other language starts in Arabic
  return Object.assign({ city: 'riyadh', gps: null, method: '', asr: 1, alert: true, sound: false, lang: ar ? 'ar' : 'en' }, c)
})()
export function saveCfg() { store.setItem('cfg', JSON.stringify(cfg)) }
export const getNum = (k) => Number(store.getItem(k, 0)) || 0
export const setNum = (k, v) => store.setItem(k, v)

/* ---------- place and times ---------- */
function dist(a, b, c, d) {
  const r = Math.PI / 180
  const x = Math.sin(((c - a) * r) / 2) ** 2 + Math.cos(a * r) * Math.cos(c * r) * Math.sin(((d - b) * r) / 2) ** 2
  return 12742 * Math.asin(Math.sqrt(x))
}
export function nearest(lat, lng) {
  let n = null, best = 1e9
  CITIES.forEach((c) => { const d = dist(lat, lng, c[3], c[4]); if (d < best) { best = d; n = c } })
  return [n, best]
}
/* inside a listed city its official centre is used, like the phone app */
export function place() {
  if (cfg.city === 'gps' && cfg.gps) {
    const [n, d] = nearest(cfg.gps[0], cfg.gps[1])
    if (d < 40) return { label: 'city_' + n[0], lat: n[3], lng: n[4], cc: n[5] }
    return { label: 'here', lat: cfg.gps[0], lng: cfg.gps[1], cc: d < 1200 ? n[5] : '' }
  }
  const c = CITIES.find((x) => x[0] === cfg.city) || CITIES[0]
  return { label: 'city_' + c[0], lat: c[3], lng: c[4], cc: c[5] }
}
export const autoMethod = () => COUNTRY[place().cc] || 'mwl'
/* tabular Hijri calendar: good enough to know when Isha is 30 minutes later in Ramadan (Umm al-Qura) */
export function hijriMonth(y, m, d) {
  const jd = Math.floor(Date.UTC(y, m - 1, d) / 864e5) + 2440588
  let l = jd - 1948440 + 10632
  const n = Math.floor((l - 1) / 10631)
  l = l - 10631 * n + 354
  const j = Math.floor((10985 - l) / 5316) * Math.floor((50 * l) / 17719) + Math.floor(l / 5670) * Math.floor((43 * l) / 15238)
  l = l - Math.floor((30 - j) / 15) * Math.floor((17719 * j) / 50) - Math.floor(j / 16) * Math.floor((15238 * j) / 43) + 29
  return Math.floor((24 * l) / 709)
}
export function day(add) {
  const t = new Date(Date.now() + add * 864e5), y = t.getFullYear(), m = t.getMonth() + 1, d = t.getDate(), p = place()
  const h = compute(y, m, d, p.lat, p.lng, cfg.method || autoMethod(), cfg.asr, hijriMonth(y, m, d) === 9)
  const base = Date.UTC(y, m - 1, d)
  return NAMES.map((k) => ({ k, at: base + Math.round(h[k] * 60) * 60000 }))
}
export function around(now) {   // previous and next prayer (sunrise is not a prayer)
  const all = [...day(-1), ...day(0), ...day(1)].filter((x) => x.k !== 'sunrise')
  const i = all.findIndex((x) => x.at > now)
  return [all[i - 1], all[i]]
}
export const two = (n) => (n < 10 ? '0' : '') + n
export function clock(ms) {
  const d = new Date(ms), h = d.getHours() % 12 || 12
  return h + ':' + two(d.getMinutes())
}

/* ---------- alarms: the next days are armed again every time the app or an alert opens ---------- */
export function arm() {
  try { getAllAlarms().forEach((id) => cancelAlarm(id)) } catch (e) {}
  if (!cfg.alert) return 0
  const now = Date.now()
  let n = 0
  for (let q = 0; q < 4; q++) {
    day(q).forEach((x) => {
      if (x.k === 'sunrise' || x.at < now + 5000) return
      try { if (setAlarm({ url: 'page/alert', time: Math.floor(x.at / 1000), param: x.k + '|' + x.at, store: true })) n++ } catch (e) {}
    })
  }
  return n
}

/* ---------- drawing ---------- */
export function label(name, x, y, side) {   // side: 0 centre · 1 right edge at x · -1 left edge at x; y is the middle
  const z = SIZES[SET][cfg.lang][name] || [0, 0]
  const px = s(x) - (side === 1 ? z[0] : side === -1 ? 0 : Math.round(z[0] / 2))
  return createWidget(widget.IMG, { x: px, y: s(y) - Math.round(z[1] / 2), w: z[0], h: z[1], src: cfg.lang + '/' + name + '.png' })
}
export function text(str, x, y, w, size, color) {
  const h = s(size * 1.4)
  return createWidget(widget.TEXT, { x: s(x - w / 2), y: s(y) - Math.round(h / 2), w: s(w), h, text: String(str), text_size: s(size), color, align_h: align.CENTER_H, align_v: align.CENTER_V, text_style: text_style.NONE })
}
export function rect(x, y, w, h, r, color) { return createWidget(widget.FILL_RECT, { x: s(x), y: s(y), w: s(w), h: s(h), radius: s(r), color }) }
export function button(x, y, w, h, r, color, press, fn) {
  return createWidget(widget.BUTTON, { x: s(x), y: s(y), w: s(w), h: s(h), radius: s(r), normal_color: color, press_color: press, text: '', click_func: fn })
}
/* pictures drawn over a button would swallow its touches */
export const pass = (w) => { try { w.setEnable(false) } catch (e) {} return w }
export const START = () => cfg.lang === 'ar'   // true: labels sit on the right
export function row(y, name, fn, on) {   // one settings row with an optional switch
  button(40, y, 400, 78, 28, COL.card, COL.press, fn)
  const ar = START()
  pass(label(name, ar ? 412 : 68, y + 39, ar ? 1 : -1))
  if (on === undefined) return
  const x = ar ? 66 : 350
  pass(rect(x, y + 21, 64, 36, 18, on ? COL.orange : 0x5b4a72))
  pass(rect(on ? x + 32 : x + 4, y + 25, 28, 28, 14, COL.white))
}
export function space(y) { rect(200, y, 2, 2, 1, COL.bg) }
export { METHODS }
