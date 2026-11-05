import json,urllib.request,concurrent.futures,subprocess
from pathlib import Path
r=json.loads(Path('.tmp/record-stations.json').read_text(encoding='utf-8'))['result']['stations']
selection={'russianhits':'POP','khity-vsekh-vremen':'POP','russiangold':'POP','gop':'CHANSON','nashashlyki':'CHANSON','rock':'ROCK','gold':'RETRO','1980':'RETRO','record00':'RETRO','naft':'RETRO','rv19':'RETRO','mdl':'RELAX','chil':'RELAX','chillhouse':'RELAX','summerlounge':'RELAX','lofi':'RELAX','ambient':'RELAX','symph':'CLASSICAL','recordclassix':'CLASSICAL','deti':'KIDS','rap':'HIPHOP','rapclassics':'HIPHOP','yo':'HIPHOP','mf':'HIPHOP','pump':'DANCE','mix':'DANCE','rmx':'DANCE','bighits':'DANCE','melodic':'DANCE','tm':'DANCE','phonk':'DANCE','trancehits':'DANCE','drumhits':'DANCE','vip':'DANCE','brks':'DANCE','liquidfunk':'DANCE','club':'DANCE','goa':'DANCE','techno':'DANCE','trop':'DANCE','techouse':'DANCE','trap':'HIPHOP','eurodance':'RETRO','synth':'DANCE','discofunk':'JAZZ','reggae':'POP'}
a=[]
for x in r:
 if x['prefix'] not in selection:continue
 u=x.get('stream_64')
 if not u:continue
 a.append(dict(id='rec_'+x['prefix'].replace('-','_'),name='Record '+x['title'],url=u,genre=selection[x['prefix']],logo=x.get('icon_fill_colored') or x.get('bg_image'),source='https://www.radiorecord.ru/api/stations/'))
for x in json.loads(Path('.tmp/shanson-candidates.json').read_text(encoding='utf-8')):
 if x['name'] not in ['Калина Красная','Высоцкий','Мурка FM','Джокер','Ночной звонок','Шансон без цензуры','Wow Music Шансон']:continue
 id={'Калина Красная':'kalina','Высоцкий':'vysotsky','Мурка FM':'murka','Джокер':'joker','Ночной звонок':'nochnoy','Шансон без цензуры':'shanson_uncensored','Wow Music Шансон':'wow_shanson'}[x['name']]
 a.append(dict(id=id,name=x['name'],url=x['url_resolved'],genre='CHANSON',logo=x['favicon'],source='https://www.radio-browser.info/'))
def check(x):
 try:
  p=subprocess.run(['ffprobe','-v','error','-rw_timeout','7000000','-analyzeduration','1000000','-probesize','32768','-show_entries','stream=codec_name,bit_rate','-of','json',x['url']],capture_output=True,timeout=13)
  streams=json.loads(p.stdout or b'{}').get('streams',[])
  if not streams:return dict(x,verified=False)
  fmt=streams[0];br=int(fmt.get('bit_rate',0))//1000
  return dict(x,verified=True,bitrate=br if br>0 else (64 if x['id'].startswith('rec_') else 0),codec=fmt['codec_name'].upper())
 except:return dict(x,verified=False)
res=list(concurrent.futures.ThreadPoolExecutor(8).map(check,a));Path('.tmp/expanded-stations.json').write_text(json.dumps(res,ensure_ascii=False,indent=2),encoding='utf-8');print('verified',sum(x['verified'] for x in res),'failed',[x['id'] for x in res if not x['verified']])
