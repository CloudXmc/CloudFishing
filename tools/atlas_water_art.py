"""图鉴的五个封面和四十处水域。每种生境选用辨识度高的代表物。"""
from icon_paint import (INK,LIGHT,PALETTES,ball,dot,ellipse,line,paint,
                        path,place,shape,streak,twinkle)
from atlas_menu_art import fish


def leaf(p='lime'):
    edge=PALETTES[p][3]
    return (shape('M13 51 C1 27 19 11 50 7 Q57 6 56 13 C53 44 42 57 13 51Z',p,3.3)
            +path('M16 49 Q37 47 52 14 Q48 54 16 49Z',edge,opacity=.24)
            +line('M8 57 Q24 38 43 21 M21 42 L21 33 M30 34 L40 35',edge,3)
            +streak('M15 33 Q18 22 33 17',3))


def foliage(p='lime',q='mint',berries=True):
    art=place(leaf(q),19,29,.72,-78)+place(leaf(p),41,28,.84,-7)
    if berries:
        art+=ball(24,47,9,'coral',2.8)+ball(39,47,8,'peach',2.7)+dot(22,45,1.7)+dot(37,44,2)
    return art


def flower(p='lemon',middle='gold',n=10):
    petal=shape('M32 34 C22 22 23 10 32 4 C41 10 42 22 32 34Z',p,2.2)+line('M32 29 L32 14',PALETTES[p][3],1.65,.5)
    art=''.join(place(petal,32,32,1,i*360/n) for i in range(n))
    art += ball(32,32,10.5,middle,2.5)
    for i in range(6):
        art+=place(dot(32,26,1.45,PALETTES[middle][3]),32,32,1,i*60)
    return art + dot(32,32,2.2,PALETTES[middle][3])


def shell(p='pink',pearl=True):
    art=(shape('M15 46 Q6 54 17 56 L32 53 L48 56 Q56 54 48 45Z',p)
         +shape('M31 53 Q7 44 5 30 Q3 21 12 20 Q11 11 22 14 Q29 2 41 13 Q52 10 53 21 Q64 22 58 34 Q54 45 31 53Z',p,3.1)
         +line('M13 22 Q16 31 25 40 M23 15 L28 36 M41 14 L36 36 M52 23 Q47 34 40 39',PALETTES[p][3],2.4,.82)
         +streak('M28 14 Q32 10 36 14 M16 19 L18 18 M47 18 L48 20',2.7))
    if pearl:
        art+=ellipse(32,47,17,8,'#933958',INK,2.2)+ball(32,41,11.3,'ice',2.6)+dot(28,37,3.1)
    return art


def frost(p='ice'):
    branch='M32 8 V32 M24 13 L32 20 L40 13'
    art=''
    for color,width in [(PALETTES[p][3],9),(PALETTES[p][1],4.4)]:
        art+=''.join(place(line(branch,color,width),32,32,1,i*60) for i in range(6))
    art+=ball(32,32,9,p,2.5)+dot(30,29,2.4)
    return art


def wave(p='sea',foam='ice'):
    return (shape('M4 46 Q13 46 19 27 C27 2 57 6 59 26 Q51 20 46 23 C33 29 42 44 56 44 Q61 44 57 49 C48 56 14 59 5 51Z',p,3.1)
            +shape('M18 30 Q20 12 34 10 Q55 6 59 26 Q53 21 49 25 Q40 20 37 28 Q33 36 27 30 Q22 35 18 30Z',foam,2.4)
            +streak('M27 19 Q32 13 40 14',3)
            +line('M12 49 Q25 46 27 38 M32 39 Q33 46 42 49',LIGHT,2.6)
            +ball(10,22,4,p,2.1)+dot(15,12,2.6,paint(foam),INK,1.8))


def tree(p='pine',snow=False):
    art=shape('M26 39 H38 V55 Q33 59 26 56Z','wood',2.6)
    for i,(y,k) in enumerate(((2,1),(0,.78),(-3,.59))):
        art+=place(shape('M32 10 L56 42 Q59 47 53 48 Q32 54 11 48 Q5 47 8 42Z',p,3.3)
                   +streak('M15 42 L23 31',2.7),32,32+y-i*8,k)
        if snow:
            art+=place(shape('M9 41 Q16 27 29 11 Q32 6 36 12 L55 41 Q51 48 39 39 Q31 49 23 39 Q12 48 9 41Z','ice',2.8),
                       32,32+y-i*8,k)
    return art


def mushroom(p='coral',spots='white'):
    return (shape('M24 25 Q24 36 20 46 Q18 57 31 57 Q46 57 44 47 Q40 35 40 25Z','white')
            +line('M27 38 L25 49 M31 37 L31 53 M35 38 L38 48','#a87649',1.6,.75)
            +shape('M6 27 C10 1 49 -4 58 26 Q62 36 48 36 H16 Q3 36 6 27Z',p,3.4)
            +ellipse(19,23,5,6,paint(spots))+dot(35,13,5.5,paint(spots))
            +ellipse(47,25,5.5,5,paint(spots))+streak('M15 15 L21 10',2.2))


def crystal(p='ice',q='blue'):
    def spike(hue):
        return (shape('M21 51 L21 21 L32 5 L43 21 L43 51 L32 58Z',hue,2.9)
                +path('M32 8 L32 55 L22 49 L22 22Z',LIGHT,opacity=.46)
                +line('M21 22 L32 28 L43 22 M32 28 V54',PALETTES[hue][3],1.8,.64))
    return (place(spike(q),17,38,.76,-27)+place(spike(q),47,39,.75,27)
            +spike(p)+twinkle(45,14,6,'white')+streak('M26 25 V39',2.1))


def bamboo():
    art=''
    for x,y,angle in [(19,35,-9),(36,29,4)]:
        art+=place(shape('M25 13 Q32 8 39 13 V53 Q32 58 25 53Z','lime')
                   +line('M25 27 H39 M25 42 H39','#2a7254',4.8)
                   +line('M26 25 H38 M26 40 H38','#ffef85',2.2)
                   +streak('M29 15 V21 M29 30 V36 M29 45 V51',2.3),x,y,1,angle)
    return art+place(leaf('pine'),49,21,.46,3)+place(leaf('lime'),48,34,.39,63)


def cactus():
    return (shape('M24 55 V44 Q6 44 6 29 V23 C6 14 18 14 18 23 V29 Q18 33 24 33 V14 C24 2 40 2 40 14 V39 Q46 39 46 33 V28 C46 18 58 18 58 28 V34 Q58 50 40 50 V55Z','lime')
            +streak('M29 17 V32 M12 22 V29',2.7)+line('M34 37 V50 M51 27 V33','#308a54',2.5)
            +place(flower('pink','gold',5),40,11,.39,15)
            +shape('M13 56 Q14 49 24 51 Q29 44 39 51 Q49 49 52 56 Q31 60 13 56Z','lemon',2.4))


def lily():
    return (shape('M30 43 L11 53 Q-3 43 14 35 Q34 24 54 35 Q64 42 54 50 Q43 59 25 56Z','lime',3)
            +shape('M33 39 Q16 28 31 6 Q48 23 33 39Z','pink',2.7)
            +shape('M33 40 Q14 43 12 18 Q25 17 33 40Z M32 40 Q53 43 53 18 Q39 17 32 40Z','pink',2.5)
            +shape('M32 43 Q17 43 7 30 Q21 25 32 38 Q45 25 57 30 Q47 43 32 43Z','white',2.7)
            +ball(32,36,6,'lemon',2.2))


def birch(p):
    art=shape('M24 11 H40 L43 52 Q34 60 20 53Z','white',3.3,INK)
    art+=line('M24 23 H31 M32 32 H40 M23 39 H29 M33 49 H42',INK,3.5)
    return (place(leaf('lime'),16,32,.51,-98)+art+place(leaf(p),44,19,.59,4))


def starfish(p):
    return (shape('M26 20 Q32 -7 39 20 Q71 17 47 36 Q58 65 32 46 Q6 66 17 36 Q-7 17 26 20Z',p,3.2)
            +streak('M31 14 L29 21 L19 24',2.5)
            +line('M32 31 L32 18 M32 31 L47 26 M32 31 L42 44 M32 31 L22 44 M32 31 L18 26','#944634',2.6,.62)+ball(32,31,4,'gold',1.6)
            +dot(21,42,1.8)+dot(43,43,1.8)+dot(47,26,1.8))


def pine_cone():
    art=shape('M31 55 Q12 41 16 24 Q32 4 47 25 Q51 42 31 55Z','wood')
    for i in range(3):
        for j in range(3-i%2):
            art+=place(shape('M23 26 Q32 21 41 26 Q41 36 32 40 Q23 36 23 26Z','wood',3.4),
                       20+j*12+6*(i%2),25+i*9,.76)
    return art+place(leaf('pine'),21,14,.43,-66)+place(leaf('pine'),43,15,.48,8)


def droplet(p):
    return (shape('M32 5 C29 12 11 26 11 39 A21 20 0 0 0 53 39 Q53 29 32 5Z',p,3.5)
            +streak('M19 33 Q21 27 26 24',3.4)+line('M19 47 Q26 41 33 46 T48 44 M23 51 Q30 48 35 51 T43 50',LIGHT,2.6,.82)
            )


def snowball():
    return (ellipse(32,53,24,6,'#74a0da',INK,2.4)
            +ball(32,34,21,'ice')+streak('M17 32 Q18 24 25 21',3)
            +line('M18 41 Q28 49 42 42','#6a9ed6',2.8,.75)
            +place(frost(),46,14,.43,12))


def cherry():
    return (line('M6 46 Q27 42 39 14 M23 37 L18 17','#623545',6.5)
            +place(flower('pink','lemon',5),37,31,.84,-12)
            +place(flower('white','peach',5),16,16,.42,23)
            +ellipse(16,54,4,2.7,'#ffb0cd','#8f3967',1.6))


def water_icons():
    groups={'river':place(fish('peach','coral'),32,32,1,-25),'forest':foliage(),
            'plains':flower(),'snow':frost(),'ocean':shell()}
    waters={
        'river':wave(),'frozen_river':wave('ice','ice')+twinkle(47,36,6,'ice'),'swamp':lily(),
        'mangrove_swamp':foliage('peach','pine'),'lush_caves':foliage('mint','lime',False)+ball(28,47,9,'gold'),
        'dripstone_caves':crystal('wood','peach'),
        'forest':leaf(),'birch_forest':birch('lime'),'old_growth_birch_forest':birch('gold'),
        'dark_forest':mushroom('violet','ice'),'flower_forest':flower('pink','lemon',6),
        'cherry_grove':cherry(),
        'jungle':foliage('pine','lime',False),'sparse_jungle':leaf('mint')+ball(43,46,8,'gold'),
        'bamboo_jungle':bamboo(),'plains':foliage('lime','lemon',False),
        'sunflower_plains':flower('gold','wood',9),'meadow':flower('violet','lemon',6),
        'savanna':leaf('gold'),'savanna_plateau':foliage('gold','peach',False),
        'desert':cactus(),'mushroom_fields':mushroom(),
        'taiga':tree(),'old_growth_pine_taiga':pine_cone(),
        'old_growth_spruce_taiga':place(tree('mint'),23,32,.95)+place(tree('lime'),44,41,.62),'snowy_taiga':tree('pine',True),
        'grove':pine_cone()+place(frost(),46,46,.48,8),
        'snowy_plains':snowball(),'ice_spikes':crystal(),
        'ocean':droplet('sea'),'cold_ocean':place(fish('ice','blue'),32,32,1,-14),'deep_cold_ocean':place(fish('blue','iris'),30,33,.91,-22)+ball(9,18,4.5,'ice',2.1),
        'deep_ocean':droplet('iris'),'lukewarm_ocean':starfish('gold')+twinkle(50,12,6,'ice'),
        'deep_lukewarm_ocean':place(fish('pink','plum'),32,32,1,-18),'warm_ocean':starfish('peach'),
        'frozen_ocean':wave('blue','ice')+place(frost(),46,17,.5,0),
        'beach':shell('peach',False),'snowy_beach':shell('ice',False),'stony_shore':crystal('stone','navy')
    }
    return ({'group_'+k:v for k,v in groups.items()} |
            {'water_'+k:v for k,v in waters.items()})
