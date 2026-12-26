import { createWidget, widget, prop } from '@zos/ui'
import { push, replace } from '@zos/router'
import { cfg, s, H, ROUND, COL, NAMES, around, day, clock, two, place, label, text, rect, button, pass, row, space, arm, START } from '../lib/core'

let timer = null
Page({
  build() {
    const now = Date.now(), [prev, next] = around(now), y0 = H / 2
    if (ROUND) {
      createWidget(widget.ARC, { x: s(8), y: s(8), w: s(464), h: s(464), start_angle: -90, end_angle: 270, color: COL.card, line_width: s(12) })
      this.arc = createWidget(widget.ARC, { x: s(8), y: s(8), w: s(464), h: s(464), start_angle: -90, end_angle: -89, color: COL.orange, line_width: s(12) })
    }
    label(place().label, 240, y0 - 158, 0)
    label('big_' + next.k, 240, y0 - 84, 0)
    text(clock(next.at), 240, y0 - 6, 260, 50, COL.white)
    rect(110, y0 + 42, 260, 74, 37, COL.purple)
    const cd = text('', 240, y0 + 79, 250, 42, COL.white)
    const tick = () => {
      const t = Date.now(), left = Math.max(0, Math.ceil((next.at - t) / 1000))
      if (!left) { clearInterval(timer); replace({ url: 'page/index' }); return }
      cd.setProperty(prop.TEXT, two(Math.floor(left / 3600)) + ':' + two(Math.floor((left % 3600) / 60)) + ':' + two(left % 60))
      if (this.arc) this.arc.setProperty(prop.MORE, { x: s(8), y: s(8), w: s(464), h: s(464), start_angle: -90, end_angle: -89 + 359 * (t - prev.at) / (next.at - prev.at), color: COL.orange, line_width: s(12) })
    }
    tick(); timer = setInterval(tick, 1000)
    rect(214, y0 + 166, 52, 6, 3, 0x5b4a72)   // "there is more below"

    let y = H + 20
    const ar = START()
    day(0).forEach((x, i) => {
      const on = x.k === next.k && x.at === next.at
      rect(50, y, 380, 66, 24, on ? COL.orange : COL.card)
      label((on ? 'rowon_' : 'row_') + NAMES[i], ar ? 404 : 76, y + 33, ar ? 1 : -1)
      text(clock(x.at), ar ? 130 : 350, y + 33, 130, 34, on ? 0x2a1440 : COL.white)
      y += 74
    })
    y += 14
    row(y, 'tasbih', () => push({ url: 'page/tasbih' })); y += 88
    row(y, 'settings', () => push({ url: 'page/settings' })); y += 78
    space(y + 110)
    arm()
  },
  onDestroy() { clearInterval(timer) }
})
