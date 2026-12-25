"""用实际轮组分帧合成无声近景 GIF。参数为鱼竿包目录及输出文件。"""
from pathlib import Path
import sys
from PIL import Image, ImageDraw, ImageFont
from render_rods import render


def preview(assets,output):
    reels=[
        ("fly","crystal","飞蝇轮","偏心摇柄与配重", [4.95,9.48,-2.81,8.2],[-9,-23,-19]),
        ("lure","diamond","水滴轮","双摇臂与排线滑块",[5.85,7.11,-.03,8.33],[17,-39,-16]),
        ("iso","gold","纺车轮","旋转导线架与往复线杯",[7.0,9.94,.66,8.2],[12,-24,-17])]
    title=ImageFont.truetype("C:/Windows/Fonts/msyhbd.ttc",20)
    small=ImageFont.truetype("C:/Windows/Fonts/msyh.ttc",15)
    frames=[]
    for i in range(12):
        board=Image.new("RGB",(990,404),"#112032")
        d=ImageDraw.Draw(board)
        for j,(kind,tier,label,desc,focus,angles) in enumerate(reels):
            x=330*j
            d.text((x+18,13),label,font=title,fill="#fdfaf3")
            d.text((x+18,43),desc,font=small,fill="#bcd1e4")
            d.rectangle((x+2,76,x+327,401),fill="#c2d1d4")
            pic=render(assets,kind,tier,cast=True,size=652,focus=focus,view=angles,phase=i)
            pic=pic.resize((326,326),Image.Resampling.LANCZOS)
            board.paste(pic,(x+2,76),pic)
        frames.append(board)
    palette=frames[0].quantize(colors=255)
    converted=[im.quantize(palette=palette,dither=Image.Dither.NONE) for im in frames]
    sequence=list(range(12))+[0,10,8,6,4,2,0]
    ordered=[converted[i] for i in sequence]
    ordered[0].save(output,save_all=True,append_images=ordered[1:],duration=[100]*12+[340]+[100]*5+[520],loop=0,optimize=False)


if __name__=="__main__":
    preview(Path(sys.argv[1])/"resourcepack/assets/cloudx_fishing",sys.argv[2])
