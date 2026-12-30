# How smooth opening the mushaf is on a slowed-down processor. Serve web/ copies on port 8130, one folder per version, then: python3 tools/mushaf_open_check.py old new
# Run it before a release: the first open should start within 60 ms and end within about 1 s.
# frames only while something visibly moves: zoom-in (veil running) and enter
import sys;sys.path.insert(0,'/tmp')
import os
from playwright.sync_api import sync_playwright
F='/tmp/q/x_quran-qcf4-1.1.0/package/fonts-woff2/'
with sync_playwright() as p:
  for rep in range(2):
   for c in sys.argv[1:]:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox'])
    x=b.new_context(viewport={'width':412,'height':915},device_scale_factor=2.6,is_mobile=True,has_touch=True,service_workers='block',locale='ar',timezone_id='Asia/Riyadh');g=x.new_page();er=[]
    g.on('pageerror',lambda e:er.append(str(e)))
    def h(r):
        n=F+r.request.url.split('/')[-1]
        r.fulfill(path=n,headers={'Access-Control-Allow-Origin':'*'}) if os.path.exists(n) else r.abort()
    g.route('**://cdn.jsdelivr.net/**',h);g.goto(f'http://localhost:8130/{c}/index.html');g.wait_for_timeout(8000)
    s=x.new_cdp_session(g);s.send('Emulation.setCPUThrottlingRate',{'rate':6})
    for k in range(3):
        g.evaluate("""()=>{window.__r=[];let l=0,t0=0;const v=()=>{const e=document.querySelector('.q-veil');if(!e)return 'none';const o=+getComputedStyle(e).opacity;return o>.985?'cover':'move'};
          document.addEventListener('click',()=>{t0=performance.now()},{once:true,capture:true});
          const tk=()=>{const n=performance.now();if(t0){__r.push([Math.round(n-t0),Math.round(n-l),v()])}l=n;if(!t0||n-t0<2200)requestAnimationFrame(tk)};requestAnimationFrame(tk)}""")
        q=g.locator('#v-home .q-home').bounding_box();g.touchscreen.tap(q['x']+q['width']/2,q['y']+q['height']/2);g.wait_for_timeout(3000)
        r=g.evaluate("()=>__r");mv=[d for t,d,v in r if v=='move'];st=next((t for t,d,v in r if v!='none'),-1);en=max([t for t,d,v in r if v!='none'] or [0])
        print(f'{c:8} open{k+1} starts@{st}ms ends@{en}ms moving-frames {len(mv)} worst {sorted(mv)[-3:]} over40ms {sum(d>40 for d in mv)}',er,flush=True)
        g.evaluate("()=>zGo('home')");g.wait_for_timeout(2500)
    b.close()
