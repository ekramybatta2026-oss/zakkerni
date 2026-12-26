import { prop } from '@zos/ui'
import { Vibrator, VIBRATOR_SCENE_SHORT_STRONG, VIBRATOR_SCENE_DURATION } from '@zos/sensor'
import { setPageBrightTime } from '@zos/display'
import { H, COL, getNum, setNum, label, text, button, pass } from '../lib/core'

Page({
  build() {
    try { setPageBrightTime({ brightTime: 300000 }) } catch (e) {}
    const y0 = H / 2, vib = new Vibrator()
    let n = getNum('tasbih')
    button(70, y0 - 170, 340, 260, 90, COL.card, COL.press, () => {
      n++; num.setProperty(prop.TEXT, String(n)); setNum('tasbih', n)
      try { vib.stop(); vib.start({ mode: n % 33 === 0 ? VIBRATOR_SCENE_DURATION : VIBRATOR_SCENE_SHORT_STRONG }) } catch (e) {}
    })
    pass(label('tasbih', 240, y0 - 128, 0))
    const num = pass(text(n, 240, y0 - 38, 320, 104, COL.orange))
    pass(label('tap', 240, y0 + 54, 0))
    button(160, y0 + 110, 160, 64, 32, COL.purple, COL.press, () => { n = 0; num.setProperty(prop.TEXT, '0'); setNum('tasbih', 0) })
    pass(label('reset', 240, y0 + 142, 0))
  }
})
