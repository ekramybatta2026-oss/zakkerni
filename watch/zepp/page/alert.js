import { exit, replace } from '@zos/router'
import { setPageBrightTime } from '@zos/display'
import { Vibrator, VIBRATOR_SCENE_CALL } from '@zos/sensor'
import { create, id } from '@zos/media'
import { cfg, H, COL, NAMES, clock, label, text, button, pass, arm } from '../lib/core'

let vib = null, player = null, timers = [], k = 'dhuhr', at = 0, test = false
function quiet() {
  timers.forEach((t) => clearTimeout(t)); timers = []
  try { vib && vib.stop() } catch (e) {}
  try { player && player.stop() } catch (e) {}
  try { player && player.release && player.release() } catch (e) {}
  vib = null; player = null
}
Page({
  onInit(p) {
    const a = String(p || '').split('|')
    if (NAMES.indexOf(a[0]) >= 0) k = a[0]
    at = Number(a[1]) || Date.now(); test = a[2] === 'test'
  },
  build() {
    if (!test) arm()
    if (Date.now() - at > 15 * 60000) { replace({ url: 'page/index' }); return }   // delivered far too late (the watch was off)
    try { setPageBrightTime({ brightTime: 60000 }) } catch (e) {}
    const y0 = H / 2
    label('now', 240, y0 - 142, 0)
    label('big_' + k, 240, y0 - 72, 0)
    text(clock(at), 240, y0 + 4, 260, 50, COL.white)
    const done = () => { quiet(); test ? replace({ url: 'page/settings' }) : exit() }
    button(120, y0 + 66, 240, 86, 43, COL.orange, 0xffb066, done)
    pass(label('stop', 240, y0 + 109, 0))

    vib = new Vibrator()
    try { vib.start({ mode: VIBRATOR_SCENE_CALL }) } catch (e) { try { vib.start() } catch (e2) {} }
    timers.push(setTimeout(() => { try { vib && vib.stop() } catch (e) {} }, k === 'fajr' ? 30000 : 10000))
    let limit = 60000
    if (cfg.sound) {
      try {
        player = create(id.PLAYER)
        player.addEventListener(player.event.PREPARE, (ok) => { if (ok && player) player.start(); })
        player.addEventListener(player.event.COMPLETE, done)
        player.setSource(player.source.FILE, { file: k === 'fajr' ? 'fajr.mp3' : 'adhan.mp3' })
        player.prepare()
        limit = 210000
        setPageBrightTime({ brightTime: limit })
      } catch (e) { player = null }
    }
    timers.push(setTimeout(done, limit))
  },
  onDestroy() { quiet() }
})
