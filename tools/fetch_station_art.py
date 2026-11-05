from pathlib import Path
import json,urllib.request,concurrent.futures,io,re,unicodedata,difflib
from PIL import Image
st=json.loads(Path('.tmp/station-art-candidates.json').read_text(encoding='utf-8'));search=json.loads(Path('.tmp/logo-search.json').read_text(encoding='utf-8'))
manual={'araz':['https://arazfm.az'],'asan':['https://asanradio.az'],'avto':['https://avtofm.az'],'planet':['https://planetfm.az'],'naz':['https://nazradio.az'],'realfm':['https://realfm.az'],'kepez':['https://kepezfm.az'],'enerji':['https://radioenerji.az'],'ictimai':['https://itv.az'],'autolife':['https://autoliferadio.com'],'saglam':['https://saglamradio.az'],'bravo':['https://bravosupermarket.az'],'arazm':['https://arazmarket.az'],'rahatm':['https://rahatmarket.az'],'zvezda':['https://radiozvezda.ru'],'pioner':['https://pionerfm.ru'],'kp':['https://radiokp.ru'],'soloviev':['https://solovev.live'],'retro':['https://retrofm.ru'],'retro90':['https://retrofm.ru'],'retro70':['https://retrofm.ru'],'disc90':['https://dfm.ru'],'rusmix':['https://radiorecord.ru']}
def norm(t):
 t=unicodedata.normalize('NFKD',t.lower().replace('ə','e').replace('ı','i'));return ''.join(c for c in t if c.isalnum()).replace('радио','').replace('radio','').replace('fm','')
def get(u):
 with urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'}),timeout=8) as r:return r.read(3_000_000)
def work(a):
 urls=[]
 if a['logo']:urls.append(a['logo'])
 candidates=search[a['id']]
 # Avoid unrelated international/subchannel matches. Exact normalized name first.
 ranked=sorted(candidates,key=lambda b:difflib.SequenceMatcher(None,norm(a['name']),norm(b['name'])).ratio(),reverse=True)
 for b in ranked:
  if difflib.SequenceMatcher(None,norm(a['name']),norm(b['name'])).ratio()>=.78:urls.append(b['logo'])
 for b in a['candidates']:
  if b['score']>=1 and a['id']!='record':urls.append(b['logo'])
 if a['id']=='record':urls.insert(0,'https://www.radiorecord.ru/icons/apple-touch-icon.png')
 sites=manual.get(a['id'],[])
 for site in sites:
  try:
   from bs4 import BeautifulSoup
   soup=BeautifulSoup(get(site),'html.parser')
   from urllib.parse import urljoin
   for meta in soup.select('meta[property="og:image"],link[rel*="icon"]'):
    v=meta.get('content') or meta.get('href')
    if v:urls.append(urljoin(site,v))
  except Exception:pass
  urls.extend([site+'/apple-touch-icon.png',site+'/favicon.ico'])
 errors=[]
 for u in dict.fromkeys(urls):
  if not u or not u.startswith('http'):continue
  try:
   data=get(u);im=Image.open(io.BytesIO(data));im.seek(0);im=im.convert('RGBA');im.thumbnail((192,192),Image.Resampling.LANCZOS)
   if min(im.size)<16:continue
   canvas=Image.new('RGBA',(192,192),(20,25,38,255));canvas.alpha_composite(im,((192-im.width)//2,(192-im.height)//2));p=Path('app/src/main/assets/stations');p.mkdir(parents=True,exist_ok=True);canvas.convert('RGB').save(p/(a['id']+'.webp'),'WEBP',quality=85)
   return {'id':a['id'],'name':a['name'],'source':u,'status':'downloaded'}
  except Exception as e:errors.append(str(e)[:90])
 return {'id':a['id'],'name':a['name'],'status':'missing','errors':errors[-2:]}
res=list(concurrent.futures.ThreadPoolExecutor(10).map(work,st));Path('output/branding/station-art-sources.json').write_text(json.dumps(res,ensure_ascii=False,indent=2),encoding='utf-8')
print('downloaded',sum(r['status']=='downloaded' for r in res),'missing',[r['id'] for r in res if r['status']=='missing'])
