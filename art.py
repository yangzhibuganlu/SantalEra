"""Compile original pixel grids and UV patterns. Run with Pillow from project root."""
from pathlib import Path
from PIL import Image
import random
root = Path("src/main/resources/assets/santalera/textures")
for folder in ["item","entity"]: (root/folder).mkdir(parents=True,exist_ok=True)
palette = dict(zip("#@+=-:mMntTSgGaAbBwrRxy","211e1c 453229 805039 a76b42 c18d5b e1b873 334340 597267 84a48b 875138 abb5a5 e1debd 3d552b 849544 5f7734 c2c964 4d3730 73503c bab596 7a2e2a 4e2522 642e25 342e29".split()))
def sprite(name,grid):
    pic=Image.new('RGBA',(16,16))
    for y,row in enumerate(grid.strip().splitlines()):
        assert len(row)==16,(name,row,len(row))
        for x,c in enumerate(row):
            if c!='.':pic.putpixel((x,y),tuple(bytes.fromhex(palette[c]))+(255,))
    pic.save(root/'item'/(name+'.png'))
shield="""
...#####.#####..
..#-=+=+#-==+=#.
.#MnnMMnMMnMMm#.
.#mTmMmtmMmTmm#.
.#@@++@+@+=@+@#.
.#-=+=@-==-+#@#.
.#==+@@=+@+#@-#.
.#=++@-+@+#+@=#.
.#-+#@+@+#@+=+#.
.#=#+@-+#@=+-+#.
.#@=+@=#@=+@==#.
.#mMmnMMMmnMMm#.
.#mtMmmTmtmTmm#.
..#=+@=+@=+@+#..
...###+=+@###...
......####......
"""
sprite('greatshield',shield)
paint=shield.strip().splitlines()
for y,row in enumerate(['r..r..r','rrrrrrr','.r.r.r.','..rrr..','...r...','...r...'],5):
    for x,c in enumerate(row,5):
        if c=='r':paint[y]=paint[y][:x]+c+paint[y][x+1:]
sprite('painted','\n'.join(paint))
sprite('saber',"""
.............##.
............#S#.
...........#ST#.
..........#STm#.
.........#STm#..
.........#nt#...
.......##STm#...
......#Sntm#....
...##6STmm#.....
...#MmmMm#......
....#ntm#.......
...#=+#Mn#......
..#b+#.##.......
.#=b#...........
.#n#............
..#.............
""".replace('6','#'))
sprite('carrion_arrow',"""
............####
..........##GAA#
..........#gAGa#
..........#aGag#
.........#mnga#.
........#=m#gg#.
.......#-+#.g...
......#-+#......
.....#-+#.......
..###-+#........
..#aM+#.........
..#nG###........
.#-+nMg#........
.#@#gg#.........
..#..#..........
................
""")
bow="""
...##...........
..#nM#..........
..#m=-#......##.
..w#@=-##...#n#.
...w#@mM###mM#..
...w.#nM=+-M#...
....w.#@=-+t#...
....w..#nM#+=#..
.....w#-M#.#=-#.
.....#=t#...#+#.
....#-+#wwwww#m#
...#mM#......#n#
..#=+#........#.
.#b+#...........
.#M#............
..#.............
"""
sprite('crossbow',bow)
rows=[list(row.replace('w','.')) for row in bow.strip().splitlines()]
for x,y in [(2,3),(2,4),(3,5),(3,6),(3,7),(4,8),(4,9),(5,10),(6,11),(7,11),(8,11),(9,11),(10,11),(11,11),(12,11)]:
    if rows[y][x]=='.':rows[y][x]='w'
sprite('draw','\n'.join(map(''.join,rows)))
for x in range(5,15):rows[15-x][x]=':' if x<12 else 'T'
for x,y,ch in [(13,1,'m'),(14,1,'S'),(14,2,'n'),(13,2,'T'),(14,0,'#'),(15,1,'#')]:rows[y][x]=ch
sprite('loaded','\n'.join(map(''.join,rows)))
# Front, side and back panels of a 64x64 humanoid skin.
for i,name in enumerate(['remnant','crossbowman','shield_bearer','bulwark']):
    rng=random.Random(210+i)
    skin=['435738','546a3e','60794a','627849','72864f']
    cloth=[['454a42','45463d','53554a'],['4d3c2c','654534','745342'],['354944','3b534e','435e53'],['353d3a','424e49','495751']][i]
    leather=['36251e','553527','68412c']
    iron=['263631','34443c','506157','768576']
    pic=Image.new('RGBA',(64,64))
    def put(x,y,c): pic.putpixel((x,y),tuple(bytes.fromhex(c))+(255,))
    def area(x,y,w,h,colors):
        for v in range(y,y+h):
            for u in range(x,x+w): put(u,v,rng.choice(colors))
    def face(x,y,rows,colors):
        for r,row in enumerate(rows):
            for c,s in enumerate(row):
                if s!='.':put(x+c,y+r,colors[int(s)])
    area(0,0,32,16,skin)
    area(16,16,24,16,cloth)
    for x,y in [(0,16),(16,48)]:
        area(x,y,16,16,['303330','393b36','404139'])
        area(x,y+12,16,4,leather)
        area(x,y+15,16,1,['231f1d'])
        area(x+4,y+8,3,2,skin if not i else cloth)
    for x,y in [(40,16),(32,48)]:
        area(x,y,16,16,skin)
        area(x,y,16,6+i,cloth if i<2 else iron)
        area(x,y+12,16,1,leather)
        if i>0:area(x,y+10,16,2,leather if i==1 else iron)
        if i==3:area(x,y+6,16,1,['7a2e2a'])
    face(8,8,['..1..3..','1....1..','10011001','02311320','11.00.1.','..1110..','.000001.','1.141.11'],['23291e','36482e','dfbf74','867440','999263'])
    if i==0:
        area(17,25,18,4,skin)
        face(20,23,['0..11..0','00111100','01122110','..111.1.','000110..','0112211.','.011110.'],['38402e','959064','584334'])
    else:
        for j in range(8):
            area(20+j,20+j,1,2,leather)
            put(20+j,20+j,'af8051')
        area(16,29,24,2,leather)
        area(23,29,2,2,['a98a58'])
        area(0,8,32,2,leather if i==1 else iron)
        if i>=2:
            area(0,0,32,9,iron)
            area(0,9,32,1,['26332f'])
            area(8,10,1,4,iron)
            area(15,10,1,4,iron)
            for u in [8,12,15]:put(u,9,'bc9a62')
        if i==3:
            area(0,8,32,1,['7a2e2a'])
            area(16,26,24,2,iron)
            area(11,7,2,3,['7a2e2a'])
        if i==1:area(9,11,2,1,['382c24'])
    pic.save(root/'entity'/(name+'.png'))
# Dedicated 3D carrion bolt UV bands, from wooden shaft to ragged fletching.
bolt=Image.new('RGBA',(64,32))
for y in range(32):
    band= (['855432','c69552','68412c'] if y<4 else
           ['6e7464','95a094','443b32'] if y<9 else
           ['828e29','b4ca45','657622','d5e384'] if y<18 else
           ['355b3c','7c9349','495d27','92a655'])
    for x in range(64):
        bolt.putpixel((x,y),tuple(bytes.fromhex(band[(x//2+y)%len(band)]))+(255,))
bolt.save(root/'entity/carrion_bolt.png')
# Regiment workshop. Hand-cut silhouettes with frayed, asymmetric hems.
from PIL import ImageDraw
import json
sprite('horde_horn',"""
............###.
..........##nT#.
.........#MMm#..
.........#=-#...
........#nTt#...
.......#nm+#....
......#B=-+#....
....##rR+m#.....
..##wrrnMm#.....
.#nS#Rmt+#......
.#wTm#=-#.......
#TtMnm##........
#nmmm#..........
.#mM#...........
..##............
................
""")
sprite('war_axe',"""
.......##.......
......#Sn##.##..
.....#STMn##-+#.
....#STmmMmn+#..
....#TtmmnMt#...
...#TmmgMnm###..
...#nmg##=+mMn#.
...###.#-+##m#..
......#-+#..#...
.....#mM#.......
....#rR#........
...#rR#.........
..#=+#..........
.#=+#...........
.#n#............
..#.............
""")
sprite('cleaver',"""
.......#####....
......#STmMm#...
.....#SnM#mMm#..
....#STtMmmMt#..
...#STmMmMmm#...
..#SntrmMmM#....
..#TtrrmMm#.....
..#tMmMmM#......
...#nMmM#.......
....#nM#........
...#=+#.........
..#rR#..........
.#rR#...........
#mn#............
#m#.............
.#..............
""")
for i,name in enumerate(['axeman','abomination']):
    rng=random.Random(433+i)
    pic=Image.new('RGBA',(64,64))
    meat=['6b3b36','774b42','835649','774534']
    hide=['484934','6e6748','776d4f','777151'] if i else skin
    area(0,0,32,16,hide)
    area(16,16,24,16,hide if i else leather)
    for u,v in [(0,16),(16,48)]:
        area(u,v,16,16,['484137','3e3a30','36322a'])
        area(u,v+11,16,5,meat if i else leather)
        area(u,v+12,16,1,iron)
    for u,v in [(40,16),(32,48)]:
        area(u,v,16,16,hide)
        area(u,v,16,7,meat if i else leather)
        area(u,v+10,16,2,leather)
        area(u,v+11,16,1,iron)
    face(8,8,['22.1..11','1..11.11','10011001','03211320','1.10011.','40000004','14202411','..1111..'],
        ['231a19','373327','e4bb68','b85736','c7aa78'])
    area(16,29,24,2,leather)
    area(23,29,2,2,iron)
    if i:
        area(20,20,4,9,meat)
        area(8,8,3,2,meat)
        for x,y,n in [(23,20,9),(46,21,9),(10,8,8),(32,20,9)]:
            for j in range(n):
                k=x+int(j/4)
                put(k,y+j,'382321')
                if j%3==0:
                    put(k-1,y+j,'c6af82');put(k+1,y+j,'ac855e')
        area(0,32,32,12,leather)
        for y in [34,38,42]:area(0,y,32,1,['996b42','765539'])
        area(0,44,32,3,iron)
        area(0,48,16,8,meat)
        area(0,56,16,8,['beb18e','877453','a9976e'])
    else:
        area(0,7,32,3,['742d22','8c3c29','642c27'])
        area(9,7,3,2,iron)
        for j in range(8):
            put(20+j,20+j,'baa079');put(20+j,27-j,'9d7554')
        area(16,27,24,1,['813b2c'])
    pic.save(root/'entity'/(name+'.png'))
marks=[
 ['....#....','#...#...#','.#..#..#.','..#.#.#..','...###...','..#####..','.#..#..#.','#...#...#','....#....'],
 ['....#....','...###...','..#####..','.#..#..#.','#...#...#','....#....','..#####..','...###...','....#....'],
 ['....#....','...###...','..#.#.#..','.#..#..#.','#...#...#','#########','....#....','....#....','...###...'],
 ['#...#...#','#..###..#','.#######.','..#####..','.#..#..#.','..#####..','...#.#...','..#...#..','.#.....#.'],
 ['#########','#...#...#','#.#.#.#.#','#.#.#.#.#','#.#.#.#.#','.#..#..#.','..#.#.#..','...###...','....#....'],
 ['#.#.#.#.#','#########','.#.....#.','.#.###.#.','.#.#.#.#.','.#.###.#.','.#.....#.','#########','##.....##']]
marks.append(['#...#...#','.#.###.#.','..#####..','...###...','..#.#.#..','.#.###.#.','#.#####.#','....#....','...###...'])
for i,mark in enumerate(marks):
    elite=i>=3
    pic=Image.new('RGBA',(32,32))
    d=ImageDraw.Draw(pic)
    rng=random.Random(860+i)
    dark='#241e1b'; gold='#dbad63' if elite else '#a99466'
    d.rectangle((15,2,16,31),fill='#67432d')
    d.line((16,3,16,31),fill='#9e7349')
    d.rectangle((3,4,28,5),fill=dark)
    d.line((4,4,27,4),fill=gold)
    d.polygon([(14,3),(16,0),(18,3)],fill=gold)
    for x in range(6,26):
        hem=(28-abs(16-x)//2 if elite else 25) - rng.randrange(3)
        if i in [1,4]: hem-=max(0,5-abs(16-x))
        if i in [2,5]: hem-=abs(16-x)//3
        for y in range(6,hem):
            c=rng.choice(['652823','733028','873d2f'] if elite else ['324439','435744','3c4e41'])
            if x in [6,25] or y==hem-1:c='302721'
            if x in [7,24] or y==7:c='ad8449' if elite else '783832'
            put(x,y,c)
    if elite:
        for x in [3,27]:
            d.rectangle((x,6,x+1,23),fill='#9d5b33')
            d.line((x,6,x,19),fill=gold)
            d.polygon([(x-1,4),(x+1,0),(x+2,4)],fill='#e5cb8b')
        for x in range(9,25,3):d.point((x,8),fill=gold)
    for y,line in enumerate(mark):
        for x,ch in enumerate(line):
            if ch=='#':
                u=9+int(x*1.5);v=9+int(y*1.5)
                d.rectangle((u,v,u+1,v+1),fill='#ffe2a1' if elite else '#d1d2ab')
    pic.save(root/'item'/('standard_%d.png'%(i+1)))
models=root.parent/'models/item'
for n in ['war_axe','cleaver','horde_horn']+['standard_%d'%i for i in range(1,8)]:
    model='handheld' if n in ['war_axe','cleaver'] else 'generated'
    (models/(n+'.json')).write_text(json.dumps({'parent':'minecraft:item/'+model,'textures':{'layer0':'santalera:item/'+n}}))
for n in ['abomination','axeman']:
    (models/(n+'_spawn_egg.json')).write_text('{"parent":"minecraft:item/template_spawn_egg"}')

# Tarnished scale armour, red unit stripe, green inlaid brass.
armor=root/'models/armor'
armor.mkdir(parents=True,exist_ok=True)
for layer in (1,2):
    pic=Image.new('RGBA',(64,32))
    d=ImageDraw.Draw(pic)
    def plate(x,y,w,h):
        for v in range(h):
            for u in range(w):
                c=['344441','435650','4b645b','526960'][(v*17+u*5+u//3)%4]
                if v%4==3:c='233531'
                if v%4==0:c='759383'
                if v in (h-2,h-1):c='823328' if v==h-2 else '4a2720'
                if (u%4==1 and v%4==1):c='c49553'
                put(x+u,y+v,c)
    if layer==1:
        plate(0,0,32,16)
        d.rectangle((9,10,14,15),fill=(0,0,0,0))
        d.rectangle((11,9,12,11),fill='#b68b51')
        d.rectangle((0,7,31,8),fill='#813a33')
        plate(16,16,24,16);plate(40,16,16,14);plate(0,24,16,8)
        d.polygon([(20,21),(27,21),(24,27)],fill='#843a2b')
        d.line([(21,22),(24,25),(26,22)],fill='#e5b776')
    else:
        plate(16,25,24,7);plate(0,16,16,14)
    pic.save(armor/('zombie_layer_%d.png'%layer))
for n,grid in {
'helmet':['..##########..','.##nnnTnnnn##.','#nMMMMMMMMMMn#','#MrrrrrrrrrrM#','#nMm##SS##mMn#','#Mm#..mm..#mM#','#Mm#......#mM#','#mm#......#mm#','.##........##.'],
'chestplate':['####......####','#nnn######nnn#','#MMMMnnnnMMMM#','#rmMmrrrrmMmr#','#mm#M:rr:M#mm#','####nM::Mn####','...#mMMMMm#...','...#nmmmmn#...','...#MmmmmM#...','...#rrSSrr#...','...########...'],
'leggings':['.############.','.#rrr#SS#rrr#.','.#mmnnMMnnmm#.','.#MMMMmmMMMM#.','.#mmm####mmm#.','.#TnM#..#MnT#.','.#mMM#..#MMm#.','.#rrr#..#rrr#.','.#mmm#..#mmm#.','.#####..#####.'],
'boots':['..####..####..','..#rr#..#rr#..','..#Mm#..#mM#..','..#nM#..#Mn#..','.##mm#..#mm##.','#nMMm#..#mMMn#','#mmmm#..#mmmm#','######..######']}.items():
    sprite('zombie_'+n,'\n'.join(['.'*16]*((16-len(grid))//2)+['.'+x+'.' for x in grid]))
    (models/('zombie_'+n+'.json')).write_text(json.dumps({'parent':'minecraft:item/generated','textures':{'layer0':'santalera:item/zombie_'+n}}))
