import { push, replace } from '@zos/router'
import { Geolocation } from '@zos/sensor'
import { deleteWidget } from '@zos/ui'
import { getScrollTop, scrollTo } from '@zos/page'
import { cfg, saveCfg, COL, H, METHODS, autoMethod, place, label, row, button, pass, space, arm } from '../lib/core'

let geo = null, timer = null, note = null
function again() {   // redraw, and come back to the same scroll position
  let t = 0
  try { t = getScrollTop() } catch (e) {}
  replace({ url: 'page/settings', params: String(t) })
}
function change(fn) { fn(); saveCfg(); arm(); again() }
function stopGeo() { clearTimeout(timer); if (geo) { try { geo.stop() } catch (e) {} geo = null } }
function say(n, y) { if (note) deleteWidget(note); note = pass(label(n, 240, y, 0)) }
Page({
  onInit(p) { this.top = Number(p) || 0 },
  build() {
    label('settings', 240, 58, 0)
    let y = 100
    const line = (name, sub, fn) => { button(40, y, 400, 104, 28, COL.card, COL.press, fn); pass(label(name, 240, y + 34, 0)); pass(label(sub, 240, y + 74, 0)); y += 114 }
    line('city', place().label, () => push({ url: 'page/cities' }))
    const gy = y + 39
    button(40, y, 400, 78, 28, COL.card, COL.press, () => {
      if (geo) return
      button(40, gy - 39, 400, 78, 28, COL.card, COL.press, () => {}); say('locating', gy)
      const got = () => {
        if (!geo || geo.getStatus() !== 'A') return
        const la = geo.getLatitude({ format: 'DD' }), ln = geo.getLongitude({ format: 'DD' })
        if (typeof la !== 'number' || typeof ln !== 'number') return
        stopGeo(); change(() => { cfg.city = 'gps'; cfg.gps = [la, ln] })
      }
      try { geo = new Geolocation(); geo.onChange(got); geo.start() } catch (e) { stopGeo(); say('nogps', gy); return }
      timer = setTimeout(() => { stopGeo(); say('nogps', gy) }, 90000)
    })
    pass(label('gps', 240, gy, 0)); y += 88
    const keys = [''].concat(Object.keys(METHODS))
    line('method', cfg.method ? 'm_' + cfg.method : 'm_' + autoMethod(), () => change(() => { cfg.method = keys[(keys.indexOf(cfg.method) + 1) % keys.length] }))
    if (!cfg.method) { pass(label('auto', 240, y + 6, 0)); y += 30 }
    row(y, 'asrm', () => change(() => { cfg.asr = cfg.asr === 2 ? 1 : 2 }), cfg.asr === 2); y += 88
    row(y, 'alert', () => change(() => { cfg.alert = !cfg.alert }), !!cfg.alert); y += 88
    row(y, 'sound', () => change(() => { cfg.sound = !cfg.sound }), !!cfg.sound); y += 88
    row(y, 'test', () => push({ url: 'page/alert', params: 'dhuhr|' + Date.now() + '|test' })); y += 88
    row(y, 'lang', () => change(() => { cfg.lang = cfg.lang === 'ar' ? 'en' : 'ar' })); y += 78
    space(y + 110)
    if (this.top) { try { scrollTo({ y: this.top }) } catch (e) {} }
  },
  onDestroy() { stopGeo(); note = null }
})
