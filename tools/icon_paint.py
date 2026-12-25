"""绘制 64 单位的圆角矢量图标。仅离线制包依赖 Pillow 与 resvg-py。"""
import io
from PIL import Image
import resvg_py

INK = '#202b3a'
LIGHT = '#fffdf4'
# 从左上到右下依次为受光、固有色和阴影，轮廓随材质调色。
PALETTES = {
    'gold': ('#ffecac','#dca64d','#975429','#573626'),
    'lemon':('#fff2ba','#e8c16c','#ba8032','#634529'),
    'coral':('#ffad82','#d75742','#862b33','#582537'),
    'peach':('#ffc083','#df8050','#ac4343','#633134'),
    'pink': ('#fff0dc','#edafad','#b75c74','#692f4f'),
    'violet':('#c5b6e1','#846da9','#4e3b6d','#342942'),
    'iris':('#9faedb','#6578ae','#3d4273','#292849'),
    'blue':('#a5dcf4','#509dca','#265182','#19304c'),
    'sea':('#a1e2e0','#449da9','#195874','#142e44'),
    'mint':('#a5e5cf','#49a28b','#226864','#173e42'),
    'lime':('#d9df86','#8eb953','#377955','#2e4732'),
    'pine':('#98cd89','#509b6e','#25625e','#193737'),
    'ice': ('#f8fbfe','#b0d7ec','#638dad','#354e6c'),
    'white':('#fff8d9','#f4e1b9','#c59056','#7d4a35'),
    'stone':('#e6eded','#9eb7bf','#586e86','#30334a'),
    'wood':('#e5b882','#ad6841','#763b2c','#3d2531'),
    'plum':('#e0a8d0','#ad5f9a','#714583','#45243e'),
    'navy':('#849bb3','#4e6282','#303a58','#212239'),
    'rainbow':('#f7d787','#d47394','#756ab7','#323967'),
}

def path(d, fill='none', edge=None, w=3, opacity=1):
    stroke = f' stroke="{edge}" stroke-width="{w*.78}"' if edge else ''
    return f'<path d="{d}" fill="{fill}"{stroke} opacity="{opacity}"/>'

def line(d, color=LIGHT, w=2, opacity=1):
    return path(d, 'none', color, w, opacity)

def ellipse(x,y,rx,ry,c,edge=None,w=3,opacity=1):
    stroke = f' stroke="{edge}" stroke-width="{w*.78}"' if edge else ''
    return f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="{c}"{stroke} opacity="{opacity}"/>'

def dot(x,y,r,c=LIGHT,edge=None,w=3,opacity=1):
    return ellipse(x,y,r,r,c,edge,w,opacity)

def group(art, transform):
    return f'<g transform="{transform}">{art}</g>'

def place(art,x=32,y=32,scale=1,angle=0):
    return group(art, f'translate({x} {y}) rotate({angle}) scale({scale}) translate(-32 -32)')

def paint(p):
    return f'url(#{p})'

def shape(d,p,w=3,edge=None):
    return path(d,paint(p),edge or PALETTES[p][3],w)

def ball(x,y,r,p,w=3):
    return dot(x,y,r,f'url(#ball-{p})',PALETTES[p][3],w)

def twinkle(x,y,r=5,p='lemon',w=1.4):
    return place(shape('M32 6 Q35 28 54 32 Q35 35 32 58 Q28 36 10 32 Q28 28 32 6Z',
                       p,w*26/r),x,y,r/26)

def eye(x,y,r=3):
    return dot(x,y,r,INK)+dot(x-.27*r,y-.35*r,.34*r)



def streak(d,w=2.6):
    return line(d,LIGHT,w*.74,.69)

def defs():
    gradients=[]
    for name,(a,b,c,_) in PALETTES.items():
        colors = f'<stop stop-color="{a}"/><stop offset=".40" stop-color="{b}"/><stop offset="1" stop-color="{c}"/>'
        gradients.append(f'<linearGradient id="{name}" x1=".32" y1="0" x2=".63" y2="1">{colors}</linearGradient>')
        gradients.append(f'<radialGradient id="ball-{name}" cx=".33" cy=".18" r=".85">{colors}</radialGradient>')
    return '<defs>'+''.join(gradients)+'</defs>'

def render(art,size=48):
    # 按可见边界统一光学尺寸，四边给箱子格保留空白。预乘透明通道后下采样。
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="-8 -8 80 80" width="480" height="480" '
           'stroke-linejoin="round" stroke-linecap="round">'+defs()+art+'</svg>')
    png=resvg_py.svg_to_bytes(svg_string=svg,skip_system_fonts=True)
    original=Image.open(io.BytesIO(png)).convert('RGBA')
    bounds=original.getbbox()
    if bounds is None or min(bounds[:2]) <= 0 or max(bounds[2:]) >= original.width:
        raise ValueError('图形为空或越过画布边界')
    tile=original.crop(bounds)
    side=round(max(tile.size)/.85)
    framed=Image.new('RGBA',(side,side))
    framed.paste(tile,((side-tile.width)//2,(side-tile.height)//2))
    image=framed.resize((size,size),Image.Resampling.LANCZOS)
    # 清除 Lanczos 的透明振铃，避免原版 generated 物品在半透明噪点生成额外侧边。
    alpha=image.getchannel('A').point(lambda a:0 if a<22 else (255 if a>242 else a))
    image.putalpha(alpha)
    return image
