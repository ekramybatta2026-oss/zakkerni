# Mosques of the whole world with names and addresses, from Overture Maps places (overturemaps.org), one small file per square degree.
import duckdb,json,os,re,urllib.request,collections
x=urllib.request.urlopen('https://overturemaps-us-west-2.s3.amazonaws.com/?list-type=2&prefix=release/&delimiter=/').read().decode()
rel=sorted(re.findall(r'<Prefix>release/([^<]+)/</Prefix>',x))[-1];print('release',rel)
c=duckdb.connect();c.execute("INSTALL httpfs;LOAD httpfs;SET s3_region='us-west-2';")
src=f"read_parquet('s3://overturemaps-us-west-2/release/{rel}/theme=places/type=place/*',hive_partitioning=1)"
cols=[r[0] for r in c.execute(f"describe select * from {src}").fetchall()];print(cols)
dbg={'cols':cols}
tests=[]
for col in ('categories.primary','taxonomy.primary','basic_category'):
    if col.split('.')[0] in cols: tests.append(col)
for t in tests: dbg[t]=c.execute(f"select {t} v,count(*) n from {src} where {t} ilike '%mosque%' or {t} ilike '%islam%' or {t} ilike '%worship%' group by 1 order by 2 desc limit 20").fetchall()
print(dbg);json.dump(dbg,open('debug.json','w'),default=str)
cond=' or '.join(f"{t} ilike '%mosque%'" for t in tests)
rows=c.execute(f"""select (bbox.xmin+bbox.xmax)/2 lng,(bbox.ymin+bbox.ymax)/2 lat,names.primary n,to_json(names.common) nc,addresses[1].freeform a,addresses[1].locality l,addresses[1].country cc,confidence cf,to_json(sources) so
 from {src} where ({cond}) and names.primary is not null""").fetchall()
print('rows',len(rows));cells=collections.defaultdict(list);cnt=collections.Counter();src_=collections.Counter()
for lng,lat,n,nc,a,l,cc,cf,so in rows:
    cnt[cc]+=1
    for s in json.loads(so or '[]'): src_[s.get('dataset')]+=1
    cells[f"{int(lat//1)}_{int(lng//1)}"].append([round(lat,5),round(lng,5),n.strip(),(a or '').strip(),(l or '').strip(),round(cf,2)])
print(cnt.most_common(25));print(src_)
os.makedirs('m',exist_ok=True);tot=0
for k,v in cells.items():
    t=json.dumps(v,ensure_ascii=False,separators=(',',':'));tot+=len(t.encode());open(f'm/{k}.json','w').write(t)
json.dump({'release':rel,'count':len(rows),'countries':dict(cnt),'sources':dict(src_)},open('info.json','w'))
print('files',len(cells),'bytes',tot)
