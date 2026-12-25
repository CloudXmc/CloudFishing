"""将鱼、竿、鱼饵、隐藏鱼及展示图标汇入 CE 物品浏览器。参数为原资源根和暂存根。"""
import sys,re
from pathlib import Path
base,out=map(Path,sys.argv[1:3])
atlas=out/'cloudx_fishing_atlas'
conf=atlas/'configuration'
conf.mkdir(parents=True,exist_ok=True)
res=Path(__file__).resolve().parents[1]/"src/main/resources"
names=dict(re.findall(r"^  minecraft:(\w+):\n    #[^\n]+\n    display-name: '([^']+)'",(res/'pools.yml').read_text("utf8"),re.M))
for name,kind in [('cloudx_fishing','fish'),('cloudx_fishing_baits','baits'),('cloudx_fishing_rods','rods')]:
 path=Path(name)/'configuration/categories.yml'
 text=(base/path).read_text('utf8')
 if not re.search(r'^  cloudx_fishing:'+kind+r':\n(?:    #[^\n]*\n)*    hidden: true$',text,re.M):
  text=text.replace('  cloudx_fishing:'+kind+':\n','  cloudx_fishing:'+kind+':\n    # 仅从钓鱼系统目录进入。布尔值。\n    hidden: true\n',1)
 (out/path).parent.mkdir(parents=True,exist_ok=True)
 (out/path).write_text(text,'utf8')
labels=dict(zip("all back close collection directory filter_all filter_caught filter_missing group_forest group_ocean group_plains group_river group_snow guide hub_admin hub_atlas hub_cancel hub_career hub_info hub_rank hub_sell loading next no_waters none page previous tier_advanced tier_common tier_hidden tier_legendary tier_mythic tier_rare".split(),
 "全部鱼种 返回 关闭 收集进度 水域目录 全部筛选 已收集 未收集 森林丛林 海洋海岸 平原旱地 河流湿地 雪原针林 教程 管理 图鉴 取消 生涯 查看钓具 排行榜 回收 加载中 下一页 暂无水域 暂无鱼种 页码 上一页 高级 普通 隐藏 传说 神话 稀有".split()))
labels.update({'water_'+k:v for k,v in names.items()})
assert set(labels)=={p.stem for p in (atlas/'resourcepack/assets/cloudx_fishing/items/atlas').glob('*.json')}
mapping='# 图鉴图标映射。取值为本包 items/atlas 目录的模型文件名，不写扩展名。\nicons:\n'
items='# 纯展示图标，带独立物品 ID，无法作为钓具或鱼获结算。\nitems:\n'
for k,title in labels.items():
 if not k.startswith('hub_'):mapping+=f'  # {title}图标，使用小写字母、数字、下划线。\n  {k}: {k}\n'
 items+=f"""  # {title}图标，固定 CE 标识。
  cloudx_fishing:icon_{k}:
    # 无使用动作的原版载体。
    material: minecraft:paper
    # 显示属性。
    data:
      # 单行 MiniMessage 名称。
      item_name: '<!i><#a5f3fc>{title}图标'
    # 资源模型路径，不含扩展名。
    model: cloudx_fishing:item/atlas/{k}
"""
(res/'atlas/icons.yml').write_text(mapping,'utf8')
(conf/'icons.yml').write_text(items,'utf8')
s='# 钓鱼系统物品浏览器。子目录均隐藏于顶层，使用井号引用。\ncategories:\n'
def category(k,title,icon,entries):
 global s
 s+=f"""  # {title}分类，唯一标识。
  cloudx_fishing:{k}:
    # 名称支持单行 MiniMessage。
    name: '<!i><gradient:#8df5ec:#ffdf99>{title}</gradient>'
    # 显示图标，填已注册物品 ID。
    icon: cloudx_fishing:{icon}
    # true 仅在父级显示，false 为顶层。
    hidden: {"false" if k=="system" else "true"}
    # 排列权重，整数越大越靠前。
    priority: 10
    # 有序物品 ID 或井号开头的子目录。
    list:
"""
 for e in entries:
  value=('#' if e.startswith('#') else '')+'cloudx_fishing:'+e.lstrip('#')
  s+=f"      - '{value}'\n"
category('system','钓鱼系统','icon_hub_atlas',['#fish','#special_fish','#rods','#baits','#art'])
category('special_fish','隐藏鱼类','oh_jing_jing',['rainbow_fish','golden_fish_32k','cloud_fish','oh_jing_jing'])
category('art','图鉴与界面图标','icon_group_ocean',['#art_waters','#art_tools'])
for k,title,icon,water in [('art_waters','水域图标','icon_water_river',True),('art_tools','分类与操作图标','icon_guide',False)]:
 category(k,title,icon,['icon_'+key for key in labels if key.startswith('water_')==water])
(conf/'categories.yml').write_text(s,'utf8')
