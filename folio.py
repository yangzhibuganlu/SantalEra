from pathlib import Path
import json
from PIL import Image
a=Path('src/main/resources/assets/santalera')
palette=dict(zip('kdbgoCtwhxry','1b1d1c 2b3932 495842 718964 ad7548 e3b771 804937 bfb089 f1e0ab 607c74 883a30 ec7852'.split()))
icons={
'action_staff':[
'..........kkk...','.........kCCok..','........ko..xk..','........kk.kk.k.','.......kxkkgCokk','.......kgCwgggk.','........koxxkk..','.......kCok.....','......kttk......','.....ktok.......','....kCxk........','...kgCk.........','..kotk..........','.kotk...........','kCok............','.kk.............'],
'enmity_staff':[
'.........k....k.','.........kr..krk','.........kykkyk.','........kryhyrrk','.......ktoyyrtk.','.......kCrrrok..','........koxkk...','.......kCok.....','......kttk......','.....ktok.......','....krCk........','...kyok.........','..kotk..........','.kotk...........','kCok............','.kk.............'],
'bestiary':[
'................','.....kkkkkk.....','...kkwhhhhhkk...','..kodkkkkkkokk..','.kCtggbgggbtxk..','.kottgbdgggtxk..','.kdtgboCogbdxk..','.kdtbCkhkCbdok..','.kdtgboCogbrCk..','.kdtgbgwgbgdok..','.kotbbbbbbbtxk..','.kCtokkkkkkokk..','.kkkohhhhhhwkkk.','..kktwrwrwwwwk..','....kkkkkrkkk...','........k.......']}
for key,rows in icons.items():
 im=Image.new('RGBA',(16,16))
 for y,row in enumerate(rows):
  assert len(row)==16,(row,len(row))
  for x,c in enumerate(row):
   if c!='.':im.putpixel((x,y),tuple(bytes.fromhex(palette[c]))+(255,))
 im.save(a/'textures/item'/(key+'.png'))
 model={'parent':'minecraft:item/'+('generated' if key=='bestiary' else 'handheld'),'textures':{'layer0':'santalera:item/'+key}}
 (a/'models/item'/(key+'.json')).write_text(json.dumps(model),encoding='utf8')
for lang,names in [('en_us',['Motion Staff','Enmity Staff','Sandalwood Bestiary']),('zh_cn',['动作调节手杖','仇恨调节手杖','檀香伏魔录'])]:
 path=a/'lang'/(lang+'.json')
 d=json.loads(path.read_text(encoding='utf8'))
 for k,name in zip(icons,names):d['item.santalera.'+k]=name
 d.update(json.loads(Path('伏魔录-设计描述初稿.zh_cn.json').read_text(encoding='utf8')))
 path.write_text(json.dumps(d,ensure_ascii=False,indent=2),encoding='utf8')
