"""钓鱼系统主菜单、图鉴页码、状态和品级图案。"""
from icon_paint import (INK,LIGHT,PALETTES,ball,dot,ellipse,eye,group,line,paint,
                        path,place,shape,streak)


def fish(p='peach',fin='coral'):
    # 鲑鱼的纺锤形躯体、叉尾与银色腹线。
    return (shape('M21 26 L29 15 Q32 14 37 24 M25 40 L36 48 L36 39 M40 38 L48 43 L46 35Z',fin,2.5)
            +shape('M42 31 Q50 27 60 20 L57 31 L61 43 Q52 40 43 35Z',fin,2.5)
            +shape('M4 34 C9 22 28 15 44 28 L50 31 L48 35 C32 45 17 48 4 36Z',p,3.2)
            +path('M6 35 C18 38 33 35 47 32 L47 34 C29 44 14 45 6 35Z','#ffe7b3',opacity=.95)
            +path('M9 29 Q25 16 42 28 Q25 24 9 31Z',PALETTES[p][3],opacity=.51)
            +line('M19 27 Q24 33 19 40 M5 35 L11 35',PALETTES[p][3],1.9)
            +shape('M23 33 L34 31 L29 37Z',fin,1.7)
            +line('M49 32 L56 28 M49 34 L56 37','#fff3bd',1.25,.78)
            +dot(14,30,3.2,'#ffeaaa')+eye(14,30,2.3)
            +dot(26,27,1.4,INK)+dot(32,28,1.3,INK)+dot(37,30,1.2,INK))


def book(p,cover):
    art=(shape('M11 15 Q11 8 18 8 H48 Q53 8 53 13 V49 Q53 55 48 55 H18 Q10 55 10 46Z',p,3.4)
         + shape('M14 44 Q14 39 20 39 H50 V52 H20 Q14 52 14 47Z','white',2.3,INK)
         + line('M24 47 H48','#cc926a',1.6)
         + shape('M34 43 H44 V59 L39 55 L34 58Z','coral',1.9)
         + shape('M11 15 Q11 7 19 7 H49 Q54 7 54 12 V39 Q54 42 51 42 H19 Q13 42 11 47Z',p,3.3)
         + line('M20 9 V40',PALETTES[p][3],2.7,.72)
         + streak('M25 10 H43',2)
         + line('M14 17 H18 M14 33 H18','#ffe176',3.8)
         + cover)
    return place(art+line('M23 11 H49 V38 H23Z','#f9dea2',1.45,.84)
                 +path('M42 7 H53 V17Z M43 42 H53 V32Z',paint('gold'),INK,1.2),31,32,1,-11)


def guide():
    question = (line('M29 21 C29 12 45 12 45 21 Q45 25 38 27 L37 29','#473653',6)
                +line('M29 20 C29 11 45 11 45 20 Q45 24 38 26 L37 28','#ffe8ad',4.4)
                +dot(37,35,3,'#5f348e')+dot(37,34,2.8,LIGHT))
    return book('iris',question)


def sack():
    return (shape('M20 7 L29 11 L35 6 L46 9 L39 20 Q50 27 54 43 Q56 55 38 56 H19 Q6 54 9 41 Q11 31 24 20Z','wood')
            +path('M11 43 Q22 54 48 40 Q45 54 22 54 Q11 52 11 43Z','#653530',opacity=.58)
            +line('M25 12 L29 19 M38 11 L35 19 M24 23 Q18 30 20 34 M38 23 L41 30','#70392e',2.7)
            +streak('M16 34 L13 41',2.9)
            +line('M22 21 L42 19 M23 18 L40 22 L49 28','#472a26',5.1)
            +line('M22 21 L42 19 M23 18 L40 22 L49 28','#f3c36c',2.8)
            +ball(44,44,14,'gold',3)+ball(44,44,10.2,'lemon',1.9)
            +shape('M44 36 L49 43 L44 51 L39 43Z','gold',2.2)
            +streak('M33 42 Q34 36 40 34',2.3))


def chest():
    # 红棕木板、包角、黄铜锁扣。
    return (shape('M7 25 Q7 9 19 9 H45 Q57 9 57 24 V50 Q57 54 53 54 H11 Q7 54 7 50Z','wood',3.5)
            +path('M9 29 H55 V51 H9Z','#7b402c')
            +line('M9 18 H55 M9 39 H55 M9 47 H55','#502a23',2.1)
            +line('M10 20 H55 M9 41 H55 M9 49 H55','#edaa54',1.2,.66)
            +shape('M13 50 V21 Q13 10 19 9 H24 Q19 13 19 21 V50Z M44 50 V21 Q44 11 39 9 H46 Q50 11 50 21 V50Z','gold',2)
            +shape('M6 24 H58 V31 H6Z M6 49 H58 V55 H6Z','lemon',2.4)
            +shape('M24 25 L32 22 L40 25 V36 L32 42 L24 36Z','gold',2.6,INK)
            +dot(32,30,3,INK)+line('M32 31 V35',INK,3.3)
            +dot(16,27,1.3,INK)+dot(47,27,1.3,INK)+streak('M10 17 Q12 11 17 11'))


def crown():
    return (shape('M12 49 L6 16 Q7 13 10 17 L20 26 Q22 28 23 24 L30 10 Q32 7 34 10 L42 25 Q43 27 45 24 L55 16 Q59 14 58 18 L52 49Z','gold',3.3)
            +path('M12 32 Q19 39 26 30 L32 21 L39 31 Q45 39 54 30 L51 45 H14Z','#ffdb57')
            +shape('M13 44 H51 Q55 44 54 49 L53 53 Q52 55 48 55 H16 Q11 55 11 51 L10 48 Q10 44 13 44Z','lemon',3)
            +streak('M16 47 H40',2.5)
            +shape('M25 34 Q25 32 32 24 Q39 31 39 34 Q39 36 32 42 Q25 37 25 34Z','coral',2.5)
            +streak('M29 33 L32 29',2.4)
            +ball(7,16,4.2,'lemon',2.7)+ball(57,16,4.2,'lemon',2.7)
            +ball(32,9,5,'lemon',2.7))


def lens(content,p='sea'):
    return (line('M38 39 L54 55',INK,14)
            +line('M39 40 L54 55','#dd6649',8)
            +line('M42 41 L54 53','#ffb766',3)
            +ball(26,26,21,'gold',3.3)
            +ball(26,26,16.3,p,2.2)+content
            +streak('M15 24 Q16 19 20 17',3.1)+dot(23,15,1.3))


def float_lens():
    return lens(place(line('M32 16 V46',INK,3.4)
                +dot(32,16,2.6,'#ff9b53',INK,1.5)
                +ellipse(32,31,8,10,LIGHT,INK,2.4)
                +path('M25 30 Q27 15 38 26 L39 30Z','#ff534a')
                +line('M25 31 H39',INK,1.7),27,27,.81,24))


def hook():
    return (line('M44 16 V37 Q44 53 29 53 Q13 53 15 35',INK,10)
            +line('M44 16 V37 Q44 53 29 53 Q13 53 15 35','#9dc8ff',4.3)
            +line('M43 16 V36 Q43 49 30 51',LIGHT,2.3)
            +shape('M10 42 L14 29 L24 39 L16 39Z','ice',2.7,INK)
            +ball(44,12,8,'ice',3.2)+dot(44,12,3.1,INK)
            +shape('M6 22 Q9 12 20 12 V6 L31 16 L20 26 L20 20 Q14 19 9 25 Q5 28 6 22Z','coral',3)
            +streak('M11 17 L16 15',2))


def gear():
    teeth='M26 7 Q26 4 30 4 H34 Q38 4 38 7 L39 12 L45 15 L50 12 Q52 11 55 16 L58 21 Q60 25 56 27 L52 30 V35 L57 38 Q60 40 57 44 L54 50 Q52 54 48 52 L44 49 L39 52 L38 57 Q38 60 34 60 H29 Q26 60 26 56 L25 52 L19 49 L14 52 Q11 54 9 50 L6 44 Q4 40 7 38 L12 35 V29 L7 26 Q4 25 6 21 L10 15 Q12 11 15 13 L20 16 L25 13Z'
    return (shape(teeth,'stone',3.5)+ball(32,32,15,'ice',2.6)
            +dot(32,32,9,INK)+ball(32,32,6,'gold',1.6)
            +streak('M16 28 Q17 21 25 18',2.4)+dot(29,17,1.5))


def hub():
    return {'guide':guide(), 'hub_atlas':book('mint',place(fish('lemon','gold'),36,24,.46,-20)+line('M27 34 H43','#f5d58e',1.8)),
            'hub_sell':sack(), 'hub_info':float_lens(), 'hub_cancel':hook(),
            'hub_career':chest(), 'hub_rank':crown(), 'hub_admin':gear()}


def gem(p):
    light,mid,_,edge = PALETTES[p]
    art = (shape('M7 27 Q5 25 8 21 L16 12 Q18 10 21 10 H43 Q46 10 48 13 L56 22 Q59 25 56 28 L36 51 Q32 56 28 51Z',p,3.6)
           +path('M19 13 L24 25 L32 13Z M32 13 L40 25 L45 13Z',LIGHT,opacity=.63)
           +path('M23 26 H41 L32 51Z',light,opacity=.63)
           +path('M43 26 H55 L35 49Z',edge,opacity=.24)
           +line('M8 25 H56 M18 12 L24 25 L32 50 L40 25 L46 12',edge,1.6,.53)
           +streak('M13 21 L19 15 H25',2.9)+line('M43 18 L46 22',LIGHT,1.8,.84))
    if p=='rainbow':
        art+=path('M25 26 L32 48 L39 26Z','#64ffff',opacity=.84)
    return art


def navigation():
    arrow=shape('M6 35 Q3 32 7 28 L25 12 Q30 8 30 15 V21 H51 Q56 21 56 26 V38 Q56 43 51 43 H30 V50 Q30 56 25 52Z','sea',3.6)
    arrow+=streak('M12 30 L24 19 M33 25 H49',3)
    back=shape('M5 26 Q3 23 7 20 L23 7 Q27 5 27 10 V17 C52 16 60 35 55 51 Q54 55 51 51 Q45 33 27 35 V42 Q27 46 22 42Z','mint',3.4)
    back+=streak('M12 22 L20 15 M31 21 Q41 21 46 26')
    cross=shape('M10 21 Q5 16 11 11 Q16 5 22 11 L32 21 L43 10 Q48 6 53 11 Q59 16 54 21 L43 32 L54 43 Q59 48 53 53 Q48 58 43 54 L32 43 L21 54 Q16 59 11 53 Q5 48 11 43 L21 32Z','coral',3.5)
    cross+=streak('M14 16 Q16 12 19 16 L26 23 M39 21 L47 13',3)
    folder=(shape('M6 47 V16 Q6 10 13 10 H23 L30 16 H51 Q55 16 55 22 V47Z','peach')
            +shape('M6 46 L10 28 Q10 23 16 23 H54 Q60 23 58 30 L54 48 Q53 53 47 53 H12 Q5 53 6 46Z','gold')
            +streak('M15 28 H30')+place(fish('sea','blue'),35,39,.46,-8))
    return {'previous':arrow,'next':group(arrow,'translate(64 0) scale(-1 1)'),
            'back':back,'directory':folder,'close':cross}


def controls():
    yes=line('M17 27 L24 34 L35 20','#154f57',5.2)+line('M17 26 L24 33 L35 19',LIGHT,2.9)
    no=line('M19 25 H33','#465172',4.8)
    clock=ball(32,32,25,'gold',3.3)+ball(32,32,19,'white',2.2)+line('M32 19 V32 L41 37',INK,4.6)+dot(32,32,3.3,'#ef5948')
    page=shape('M13 14 Q13 7 19 7 H39 L53 22 V51 Q53 57 47 57 H19 Q13 57 13 51Z','white',3.3,INK)
    page+=shape('M39 8 L52 22 H44 Q39 22 39 17Z','peach',2.3)+line('M21 28 H43 M21 36 H43 M21 44 H34','#af715c',3.6)
    medal=(shape('M9 6 H23 L37 26 L25 34Z M54 6 H40 L25 26 L37 34Z','coral')
           +ball(32,38,20,'gold')+ball(32,38,14,'lemon',2.3)
           +line('M24 38 L30 44 L40 32','#934830',4.3))
    return {'all':book('blue',place(fish('pink','violet'),37,25,.46,0)),
            'page':place(page,32,32,1,8),'filter_caught':lens(yes,'mint'),
            'filter_missing':lens(no,'stone'),'filter_all':lens(place(fish('lemon','gold'),27,27,.39,-16)),
            'loading':clock,'none':place(fish('stone','navy'),27,27,.83,-6)+ball(48,46,11,'coral',2.5)+line('M43 46 H53',LIGHT,3.8),
            'no_waters':shape('M32 5 Q51 28 51 38 A19 19 0 0 1 13 38 Q13 28 32 5Z','ice')+streak('M19 38 L23 30',4)+line('M10 55 L54 10',INK,8)+line('M10 55 L54 10','#ff736f',4),
            'collection':medal}


def menu_icons():
    items=hub() | controls() | navigation()
    for k,p in zip(('common','advanced','rare','mythic','legendary','hidden'),
                   ('stone','mint','blue','violet','gold','rainbow')):
        items['tier_'+k]=gem(p)
    return items
