from PIL import Image,ImageDraw
from pathlib import Path
import json,random
r=Path("src/main/resources")
a=r/"assets/santalera"
def js(path,data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding="utf8")
def sprite(name,rows,c):
    im=Image.new('RGBA',(16,16))
    for y,row in enumerate(rows):
        for x,i in enumerate(row):
            if i!='.': im.putpixel((x,y),tuple(bytes.fromhex(c[i]))+(255,))
    im.save(a/'textures/item'/(name+'.png'))
    return {'parent':'minecraft:item/generated','textures':{'layer0':'santalera:item/'+name}}
ess=sprite('carrion_essence',[
'.........k......','........kuk..g..','....g..kulk.....','.......kugk.....','......kulgk.....','.....kuulggk....','....kluuugggk...','...kluhuuugggk..','...kuhhhuuggdk..','..kluhhhuuggdk..','..klluhuuugddk..','...klulugggdk...','...kggugdddk....','....kdddddk.....','.....kkkkk......','................'],dict(k='1b2421',u='a7bd4d',h='f0e79a',g='607c43',d='334b35',l='b9d875'))
js(a/'models/item/carrion_essence.json',ess)
shield=sprite('zombie_shield',[
'...kkkkkkkkkk...','.kktthhhhhtttkk.','.ktdbbrkrrbbdtk.','.kdbwwrkrrwwbdk.','.ktbwgrkrrgwbdk.','.kdbggthhtggbdk.','.ktdgthddhtgdtk.','.ktdgthddhtgdtk.','.kdbgdtthtdgbdk.','.kdbwwrkrrwwbdk.','..ktbwrkrrwbtk..','..kdbbrkrrbbdk..','...ktdrkrrdtk...','....kkthhtkk....','......kttk......','.......kk.......'],dict(k='231e1c',t='638379',h='b1b698',d='344540',b='614233',w='855840',r='71322a',g='415940'))
for blocking in [True,False]:
    display={}
    for side,d in [('right',1),('left',-1)]:
        display['thirdperson_'+side+'hand']={'rotation':[0 if blocking else 15,d*(15 if blocking else 65),0],'translation':[0,1,-3],'scale':[.95,1.14,1.8]}
        display['firstperson_'+side+'hand']={'rotation':[0,d*(-8 if blocking else -30),0],'translation':[-d*3 if blocking else 0,3 if blocking else -2,-3],'scale':[.92,1.07,1.6]}
    shield['display']=display
    if not blocking:shield['overrides']=[{'predicate':{'santalera:blocking':1},'model':'santalera:item/zombie_shield_blocking'}]
    if not blocking:shield["overrides"]+=[{'predicate': {'santalera:grip': 1}, 'model': 'santalera:item/zombie_shield_grip'}, {'predicate': {'santalera:grip': 1, 'santalera:blocking': 1}, 'model': 'santalera:item/zombie_shield_raised'}]
    js(a/'models/item'/('zombie_shield'+('_blocking' if blocking else '')+'.json'),shield)
brick='verdigris_bricks'
stairs='verdigris_brick_stairs'
slab='verdigris_brick_slab'
wall='verdigris_brick_wall'
names=[brick,stairs,slab,wall]
rng=random.Random(9216)
im=Image.new('RGB',(16,16))
for y in range(16):
    for x in range(16):
        u=(x+4*(y//4))%8;v=y%4
        light=rng.randrange(-5,6)+([0,5,-4,0][y//4])
        if u==7 or v==3: light-=34
        elif v==0: light+=19
        elif u==0:light+=10
        if (x,y) in [(2,0),(3,1),(9,9),(10,10),(14,5),(14,6),(8,9)]:light-=21
        im.putpixel((x,y),tuple(l+light for l in ((67,101,88) if (x*7+y*11)%17<3 else (79,93,88))))
(a/'textures/block').mkdir(exist_ok=True)
im.save(a/'textures/block/verdigris_bricks.png')
prefix='santalera:block/'
texture=prefix+brick
def model(name,base,textures):
    js(a/'models/block'/(name+'.json'),{'parent':'minecraft:block/'+base,'textures':textures})
def ref(name,x=0,y=0):
    return {'model':prefix+name,**({'x':x} if x else {}),**({'y':y%360} if y%360 else {}),'uvlock':True}
def state(n,obj):js(a/'blockstates'/(n+'.json'),obj)
model(brick,'cube_all',{'all':texture})
state(brick,{'variants':{'':ref(brick)}})
faces=dict.fromkeys(['bottom','side','top'],texture)
model(slab,'slab',faces)
model(slab+'_top','slab_top',faces)
state(slab,{'variants':{'type=top':ref(slab+'_top'),'type=bottom':ref(slab),'type=double':ref(brick)}})
st={}
for suf in ['','inner_','outer_']:model(stairs+('_'+suf[:-1] if suf else ''),suf+'stairs',faces)
for i,d in enumerate(['east','south','west','north']):
    for half in ['bottom','top']:
        for s in ['straight','inner_left','inner_right','outer_left','outer_right']:
            angle=i*90-(90 if s.endswith('left') else 0)+(90 if half=='top' and s!='straight' else 0)
            st['facing='+d+',half='+half+',shape='+s]=ref(stairs+('_'+s.split('_')[0] if s!='straight' else ''),180 if half=='top' else 0,angle)
state(stairs,{'variants':st})
for suf in ['post','side','side_tall','inventory']:model(wall+'_'+suf,('template_' if suf!='inventory' else '')+'wall_'+suf,{'wall':texture})
parts=[{'when':{'up':'true'},'apply':ref(wall+'_post')}]
for i,d in enumerate(['north','east','south','west']):
    for h in ['low','tall']:parts.append({'when':{d:h},'apply':ref(wall+('_side' if h=='low' else '_side_tall'),0,i*90)})
state(wall,{'multipart':parts})
for n in names:
    js(a/'models/item'/(n+'.json'),{'parent':prefix+n+('_inventory' if n==wall else '')})
    item='santalera:'+n
    entry={'type':'minecraft:item','name':item}
    if n==slab:entry['functions']=[{'function':'minecraft:set_count','count':2,'conditions':[{'condition':'minecraft:block_state_property','block':item,'properties':{'type':'double'}}]}]
    js(r/'data/santalera/loot_table/blocks'/(n+'.json'),{'type':'minecraft:block','pools':[{'rolls':1,'entries':[entry],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
for tag,values in [('mineable/pickaxe',names),('stairs',[stairs]),('slabs',[slab]),('walls',[wall])]:
    js(r/'data/minecraft/tags/block'/(tag+'.json'),{'replace':False,'values':['santalera:'+n for n in values]})
    if '/' not in tag:js(r/'data/minecraft/tags/item'/(tag+'.json'),{'replace':False,'values':['santalera:'+n for n in values]})
for lang,labels in [('zh_cn',['蚀青石砖','蚀青石砖楼梯','蚀青石砖台阶','蚀青石砖墙']),('en_us',['Verdigris Bricks','Verdigris Brick Stairs','Verdigris Brick Slab','Verdigris Brick Wall'])]:
    f=a/'lang'/(lang+'.json')
    data=json.loads(f.read_text(encoding='utf8'))
    data.update({'block.santalera.'+n:label for n,label in zip(names,labels)})
    js(f,data)

for i in range(1,8):
    icon="standard_"+str(i)
    js(a/'models/item'/(icon+'.json'),{"parent":"minecraft:builtin/entity","gui_light":"front",
        "textures":{"particle":"santalera:item/"+icon},
        "display":{"ground":{"scale":[.6,.6,.6]},"fixed":{"rotation":[0,180,0]},
        "thirdperson_righthand":{"translation":[0,4,0]},"thirdperson_lefthand":{"translation":[0,4,0]}}})
