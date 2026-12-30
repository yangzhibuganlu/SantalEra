// Original 16x16 item grids and 64x32 armor UVs. Node.js, no external libraries.
// Palette follows art.py. Run last, after the legacy base resource generators.
const fs=require('node:fs'), z=require('node:zlib');
const base='src/main/resources/assets/santalera/';
const pal={'#':'211e1c',K:'342e29',b:'4d3730',B:'73503c',o:'a76b42',r:'7a2e2a',R:'4e2522',m:'334340',M:'597267',n:'84a48b',t:'abb5a5',s:'e1debd',S:'f0e9cb',w:'bab596',d:'87785e',D:'635444',g:'c49553',G:'e1b873',h:'e0783d'};
const u32=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n>>>0);return b};
function chunk(name,data){
 let buf=Buffer.concat([Buffer.from(name),data]),crc=-1;
 for(let x of buf){crc^=x;for(let i=0;i<8;i++)crc=crc&1?(crc>>>1)^0xedb88320:crc>>>1}
 return Buffer.concat([u32(data.length),buf,u32(~crc)]);
}
function save(file,p){
 if(process.argv.includes('--bow')&&!/^item\/bone_longbow(_[123])?$/.test(file))return;
 if(process.argv.includes('--calls')&&!/^(item\/bone_longbow(_[123])?|item\/.*_bottle|mob_effect\/.*_call)$/.test(file))return;
 if(process.argv.includes('--six')&&!['item/shard_longsword','item/horde_horn','models/armor/bone_layer_1','models/armor/bone_layer_2'].includes(file))return;
 if(process.argv.includes('--blade') && !/^item\/(shard_longsword|bone_longbow(_[123])?)$/.test(file))return;
 if(process.argv.includes('--line') && !/^item\/(bone_matchlock|horde_horn)/.test(file))return;
 let h=p.length,w=p[0].length;
 let raw=Buffer.alloc(h*(4*w+1));
 p.forEach((row,y)=>{if(row.length!==w)throw Error(file+' row '+y+' '+row.length);
  [...row].forEach((c,x)=>{if(c!=='.')raw.writeUInt32BE(parseInt(pal[c]+'ff',16),y*(4*w+1)+4*x+1)})});
 fs.writeFileSync(base+'textures/'+file+'.png',Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
  chunk('IHDR',Buffer.concat([u32(w),u32(h),Buffer.from([8,6,0,0,0])])),chunk('IDAT',z.deflateSync(raw)),chunk('IEND',Buffer.alloc(0))]));
}
const grid=(w=16,h=16)=>Array.from({length:h},()=>Array(w).fill('.'));
const stamp=(p,x,y,rows)=>rows.forEach((l,v)=>[...l].forEach((c,u)=>{if(c!=='.')p[y+v][x+u]=c}));
function model(key,obj){if(process.argv.includes('--bow'))return;if(process.argv.includes('--calls')&&!/^((ivory|tide)_bottle|bone_longbow(_[123])?)$/.test(key))return;if(process.argv.includes('--six'))return;if(process.argv.includes("--blade"))return;if(process.argv.includes("--line"))return;fs.writeFileSync(base+'models/item/'+key+'.json',JSON.stringify(obj,null,2)+'\n')}
function item(name,rows,parent='generated',more={}){
 let p=grid();stamp(p,Math.floor((16-Math.max(...rows.map(row=>row.length)))/2),Math.floor((16-rows.length)/2),rows);
 save('item/'+name,p);
 model(name,{parent:'minecraft:item/'+parent,textures:{layer0:'santalera:item/'+name},...more});
}
// One texel per unit, bone edge, dark spine and a two-hand wrap.
item('shard_longsword',[
'.............###',
'............#Ss#',
'...........#Swd#',
'..........#swd#.',
'.........#swd#..',
'........#Swd#...',
'..##...#swd#....',
'..#g#.#swd#.....',
'..#Mm#swd#......',
'...#Mgwd#.......',
'....#Ggm#.......',
'...#Br#Mg#......',
'..#oR#.##g#.....',
'.#Br#....##.....',
'#Gm#............',
'###.............'
],'handheld');
// A hooked, single-edged fang with a ring pommel, distinct from the straight longsword.
item('bone_dagger',[
'...........##','..........#s#','..........#s#','.........#Sw#','.......##SwD#',
'......#SswD#.','...#.#swwD#..','..#g#ssd##...','...#mGm#.....','..#rR#M#.....',
'.##b#.#......','#gM#.........','#m#..........','.##..........'],'handheld');
item('bone_round',['..####..','.#swdd#.','#sSwDdD#','#wwdDdD#','#dmnnMm#','#DMmmDm#','.#DKKD#.','..####..']);
item('bone_essence',[
'.........#......','........#w#..n..','....n..#ws#.....','.......#wd#.....',
'......#wsd#.....','.....#wwsdd#....','....#swwwddd#...','...#swSwwwddd#..',
'...#wSSSwwddD#..','..#swSSSwwddD#..','..#sswSwwwdDD#..','...#swswdddD#...',
'...#ddwdDDD#....','....#DDDDD#.....','.....#####......','................']);
item('bone_helmet',['..##########..','.##swsswswd##.','#wswdwwwwdwwd#','#dwDwwddwwDwd#','#mMnnMggMnnMm#','#RrrR#ss#RrrR#','#sw#..wd..#ws#','#wd#......#dw#','#D#........#D#','.##........##.']);
item('bone_chestplate',['####......####','#ssw######wsw#','#wdswmgGmwsdd#','#MnM#RssR#MnM#','#r#wswdwwsw#r#','.#Kdd#ww#ddK#.','.#wswwddwwsw#.','.#Ddd#ww#ddD#.','.#wsswddwssw#.','.#Kdd#ww#ddK#.','.#mMnnGGnnMm#.','.#RrrRggRrrR#.','..##########..']);
item('bone_leggings',['############','#mnnMGGMnnM#','#rRrrggrrRr#','#swddwwddws#','#wwDm##mDww#','#ddM#..#Mdd#','#nMM#..#MMn#','#swd#..#dws#','#wwd#..#dww#','#Ddm#..#mdD#','#rRr#..#rRr#','####....####']);
item('bone_boots',['..####..####..','.#nnm#..#mnn#.','.#rRr#..#rRr#.','.#swD#..#Dws#.','.#wwd#..#dww#.','#sswD#..#Dwss#','#dwdm#..#mdwd#','#mMmK#..#KmMm#','######..######']);
const id=s=>'santalera:item/'+s;
const alt=(k,v,n)=>({predicate:{['santalera:'+k]:v},model:id(n)});
function line(p,x,y,X,Y,c){
 const m=Math.max(Math.abs(X-x),Math.abs(Y-y));
 for(let i=0;i<=m;i++)p[Math.round(y+(Y-y)*i/m)][Math.round(x+(X-x)*i/m)]=c;
}
for(let state=0;state<=3;state++){
 // Same 16x16 pitch as the crossbow. The stave bends about a fixed leather grip.
 const p=grid(), bend=[0,1,2,3][state],nock=[7,5,4,2][state];
 const a=[1,3+bend],b=[5,3+Math.floor(bend/2)],c=[9,6],
       e=[12-Math.floor(bend/2),10],f=[12-bend,14];
 line(p,...a,nock,15-nock,'w');line(p,nock,15-nock,...f,'w');
 const segments=[[a,b],[b,c],[c,e],[e,f]];
 for(const [from,to] of segments)
  for(const [dx,dy] of [[0,-1],[1,0],[-1,0],[0,1]])
   line(p,from[0]+dx,from[1]+dy,to[0]+dx,to[1]+dy,'#');
 for(const [from,to] of segments)line(p,...from,...to,'s');
 for(const [x,y] of [a,f])p[y][x]='d';
 for(const [x,y] of [b,e])p[y][x]='r';
 stamp(p,7,4,['#m#.','#Bw#','.#Bm','..##']);
 if(state){
  // A fixed-length shaft slides with the nock.
  line(p,nock,15-nock,nock+10,5-nock,'B');
  stamp(p,nock-1,14-nock,['.M','n.']);
  stamp(p,nock+8,5-nock,['.##','.s#','M..']);
 }
 let n='bone_longbow'+(state?'_'+state:'');
 // The bow transforms expect a nock on the lower right and tip on the upper left.
 // Keep GUI art unchanged and author all held phases in the local firing frame.
 const held=p.map((_,y)=>p.map((_,x)=>p[x][15-y]));
 save('item/'+n,held);
 // Aged brass and linen bind the two hosts. The horn retains its old silhouette.
Object.assign(pal,{T:'b4bbb2','=':'b18755','-':'d2ac70','+':'765237',N:'ac9880',V:'675044',L:'494443',U:'7d7c73',C:'bcbbae'});
Object.assign(pal,{Q:'3b3346',V:'635470',L:'a38baa',Y:'e4bf7f',X:'815755'});
save('item/horde_horn',[
'............###.',
'..........##wT#.',
'.........#VLQ#..',
'.........#=-#...',
'........#gTt#...',
'.......#wD+#....',
'......#B=-+#....',
'....##VQ+Q#.....',
'..##wVVYLQ#.....',
'.#gS#XQt+#......',
'.#wTQ#=-#.......',
'#TtVwY##........',
'#YQQQ#..........',
'.#QV#...........',
'..##............',
'................']);
const display={gui:{rotation:[0,0,-90]}};
 for(const [side,sign] of [['right',1],['left',-1]]){
  display['thirdperson_'+side+'hand']={rotation:[-80,sign===1?260:-280,-40*sign],translation:[-1,-2,3],scale:[1.82,1.82,1.82]};
 }
 for(const [side,sign] of [['right',1],['left',-1]]){
  display['firstperson_'+side+'hand']={rotation:[0,sign>0?-90:90,25*sign],translation:[1.13,3.2,1.13],scale:[.88,.88,.88]};
 }
 model(n,{display,parent:'minecraft:item/bow',textures:{layer0:id(n)},overrides:state?[]:[alt('draw',.001,n+'_1'),alt('draw',.55,n+'_2'),alt('draw',.9,n+'_3')]});
}
const display={gui:{rotation:[0,0,-90]}};
for(let side of ['right','left']){
 display['thirdperson_'+side+'hand']={rotation:[-45,90,0],translation:[0,.4,-2.5],scale:[1.24,1.24,1.6]};
 display['firstperson_'+side+'hand']={rotation:[-35,85,0],translation:[1,2,1],scale:[1,1,1.65]};
}
for(const phase of ['','_ram','_primed','_fire']){
 let p=grid();
 stamp(p,0,0,[
 '.............##.',
 '............#CU#',
 '...........#tUL#',
 '..........#smm#.',
 '.........#CUD#..',
 '........#tUL#...',
 '...##..#CUV#....',
 '...#g##sUV#.....',
 '....#gLLw#......',
 '...#swgd#.......',
 '###wdo#m#.......',
 '#swwb###........',
 '#wrB#...........',
 '#dB#............',
 '###.............',
 '................']);
 if(phase=='_ram'){line(p,9,3,13,0,'d');stamp(p,8,2,['#s#','#d#']);}
 if(phase=='_primed')stamp(p,2,5,['.G#','hr#','.#g']);
 if(phase=='_fire')stamp(p,11,0,['h.GGs','rhSG.','.GhrG','h.r..']);
 let n='bone_matchlock'+phase;save('item/'+n,p);
 model(n,{parent:'minecraft:item/generated',textures:{layer0:id(n)},display,
 overrides:phase?[]:[alt('ram',.28,n+'_ram'),alt('primed',1,n+'_primed'),alt('flash',.01,n+'_fire')]});
}
for(let layer of [1,2]){
 const p=grid(64,32);
 function plate(x,y,w,h){
  for(let v=0;v<h;v++)for(let u=0;u<w;u++){
   let c=['swww','wdww','ddDd','KmMK'][v%4][(u+(v>>2))%4];
   if(v==h-1)c='m';if(v==h-2)c='rRrr'[u%4];
   if(u%4==0&&v%4==2)c='M';if(v==0)c='MnnM'[u%4];
   p[y+v][x+u]=c;
  }
 }
 if(layer==1){
  plate(0,0,32,16);plate(16,16,24,16);plate(40,16,16,16);plate(0,24,16,8);
  for(let x=9;x<15;x++)for(let y=10;y<16;y++)p[y][x]='.';
  for(let x=0;x<32;x++)p[9][x]='rRrr'[x%4];
  stamp(p,10,8,['mggm','RssR','.wd.']);
  stamp(p,20,20,['MmgGGgmM','KRrddrRK','wswsswsw','DmmwwmmD','sswddwss','DmmwwmmD','wswddwsw','DmmwwmmD','KddssddK','mMmgGmMm']);
  stamp(p,44,20,['swww','wdwd','DggD','mMMm','rRrr']);
 }else{plate(16,25,24,7);plate(0,16,16,16);stamp(p,20,28,['MnnGGnnM','rrRggRrr']);}
 save('models/armor/bone_layer_'+layer,p);
}

// Compile a separate fractured panel from the same wood and company insignia grid.
const timber=fs.readFileSync('art.py','utf8').replaceAll('\r','').split('shield="\x22"')[1].trimStart().split('\n').slice(0,16);
const panel=timber.map(row=>row.split(''));
Object.assign(pal,{'@':'453229','+':'805039','=':'a76b42','-':'c18d5b'});
stamp(panel,5,5,['r..r..r','rrrrrrr','.r.r.r.','..rrr..','...r...','...r...']);
stamp(panel,4,1,['.......#','......#d','.....#d.','....#...','...#....','..d#..#.','..##d#..','##m##...','...##d..','..#..#..','.#d..#d.','.....#..','......#.']);
save('item/painted_cracked',panel);
const old=JSON.parse(fs.readFileSync(base+'models/item/painted.json','utf8'));
old.textures.layer0=id('painted_cracked');
model('painted_cracked',old);

// Revision 2. Keep the original unit colors and the red, riveted scale trim.
// Only these four inventory sprites change on the zombie side.
function inventory(name,rows){
 const p=grid(), width=rows[0].length;
 if(!rows.every(row=>row.length===width))throw Error(name);
 stamp(p,(16-width)>>1,(16-rows.length)>>1,rows);save('item/'+name,p);
}
Object.assign(pal,{T:'b1b698',k:'233531',L:'435650',E:'526960',A:'759383'});
inventory('zombie_helmet',[
 '..##########..','.##AntAnAnn##.','#nEMMLEEMMLAn#','#MLgMMLMMMgLM#',
 '#mMnnMggMnnMm#','#RrrrRttRrrrR#','#nM#..gg..#Mn#','#ML#......#LM#','#mk#......#km#','.##........##.']);
inventory('zombie_chestplate',[
 '####......####','#nTn######nTn#','#MLEnAggAnELM#','#rRr#rTTr#rRr#',
 '#mkmnMrrMnmkm#','.#kMLnggnLMk#.','.#nAnAMMAnAn#.','.#MLgLEELgLM#.',
 '.#kmmkkkkmmk#.','.#nAMnMMnMAn#.','.#MELEggELEM#.','.#RrrRttRrrR#.','..##########..']);
inventory('zombie_leggings',[
 '############','#nAMMggMMAn#','#rRrrttrrRr#','#nAnMMMMnAn#',
 '#MLgk##kgLM#','#kmm#..#mmk#','#TnA#..#AnT#','#MLM#..#MLM#',
 '#kgm#..#mgk#','#nEM#..#MEn#','#rRr#..#rRr#','####....####']);
inventory('zombie_boots',[
 '..####..####..','..#nA#..#An#..','..#rR#..#Rr#..','..#EM#..#ME#..','..#gm#..#mg#..',
 '.##nM#..#Mn##.','#nTEM#..#METn#','#MLmk#..#kmLM#','######..######']);
// Use exactly the existing gridded silhouettes; common brass and ink, distinct gems.
const icons=fs.readFileSync('folio.py','utf8').split('icons={')[1].split('}')[0];
for(let key of ['bestiary','action_staff','enmity_staff']){
 const rows=icons.split("'"+key+"':[")[1].split(']')[0].match(/[.a-zA-Z]{16}/g);
 Object.assign(pal,{k:'201d24',d:'302b3c',b:'514562',g:'826486',o:'a26346',C:'e0b372',
   t:'74503d',w:'d5b989',h:'f1deb0',x:'948297',r:'a04348',y:'f19852'});
 if(key=='action_staff')Object.assign(pal,{g:'7795b9',x:'a5cade',w:'d6e8dd'});
 if(key=='enmity_staff')Object.assign(pal,{r:'a34745',y:'ed9250',h:'ffdb8e'});
 inventory(key,rows);
}

// Same armor UV cuts and scale rows as the zombie set in art.py.
// Highlight the visor, shoulder tabs, knee strips, boot trim and waist buckle.
Object.assign(pal,{a:'344441',b:'435650',c:'4b645b',d:'526960',e:'233531',
 f:'759383',g:'823328',h:'4a2720',i:'c49553',j:'813a33',l:'e5b776',o:'843a2b',t:'b1b698'});
for(const layer of [1,2]){
 const p=grid(64,32);
 function scales(x,y,w,h){
  for(let v=0;v<h;v++)for(let u=0;u<w;u++){
   let c='abcd'[(v*17+u*5+Math.floor(u/3))%4];
   if(v%4===3)c='e';
   if(v%4===0)c='f';
   if(v>=h-2)c=v===h-2?'g':'h';
   if(u%4===1 && v%4===1)c='i';
   p[y+v][x+u]=c;
  }
 }
 if(layer===1){
  scales(0,0,32,16);scales(16,16,24,16);scales(40,16,16,16);scales(0,24,16,8);
  for(let x=9;x<15;x++)for(let y=10;y<16;y++)p[y][x]='.';
  for(let x=0;x<32;x++)p[7][x]=p[8][x]='j';
  stamp(p,8,8,['jjjggjjj','ffclictf','e..ii..e','a..ii..a']);
  stamp(p,20,20,['fcfttfcf','oooooooo','aloooole','eeloolee','fffllfff','bicooaia','bccddcbc','eeeeeeee','ffcttcff','daiiliad']);
  stamp(p,44,20,['ftfc','diab','bcce','jggj']);
  stamp(p,4,27,['bcba','ftfc','dica','jggj','hhhh']);
 }else{
  scales(16,25,24,7);scales(0,16,16,16);
  stamp(p,20,28,['eeaiiaee','ffilliff','gggiiggg','hhhhhhhh']);
  stamp(p,4,23,['eeae','ftfc','dica','bmmb','eeee']);
 }
 save('models/armor/zombie_layer_'+layer,p);
}

// The same violet glass and wax seal carry two distinct heraldic marks.
fs.mkdirSync(base+'textures/mob_effect',{recursive:true});
for(const side of ['tide','ivory']){
 Object.assign(pal,{x:'282333',a:'514656',v:'918499',l:'c7bfd1',p:'f3ebe2',
   i:side==='tide'?'25342d':'503a35',j:side==='tide'?'476448':'826048',
   k:side==='tide'?'83a458':'c29a66',e:side==='tide'?'cee284':'f7e4b4'});
 const seal=side==='tide'?['..ee..','.eeee.','ee..ee','eeeeee','.e..e.']:['e....e','.eeee.','.e..e.','.eeee.','..ee..'];
 const jar=[
 '.....xxxxxx.....','.....xBooBx.....','....xvlvvvax....','....xlaaavvx....',
 '.....xpavvx.....','....xgrRrRgx....','...xlvaaaavvx...','..xlpkkkkkkjax..',
 '..xpjjiijjijax..','..xvjiijjiijax..','..xljjijjiijax..','..xvjjijjiijax..',
 '..xvijjjjjjiax..','...xvaaiiaavx...','....xvlvvvax....','.....xxxxxx.....'].map(x=>[...x]);
 stamp(jar,5,8,seal);
 save('item/'+side+'_bottle',jar);
 model(side+'_bottle',{parent:'minecraft:item/generated',textures:{layer0:id(side+'_bottle')}});
 const icon=Array.from({length:18},()=>Array(18).fill('.'));
 stamp(icon,2,1,['......kk......','.....keek.....','..xxxxxxxxxx..','.xkkkkkkkkkkx.','..xiiiiiiiix..','..xijjjjjjix..','..xijjjjjjix..','..xijjjjjjix..','..xijjjjjjix..','..xijjjjjjix..','..xijjjjjjix..','..xikkkkkkix..','..xxiijjiixx..','....xxjjxx....','......xx......']);
 stamp(icon,6,6,seal);
 save('mob_effect/'+side+'_call',icon);
}
