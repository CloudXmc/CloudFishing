from pathlib import Path
from zipfile import ZipFile,ZIP_DEFLATED
import json,shutil,hashlib,sys,re

ROOT=Path(__file__).resolve().parent;BASE=ROOT.parents[1];OUT=BASE/'outputs';VERSION='0.1.10'
RUN=Path((ROOT/'audit/latest-run.txt').read_text('utf-8'))
result=json.loads((RUN/'runtime-result.json').read_text('utf-8'));assert result['pass'],result
build_log=(BASE/'work/cloud-fishing-build.log').read_text('utf-8')
assert 'BUILD SUCCESSFUL' in build_log
core_assertions=int(re.search(r'assertions=(\d+)',build_log).group(1))
assert result['pass'] and result['smallFontGlyphs']>=464
DEST=OUT/f'CloudFishing-{VERSION}-完整包';DEST.mkdir(exist_ok=True)
JAR=ROOT/f'build/libs/CloudFishing-{VERSION}.jar'
shutil.copy2(JAR,OUT/JAR.name);(DEST/'plugins').mkdir(exist_ok=True);shutil.copy2(JAR,DEST/'plugins'/JAR.name)
config=DEST/'plugins/CloudFishing';config.mkdir(exist_ok=True)
for name in ['config.yml','messages.yml','gui.yml','rods.yml','pools.yml']:shutil.copy2(ROOT/'src/main/resources'/name,config/name)
packs=['CloudFishing-主世界1000种2D鱼-3.0.0','CloudFishing-五类25把2D鱼竿-1.3.0','CloudFishing-12种2D鱼饵-1.0.0','CloudFishing-字体动画音效-1.5.0']
for folder in packs:shutil.copytree(OUT/folder/'plugins/CraftEngine',DEST/'plugins/CraftEngine',dirs_exist_ok=True)
shutil.copy2(ROOT/'README.md',DEST/'安装与玩法.md');shutil.copy2(ROOT/'README.md',OUT/f'CloudFishing-{VERSION}-安装与玩法.md')
shutil.copy2(OUT/'CloudFishing-字体动画音效-1.5.0/音效许可.md',DEST/'音效许可.md')
shutil.copy2(OUT/'CloudFishing-字体动画音效-1.5.0/来源许可网页.html',DEST/'音效来源许可.html')
previews=DEST/'预览';previews.mkdir(exist_ok=True)
for name in ['CloudFishing-饱食度上方HUD位置.png','CloudFishing-字体HUD动画.gif','CloudFishing-25把2D鱼竿-预览.png','CloudFishing-12种鱼饵-预览.png','CloudFishing-1000种鱼-完整总览.png','CloudFishing-1000种鱼-完整浏览.html']:shutil.copy2(OUT/name,previews/name)

client=json.loads((RUN/'client-result.json').read_text('utf-8'));restart=json.loads((RUN/'restart-client-result.json').read_text('utf-8'))
report=f'''# CloudFishing {VERSION} 验证记录

基准：本地Shiroha/Folia26.3、Java25、CE26.9.2。最终使用桌面shiroha-paperclip-26.3.local-SNAPSHOT.jar与用户提供的CE，协议客户端1.21.11经ViaVersion连接。客户端协议测试不能代替26.3真实客户端视觉/听感验收。

- 构建及{core_assertions:,}项核心断言通过；Jar不嵌入Bukkit、Adventure、CE、Vault等依赖。
- 特殊竿右键限频：抛竿/等待收竿0.75秒、游戏输入0.2秒；100次立即连点不会提前收竿或额外损耗，菜单二次确认至少间隔0.3秒。限频表只含UUID/时间，容量4096，退出/重载/禁用清理。
- 5种玩法×5档默认难度×100种子可完成；每次轨迹不同、同tick右键不能叠加进度。
- CE构建1037种物品：25竿、12饵、1000鱼。25竿含抛线条件模型，原版16像素二维风格。
- 328个HUD字形、{result['smallFontGlyphs']}个小字字体字形、20个声音事件生成校验通过；协议收到全部20类音效。字体位置按26.3 HUD字节码算出，已生成位置示意图，未声称是真人实机截图。
- 初始100耐久PDC、0/1/2点随机扣损与Lore同步、耗尽移除。真实抛竿被取消不扣饵/次数；饵在背包而非副手拒绝。普通竿也须副手饵，只有成功才扣1；空竿不扣。
- 真实抛竿→插件水域等待→插件咬钩→途中变招→抬头→签名奖励通过（原版BITE计数0），本轮耗时{client['catchElapsedMs']/1000:.1f}秒，鱼竿随机扣0～2点、饵64→63、活动会话归0。未伪造原版CAUGHT_FISH来替代这项验证；插件等待按默认4～28秒真实计时，原版等待设长且不参与判定。
- 特殊竿原版CAUGHT_FISH及派生事件的物品/经验在LOWEST取消；终结后鱼钩下一tick移除前的结算也拒绝。真实成功钓获经验为0、仅收到1条自定义鱼。
- 手持物品切换取消钓鱼且动作栏清空。配置重载使旧会话与旧报价失效。
- 100m与1g/1mm签名读写及自动量纲Lore通过；后退/反拉纯逻辑可完成，左右摆头解除yaw且pitch保持自由；物理拖动安全判定需真人感受。
- 真实奖励严格两行Lore、合法星级/体型、HMAC签名；CE样品、篡改数据拒绝回收。
- 白玻璃边框原文保持；展示物不含可出售的真实签发数据。三秒估价期间的提前点击拒绝，切换鱼重新计时、关窗与重载使任务失效。每次扣1条：64→63，真实XConomy仅到账单条价格；明确失败恢复64，注入异常保留63且仅记录已扣1条，重复确认不重复付款。
- 操作提示使用小字字体，奖励两行显示鱼名、星级和重量/长度，协议检查通过。图形HUD去掉后退/挣脱汉字，保留进度与张力百分比。展示小数最多2位。
- 5档价格端点与硬上限：最低10，普通至神话10000，传说100000。
- 首钓只播一次；同种鱼1→2→2→1→2.5kg只触发两次纪录。默认次数100/500/1000/2000/3000/4000/5000边界断言通过，101次模拟成功仅播一次100次公告。
- 同一隔离服完整关服再启动，首次、全服纪录、100次已公告档位均保留，未重复播报。模拟次数只写隔离测试玩家，不随安装包发布。
- 公告带会话中的真实档位和竿型，格式为“玩家名 使用钻石路亚竿，钓获了……”，并检查参考色板格式。

三轮复核：

1. 功能范围：只改CloudFishing；满级鱼收集任务暂不做；LiEnhance语言附件只参考；无mcMMO调用与配方。
2. Folia/性能：缓存检测、官方调度封装、实体最少1tick，业务不直接调用旧调度；鱼钩只向玩家传不可变坐标/群系快照；背包与音效在玩家Entity。共享会话表并发安全，工作线程只处理纯数值/文件。未注册规则列举的五类事件。
3. 生命周期：会话退出/换槽/超时/重载清理；终结鱼钩在下一tick移除前保留取消标记，避免再次走原版收鱼。配置IO队列1、纪录IO队列512、全服鱼种纪录上限4096，无离线Player缓存。禁用停止接单与后续公告。

已知界限：未知Vault经济提供者的同步IO和跨崩溃记账语义未获源码保证；已额外验证用户提供的XConomy/VaultUnlocked真实回收到账，其他经济提供者未逐个实测。高并发跨Region压力与真人客户端缩放/氧气条/坐骑覆盖未做长时间实测。其他核心版本需重验。硬退出可能丢失尚未处理的里程碑队列，已公告内容先落盘。热卸载第三方插件管理器不属于已验证更新方式。

初轮发现的CE启动/重载重叠缓存异常已通过等待初始化完成后重新生成验证；未修改CE Jar。日志中EXPECTED_TEST_PROVIDER_EXCEPTION为主动注入的经济异常；Windows OSHI/Perflib采集与Minecraft服务网络超时为环境提示，不归为插件通过条件。隔离验证服已按stop关闭，手动测试服由当前会话控制。
'''
(DEST/'验证报告.md').write_text(report,'utf-8');(OUT/f'CloudFishing-{VERSION}-验证报告.md').write_text(report,'utf-8')
verify=DEST/'验证';verify.mkdir(exist_ok=True)
for name in ['runtime-result.json','client-result.json','restart-client-result.json','server.log','restart.log']:shutil.copy2(RUN/name,verify/name)
shutil.copy2(BASE/'work/cloud-fishing-build.log',verify/'build.log')

def zipdir(folder,target):
 with ZipFile(target,'w',ZIP_DEFLATED) as z:
  for p in sorted(folder.rglob('*')):
   if p.is_file():z.write(p,p.relative_to(folder))

zipdir(DEST,OUT/f'CloudFishing-{VERSION}-完整包.zip')
with ZipFile(OUT/f'CloudFishing-{VERSION}-CE独立资源包.zip','w',ZIP_DEFLATED) as z:
 for p in (DEST/'plugins/CraftEngine').rglob('*'):
  if p.is_file():z.write(p,p.relative_to(DEST))
 for name in ['音效许可.md','音效来源许可.html']:z.write(DEST/name,name)

# 独立客户端包仅含钓鱼命名空间，避免带入测试服LiEnhance角标和其他模型。
assets={}
for folder in packs:
 for p in (OUT/folder/'plugins/CraftEngine/resources').rglob('*'):
  if p.is_file() and '/resourcepack/assets/' in p.as_posix():
   name='assets/'+p.as_posix().split('/resourcepack/assets/',1)[1]
   if name in assets:assert assets[name]==p.read_bytes(),name
   assets[name]=p.read_bytes()
for manifest in ['CloudFishing-主世界1000种2D鱼-3.0.0/鱼类清单.json','CloudFishing-五类25把2D鱼竿-1.3.0/鱼竿清单.json','CloudFishing-12种2D鱼饵-1.0.0/鱼饵清单.json']:
 for item in json.loads((OUT/manifest).read_text('utf-8')):
  leaf=item['id'].split(':')[1]
  definition=item.get('definition') or {'model':{'type':'minecraft:model','model':item.get('model','cloudx_fishing:item/'+leaf)}}
  assets[f'assets/cloudx_fishing/items/{leaf}.json']=json.dumps(definition,ensure_ascii=False).encode('utf-8')
with ZipFile(OUT/f'CloudFishing-{VERSION}-客户端资源包.zip','w',ZIP_DEFLATED) as z:
 for name,data in assets.items():z.writestr(name,data)
 z.writestr('pack.mcmeta',json.dumps({'pack':{'description':'CloudFishing / xWtree / CloudXmc','min_format':[97,1],'max_format':[97,1]}}))
 z.write(DEST/'音效许可.md','音效许可.md')

deps='# 编译依赖（统一lib目录、compileOnly，不随插件Jar打包）\n\nJava25、Gradle9.4；游戏核心/CE/API使用服务器对应版本。运行时由Paper下游提供Adventure/MiniMessage，CE/Vault作为插件前置提供；不额外下载重复副本。\n\n'
for p in sorted((ROOT/'lib').glob('*.jar')):deps+=f'- {p.name} SHA256 `{hashlib.sha256(p.read_bytes()).hexdigest()}`\n'
(ROOT/'lib/DEPENDENCIES.md').write_text(deps,'utf-8')
with ZipFile(OUT/f'CloudFishing-{VERSION}-源码.zip','w',ZIP_DEFLATED) as z:
 for folder in ['src','audit']:
  for p in (ROOT/folder).rglob('*'):
   if p.is_file() and not any(x.startswith('run-') or x=='__pycache__' for x in p.relative_to(ROOT).parts) and p.name!='latest-run.txt':z.write(p,p.relative_to(ROOT))
 for name in ['README.md','REVIEW.md','GUI-REVIEW.md','build.gradle.kts','gradle.properties','settings.gradle.kts','package_release.py','lib/DEPENDENCIES.md']:z.write(ROOT/name,name)
 for folder in ['fishing-models','fishing-rods','fishing-baits','fishing-audio']:
  for p in (BASE/'work'/folder).glob('*.py'):z.write(p,Path('art')/folder/p.name)
 z.write(BASE/'work/fishing-audio/sfx.zip','art/fishing-audio/sfx.zip')
 z.write(DEST/'音效许可.md','art/音效许可.md')

hashes={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in OUT.glob(f'CloudFishing-{VERSION}*') if p.is_file() and not p.name.endswith('-SHA256.json')}
(OUT/f'CloudFishing-{VERSION}-SHA256.json').write_text(json.dumps(hashes,ensure_ascii=False,indent=2),'utf-8')
print(json.dumps({'version':VERSION,'checks':result,'files':[{ 'name':name,'bytes':(OUT/name).stat().st_size} for name in hashes]},ensure_ascii=False))
