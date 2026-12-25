"""python build_atlas_icons.py 输出目录。离线依赖 Pillow 和 resvg-py 0.6.0。"""
import json
import re
import sys
from pathlib import Path
from atlas_menu_art import menu_icons
from atlas_water_art import water_icons
from icon_paint import render


def build(root):
    icons = menu_icons() | water_icons()
    res = Path(__file__).resolve().parents[1]/"src/main/resources"
    names = set(re.findall(r"^  minecraft:(\w+):", (res/'pools.yml').read_text('utf8'), re.M))
    if names != {key[6:] for key in icons if key.startswith('water_')} or len(icons)!=73:
        raise ValueError('请核对图鉴水域与图标 ID')
    root.mkdir(parents=True,exist_ok=True)
    (root/'pack.yml').write_text('''# 资源包显示名，字符串。
name: CloudFishing Atlas
# 作者名称，字符串。
author: xiaota888
# 资源版本，语义化版本号。
version: 2.1.1
# 图鉴模型命名空间，须与插件一致。
namespace: cloudx_fishing
# 资源简介，单行文本。
description: 钓鱼系统总菜单与五类水域图鉴
''','utf8')
    assets=root/'resourcepack/assets/cloudx_fishing'
    for sub in ['items/atlas','models/item/atlas','textures/item/atlas']:
        (assets/sub).mkdir(parents=True,exist_ok=True)
    for name,art in icons.items():
        img=render(art)
        img.save(assets/f'textures/item/atlas/{name}.png')
        ref='cloudx_fishing:item/atlas/'+name
        (assets/f'items/atlas/{name}.json').write_text(json.dumps({'model':{'type':'minecraft:model','model':ref}}),'utf8')
        (assets/f'models/item/atlas/{name}.json').write_text(json.dumps({'parent':'minecraft:item/generated','textures':{'layer0':ref}}),'utf8')
if __name__=='__main__': build(Path(sys.argv[1]))
