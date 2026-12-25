"""第 4 课练习的标题图层。刻度与命中窗口来自正式钓鱼 HUD，文字从 messages.yml 读取。"""
from PIL import Image, ImageDraw, ImageFilter, ImageEnhance


def render(sprites, tiles, sky, entry, label, face):
    mint, gold = "#83f1d2", "#ffdb89"

    def save(name, bit):
        bit.save(sprites / ("practice_" + name + ".png"), optimize=True)

    def scale(im, k):
        return im.resize((im.width*k, im.height*k), Image.Resampling.NEAREST)

    # 卡片的鱼线原点 (108,85)，鱼标的可移动距离为 76×8。相对坐标同步写入 tutorial_text.vsh。
    for hits in range(3):
        board = Image.new("RGBA", (992,360))
        d=ImageDraw.Draw(board)
        d.rounded_rectangle((0,0,991,359), radius=24, fill="#0b2334",outline="#2b5269",width=3)
        d.rounded_rectangle((24,17,108,70),radius=13,fill="#20545a")
        label(d,(66,41),(mint,"04"),39,74)
        label(d,(284,41),entry("practice-title"),42,320)
        for x in (794,852):
            c=gold if hits > (x-794)//58 else "#416277"
            d.rounded_rectangle((x,34,x+44,50),radius=6,fill=c)
        label(d,(941,41),(gold,"%d/2"%hits),32,78)
        world=sky.crop((0,26,248,78)).convert("RGBA")
        board.alpha_composite(scale(world,4),(0,84))
        d.line((0,84,991,84),fill="#426779",width=3)
        d.line((0,290,991,290),fill="#305568",width=3)
        hud=Image.new("RGBA",(96,30))
        hud.alpha_composite(tiles["line",0xe000])
        hud.alpha_composite(tiles["line",0xe0dc], (24,0))
        hud.alpha_composite(tiles["line",0xe020+hits*10])
        shade=Image.new("RGBA",board.size)
        ImageDraw.Draw(shade).rounded_rectangle((385,143,608,231),radius=18,fill=(87,255,177,75))
        board.alpha_composite(shade.filter(ImageFilter.GaussianBlur(26)))
        board.alpha_composite(scale(hud,8),(108,85))
        save("board_"+str(hits),board)
    save("fish",scale(tiles["line",0xe001].crop((4,8,17,16)),8))
    save("left",scale(tiles["line",0xe001].crop((4,8,17,16)).transpose(Image.Transpose.FLIP_LEFT_RIGHT),8))
    for key in ("ready","now","early","late","hit","finished","right_only"):
        msg=Image.new("RGBA",(992,70))
        d=ImageDraw.Draw(msg)
        label(d,(496,32),entry("practice-"+key),40,946)
        save(key,msg)
    # 按钮宽度与九列容器的 2、5、2 格对应。侧键为左键导航，中间高亮鼠标右键。
    controls=Image.new("RGBA",(648,144))
    d=ImageDraw.Draw(controls)
    for x,k in ((4,"previous"),(508,"next")):
        d.rounded_rectangle((x,15,x+135,128),radius=19,fill="#15384a",outline="#46758a",width=4)
        label(d,(x+67,68),entry(k+"-button"),33,119)
    d.rounded_rectangle((154,11,493,132),radius=22,fill="#123e3e",outline="#459c89",width=4)
    label(d,(365,68),entry("practice-tap"),43,137)
    d.rounded_rectangle((225,31,283,113),radius=24,fill="#153145",outline="#a3ebdf",width=5)
    d.line((254,34,254,66),fill="#a3ebdf",width=4)
    d.line((228,67,279,67),fill="#a3ebdf",width=4)
    save("controls",controls)
    light=Image.new("RGBA",controls.size)
    m=ImageDraw.Draw(light)
    m.pieslice((225,31,283,86),-90,0,fill=gold)
    m.rectangle((256,54,282,66),fill=gold)
    for i in range(3):
        x,y=(274,17) if i==0 else (290,26) if i==1 else (297,44)
        m.line((x,y,x+4+5*i,y-13+5*i),fill=gold,width=5)
    save("mouse",light)
    # 物品仅来自原版下栏，不清空、不暂存。底板与背包格中心逐格对齐。
    tray=Image.new("RGBA",(704,380))
    d=ImageDraw.Draw(tray)
    d.rounded_rectangle((0,0,703,379),radius=23,fill="#0c2233",outline="#22465b",width=4)
    d.rounded_rectangle((21,6,182,49),radius=8,fill="#8db7bc")
    label(d,(485,24),entry("practice-tray"),26,344)
    for row in range(4):
        y=57+row*72+(16 if row==3 else 0)
        for col in range(9):
            x=28+col*72
            d.rounded_rectangle((x,y,x+67,y+67),radius=8,fill="#143449" if row<3 else "#19404d",outline="#234658",width=2)
    save("tray",tray)
    desc=Image.new("RGBA",(992,66))
    label(ImageDraw.Draw(desc),(496,30),entry("practice-guide"),36,944)
    save("guide",desc)
    exit_tip=Image.new("RGBA",(360,80))
    label(ImageDraw.Draw(exit_tip),(180,36),entry("exit-tip"),42,300)
    save("exit",exit_tip)
