# Mosques with names and addresses, one small file per square degree.
# Overture Maps places (whole world, CDLA-Permissive-2.0) + OpenStreetMap (Gulf, Egypt, Jordan: ODbL) which also gives the nearest street and district.
import duckdb,json,os,re,urllib.request,collections,math,osmium,shutil
x=urllib.request.urlopen('https://overturemaps-us-west-2.s3.amazonaws.com/?list-type=2&prefix=release/&delimiter=/').read().decode()
rel=sorted(re.findall(r'<Prefix>release/([^<]+)/</Prefix>',x))[-1];print('release',rel,flush=True)
c=duckdb.connect();c.execute("INSTALL httpfs;LOAD httpfs;SET s3_region='us-west-2';")
src=f"read_parquet('s3://overturemaps-us-west-2/release/{rel}/theme=places/type=place/*',hive_partitioning=1)"
AR=r'^(مسجد|جامع|مصلى|المسجد|الجامع)( |$)'
rows=c.execute(f"""select (bbox.xmin+bbox.xmax)/2,(bbox.ymin+bbox.ymax)/2,names.primary,addresses[1].freeform,addresses[1].locality,addresses[1].country,confidence,taxonomy.primary
 from {src} where names.primary is not null and (basic_category='muslim_place_of_worship' or regexp_matches(names.primary,'{AR}') or regexp_matches(lower(names.primary),'^(masjid|mosque) |( mosque| masjid)$'))""").fetchall()
print('overture',len(rows),flush=True)
P=[dict(lat=la,lng=ln,n=n.strip(),a=(a or '').strip(),l=(l or '').strip(),cc=cc,cf=cf) for ln,la,n,a,l,cc,cf,t in rows if cf is None or cf>=.3]
R=['asia/gcc-states','africa/egypt','asia/jordan']
def grid(la,ln,s): return (int(la//s),int(ln//s))
G=.0025;roads=collections.defaultdict(list);dist=collections.defaultdict(list);osm=[]
class H(osmium.SimpleHandler):
    def nm(s,t): return t.get('name:ar') or t.get('name') or ''
    def pow(s,t,la,ln):
        if t.get('amenity')=='place_of_worship' and t.get('religion')=='muslim' or t.get('building')=='mosque':
            n=s.nm(t);osm.append(dict(lat=la,lng=ln,n=n.strip(),a=(t.get('addr:street') or '').strip(),l='',cc='osm',cf=1))
    def node(s,o):
        t=o.tags
        if not len(t):return
        la,ln=o.location.lat,o.location.lon;s.pow(t,la,ln)
        if t.get('place') in('suburb','neighbourhood','quarter') and s.nm(t):dist[grid(la,ln,.02)].append((la,ln,s.nm(t)))
        if t.get('place') in('city','town') and s.nm(t):dist['c'].append((la,ln,s.nm(t),30 if t.get('place')=='city' else 8))
    def way(s,o):
        t=o.tags;hw=t.get('highway')
        try:
            if hw and hw not in('footway','path','steps','cycleway','service') and s.nm(t):
                n=s.nm(t);last=None
                for p in o.nodes:
                    la,ln=p.location.lat,p.location.lon
                    if last:
                        k=max(1,int(max(abs(la-last[0]),abs(ln-last[1]))/.0008))
                        for i in range(k):
                            a=last[0]+(la-last[0])*i/k;b=last[1]+(ln-last[1])*i/k;roads[grid(a,b,G)].append((a,b,n))
                    last=(la,ln)
            elif t.get('amenity')=='place_of_worship' or t.get('building')=='mosque':
                N=[(p.location.lat,p.location.lon) for p in o.nodes];s.pow(t,sum(a for a,_ in N)/len(N),sum(b for _,b in N)/len(N))
        except osmium.InvalidLocationError:pass
for r in R:
    f='/tmp/'+r.split('/')[-1]+'.pbf';urllib.request.urlretrieve(f'https://download.geofabrik.de/{r}-latest.osm.pbf',f);H().apply_file(f,locations=True,idx='flex_mem');print(r,len(osm),sum(map(len,roads.values())),flush=True)
def km(a,b,c_,d):return math.hypot((a-c_)*111.2,(b-d)*111.2*math.cos(math.radians(a)))
def near(T,la,ln,s,mx):
    g=grid(la,ln,s);best=(mx,'')
    for i in(-1,0,1):
        for j in(-1,0,1):
            for a,b,n in T.get((g[0]+i,g[1]+j),()):
                d=km(la,ln,a,b)
                if d<best[0]:best=(d,n)
    return best[1]
GEN=re.compile(r'^(ال)?(مسجد|جامع|مصلى)$|^(mosque|masjid|the mosque)$',re.I)
plain=lambda n:re.sub(r'[^a-z0-9\u0621-\u064a]','',re.sub(r'مسجد|جامع|masjid|mosque','',n.lower().replace('أ','ا').replace('إ','ا').replace('آ','ا').replace('ة','ه')))
out=[];seen=collections.defaultdict(list)
for m in sorted(osm,key=lambda m:not m['n'])+sorted(P,key=lambda m:-(m['cf'] or 0)):
    g=grid(m['lat'],m['lng'],.001);p=plain(m['n']);dup=None
    for i in(-1,0,1):
        for j in(-1,0,1):
            for q in seen[(g[0]+i,g[1]+j)]:
                d=km(m['lat'],m['lng'],q['lat'],q['lng'])
                if d<.045 or d<.1 and p and (p in plain(q['n']) or plain(q['n']) and plain(q['n']) in p):dup=q
    if dup:
        if m['n'] and not GEN.match(m['n']) and (not dup['n'] or GEN.match(dup['n'])):dup['n']=m['n']
        dup['a']=dup['a'] or m['a'];dup['l']=dup['l'] or m['l'];continue
    seen[g].append(m);out.append(m)
box=lambda m:34<=m['lng']<=60.5 and 12<=m['lat']<=33.6 or 24.5<=m['lng']<=37 and 21.5<=m['lat']<=32
cnt=collections.Counter();cells=collections.defaultdict(list);noname=0
for m in out:
    st=ds=ct=''
    if box(m):
        st=near(roads,m['lat'],m['lng'],G,.14);ds=near(dist,m['lat'],m['lng'],.02,1.8)
        C=[(km(m['lat'],m['lng'],a,b)/r,n) for a,b,n,r in dist['c'] if abs(a-m['lat'])<.4 and abs(b-m['lng'])<.4];ct=min(C)[1] if C and min(C)[0]<1 else ''
    if not m['n']:noname+=1
    n=m['n'] or ('مسجد في '+(st or ds) if (st or ds) else 'مسجد')
    a=m['a'] or st
    l='، '.join(v for v in ((('حي '+ds.replace('حي ','')) if ds else ''),m['l'] if m['l'] and not re.search('[a-z]',m['l'],re.I) else ct or m['l']) if v)
    cells[f"{math.floor(m['lat'])}_{math.floor(m['lng'])}"].append([round(m['lat'],5),round(m['lng'],5),n,a,l,1 if m['n'] else 0]);cnt[m['cc']]+=1
shutil.rmtree('m',ignore_errors=True);os.makedirs('m');tot=0
for k,v in cells.items():
    t=json.dumps(v,ensure_ascii=False,separators=(',',':'));tot+=len(t.encode());open(f'm/{k}.json','w').write(t)
json.dump({'release':rel,'count':len(out),'without a name':noname,'from':dict(cnt.most_common(40)),'files':len(cells),'bytes':tot},open('info.json','w'),ensure_ascii=False)
if os.path.exists('debug.json'):os.remove('debug.json')
print(open('info.json').read())
