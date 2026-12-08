from pathlib import Path
from zipfile import ZipFile
from PIL import Image
from io import BytesIO
import shutil,subprocess,time,json
ROOT=Path(__file__).resolve().parent
WORK=ROOT.parents[1];BASE=WORK.parent;OUT=BASE/'outputs';SERVER=WORK/'mcmmo-runtime-audit/server'
RUN=ROOT/('run-'+str(time.time_ns()));RUN.mkdir()
JAVA='C:/Program Files/Java/jdk-25.0.4/bin/java.exe'
NODE='C:/Users/VOS-User/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/bin/node.exe'
saved=[];installed=[];process=None;child=None
def stage(source,target):
 assert target.resolve().is_relative_to(SERVER.resolve())
 if target.exists():
  backup=RUN/('backup-'+str(len(saved)));shutil.move(target,backup);saved.append((backup,target))
 target.parent.mkdir(parents=True,exist_ok=True)
 if source.is_dir():shutil.copytree(source,target)
 else:shutil.copy2(source,target)
 installed.append(target)
def main():
 global process,child
 cp=';'.join(str(p) for p in (WORK/'cloud-fishing/lib').glob('*.jar'))+';'+str(WORK/'cloud-fishing/build/libs/CloudFishing-0.1.10.jar')
 classes=RUN/'classes';classes.mkdir()
 subprocess.run([str(Path(JAVA).with_name('javac.exe')),'-encoding','UTF-8','-cp',cp,'-d',str(classes),str(ROOT/'FishingAudit.java')],check=True)
 shutil.copy2(ROOT/'plugin.yml',classes/'plugin.yml')
 subprocess.run([str(Path(JAVA).with_name('jar.exe')),'cf',str(RUN/'FishingAudit.jar'),'-C',str(classes),'.'],check=True)
 for old in ['BadgeAudit.jar','CombatAudit.jar','EnhanceProbe.jar']:
  target=SERVER/'plugins'/old
  if target.exists():backup=RUN/('old-'+old);shutil.move(target,backup);saved.append((backup,target))
 for directory in ['CloudFishing','FishingAudit','XConomy','Vault']:
  target=SERVER/'plugins'/directory
  if target.exists():backup=RUN/('old-'+directory);shutil.move(target,backup);saved.append((backup,target))
  installed.append(target)
 for source,target in [('C:/Users/VOS-User/Desktop/[X-点券货币]XConomy-Paper-2.26.3.jar','XConomy.jar'),('C:/Users/VOS-User/Desktop/[V-基础前置]VaultUnlocked-2.20.3.jar','Vault.jar')]:stage(Path(source),SERVER/'plugins'/target)
 # 最终复核使用用户桌面26.3核心，保留原验证核心及其派生版本文件。
 stage(Path('C:/Users/VOS-User/Desktop/shiroha-paperclip-26.3.local-SNAPSHOT.jar'),SERVER/'server.jar')
 version=SERVER/'versions/26.3'
 if version.exists():
  backup=RUN/'old-version-26.3';shutil.move(version,backup);saved.append((backup,version))
 installed.append(version)
 for folder in ['CloudFishing-主世界1000种2D鱼-3.0.0','CloudFishing-五类25把2D鱼竿-1.3.0','CloudFishing-12种2D鱼饵-1.0.0','CloudFishing-字体动画音效-1.5.0']:
  parent=OUT/folder/'plugins/CraftEngine/resources'
  for source in parent.iterdir():stage(source,SERVER/'plugins/CraftEngine/resources'/source.name)
 stage(WORK/'cloud-fishing/build/libs/CloudFishing-0.1.10.jar',SERVER/'plugins/CloudFishing.jar')
 stage(RUN/'FishingAudit.jar',SERVER/'plugins/FishingAudit.jar')
 result={'ready':False,'target':'Shiroha-Folia 26.3 / CE 26.9.2','run':str(RUN)}
 with (RUN/'server.log').open('wb') as log:
  process=subprocess.Popen([JAVA,'-Xms512M','-Xmx3G','-XX:ActiveProcessorCount=4','-Dfile.encoding=UTF-8','-Dterminal.jline=false','-Dterminal.ansi=false','-Dlog4j.configurationFile=log4j2-test.xml','-jar','server.jar','--nogui'],cwd=SERVER,stdin=subprocess.PIPE,stdout=log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
  print('FISHING_AUDIT_PID',process.pid,flush=True)
  start=time.monotonic()
  while process.poll() is None and time.monotonic()-start<90:
   text=(RUN/'server.log').read_text('utf-8',errors='replace')
   if 'Done (' in text:result['ready']=True;break
   time.sleep(.5)
  if result['ready']:
   # 等启动时CE异步加载完成后再生成，避免与初始化缓存任务重叠。
   time.sleep(6);process.stdin.write(b'ce reload all\n');process.stdin.flush();time.sleep(5)
   with (RUN/'client.log').open('wb') as clientlog:
    child=subprocess.Popen([NODE,str(ROOT/'client.cjs'),str(RUN/'client-result.json')],stdout=clientlog,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
    result['clientExit']=child.wait(timeout=245);child=None
   with ZipFile(SERVER/'plugins/CraftEngine/generated/resource_pack.zip') as z:
    glyphs=json.loads(z.read('assets/cloudx_fishing/font/hud.json'));result['fontGlyphs']=sum(len(row) for p in glyphs['providers'] if p['type']=='bitmap' for row in p['chars'])
    assert result['fontGlyphs']==328
    prompt=json.loads(z.read('assets/cloudx_fishing/font/prompt_small.json'));result['smallFontGlyphs']=sum(c!='\0' for p in prompt['providers'] if p['type']=='bitmap' for row in p['chars'] for c in row);assert result['smallFontGlyphs']>400
    sounds=json.loads(z.read('assets/cloudx_fishing/sounds.json'));assert len(sounds)==20
    for cue in sounds.values():
     if cue['sounds'][0].get('type')!='event':assert z.read('assets/'+cue['sounds'][0]['name'].replace(':','/sounds/')+'.ogg').startswith(b'OggS')
    for type in ['lure','pole','iso','surf','fly']:
     for tier in ['platinum','gold','diamond','alloy','crystal']:
      model=json.loads(z.read(f'assets/cloudx_fishing/items/rod_{type}_{tier}.json'))
      assert 'fishing_rod/cast' in json.dumps(model),f'rod cast condition {type}/{tier}'
    result['generatedResourceChecks']='PASS'
   if result.get('clientExit')==0:
    process.stdin.write(b'stop\n');process.stdin.flush();process.wait(timeout=45);result['firstServerExit']=process.returncode
    # 原地重启验证history持久化；仍在同一隔离服，退出finally时恢复全部原配置。
    with (RUN/'restart.log').open('wb') as restartlog:
     process=subprocess.Popen([JAVA,'-Xms512M','-Xmx3G','-XX:ActiveProcessorCount=4','-Dfile.encoding=UTF-8','-Dterminal.jline=false','-Dterminal.ansi=false','-Dlog4j.configurationFile=log4j2-test.xml','-jar','server.jar','--nogui'],cwd=SERVER,stdin=subprocess.PIPE,stdout=restartlog,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
     started=time.monotonic()
     while process.poll() is None and time.monotonic()-started<90:
      if 'Done (' in (RUN/'restart.log').read_text('utf-8',errors='replace'):break
      time.sleep(.5)
     with (RUN/'restart-client.log').open('wb') as clientlog:
      child=subprocess.Popen([NODE,str(ROOT/'client.cjs'),str(RUN/'restart-client-result.json'),'resume'],stdout=clientlog,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
      result['persistenceClientExit']=child.wait(timeout=40);child=None
  return result
result={}
try:result=main()
except Exception as error:result['error']=repr(error)
finally:
 if child and child.poll() is None:child.terminate();child.wait(timeout=5)
 if process and process.poll() is None:
  process.stdin.write(b'stop\n');process.stdin.flush()
  try:process.wait(timeout=45)
  except subprocess.TimeoutExpired:process.terminate();process.wait(timeout=10)
 result['serverExit']=process.returncode if process else None
 # 留下实测配置、密钥和日志在隔离run目录，恢复服务器原文件；路径全部先验。
 for target in reversed(installed):
  assert target.resolve().is_relative_to(SERVER.resolve())
  if target.exists():shutil.move(target,RUN/('tested-'+str(len(list(RUN.iterdir())))))
 for backup,target in reversed(saved):shutil.move(backup,target)
 result['pass']=result.get('clientExit')==0 and result.get('serverExit')==0 and result.get('persistenceClientExit')==0 and result.get('generatedResourceChecks')=='PASS'
 (RUN/'runtime-result.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),'utf-8')
 (ROOT/'latest-run.txt').write_text(str(RUN),'utf-8')
 print(json.dumps(result,ensure_ascii=False),flush=True)
raise SystemExit(0 if result['pass'] else 1)
