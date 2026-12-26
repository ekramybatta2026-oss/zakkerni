import { replace } from '@zos/router'
import { cfg, saveCfg, COL, label, button, pass, space, arm } from '../lib/core'
import { CITIES } from '../lib/data'

Page({
  build() {
    label('city', 240, 58, 0)
    let y = 100
    CITIES.forEach((c) => {
      const on = cfg.city === c[0]
      button(60, y, 360, 66, 24, on ? COL.purple : COL.card, COL.press, () => { cfg.city = c[0]; saveCfg(); arm(); replace({ url: 'page/index' }) })
      pass(label('city_' + c[0], 240, y + 33, 0)); y += 74
    })
    space(y + 110)
  }
})
