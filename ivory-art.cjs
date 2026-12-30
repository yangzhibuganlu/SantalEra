// Original character atlas & standards. Run from project root with Node.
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
 if(process.argv.includes('--union') && file!='item/standard_14')return;
 let h=p.length,w=p[0].length;
 let raw=Buffer.alloc(h*(4*w+1));
 p.forEach((row,y)=>{if(row.length!==w)throw Error(file+' row '+y+' '+row.length);
  [...row].forEach((c,x)=>{if(c!=='.')raw.writeUInt32BE(parseInt(pal[c]+'ff',16),y*(4*w+1)+4*x+1)})});
 fs.writeFileSync(base+'textures/'+file+'.png',Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
  chunk('IHDR',Buffer.concat([u32(w),u32(h),Buffer.from([8,6,0,0,0])])),chunk('IDAT',z.deflateSync(raw)),chunk('IEND',Buffer.alloc(0))]));
}
const grid=(w=16,h=16)=>Array.from({length:h},()=>Array(w).fill('.'));
const stamp=(p,x,y,rows)=>rows.forEach((l,v)=>[...l].forEach((c,u)=>{if(c!=='.')p[y+v][x+u]=c}));

Object.assign(pal,{a:'252832',c:'353d46',e:'48515b',i:'636f77',l:'88918d',A:'262430',C:'393448',E:'554960',I:'78647a',L:'a38588',v:'6d4637',u:'987554',x:'16161d',y:'aacbd1',Y:'d1f0df'});
let seed=3229;
function rn(n){seed=(seed*16807)%2147483647;return seed%n}

function rect(p,x,y,w,h,colors){
 for(let j=y;j<y+h;j++)for(let i=x;i<x+w;i++)p[j][i]=colors[rn(colors.length)]
}
const beforeBone={...pal};
// Infantry is the colour reference. Keep its shoulder cloth and bronze clasp intact.
Object.assign(pal,{w:'c9c8bc',s:'d9d7c8',d:'b1b2a7',D:'898d86',x:'393938',X:'525350',
 m:'314846',M:'46635d',n:'608075',N:'81a091',z:'233533',
 a:'253236',c:'37494c',e:'4d6163',i:'677c7b',l:'8c9b92',t:'bec4ac',
 b:'503832',B:'795644',v:'664536',u:'987356',f:'ada384',F:'80765d',k:'635d4c',
 r:'843f34',R:'602e2a',q:'a5583c',Q:'412628'});
// Whole skeleton palettes, from crown to feet. Slots are highlight, bone, shade,
// deep wear, eye, mouth. Each row deliberately leaves the vanilla UV scale intact.
const boneSlots=['s','w','d','D','x','X'];
const tones={
 soldier:['e1d5b2','c5b895','a49573','776b56','392e29','4a4236'],
 scout:['dcd3b0','bcb698','9a9377','696650','eee6bb','444235'],
 powder:['dac9a7','bca986','988260','715c46','f1d8a1','473932'],
 veteran:['dfd6b9','c1b79c','9e947b','716a56','ece1bc','39372e'],
 steed:['e1d6b8','c6b99b','a99a7d','776c58','322a23','494032']
};
function tone(name){boneSlots.forEach((key,i)=>pal[key]=tones[name][i])}
// Faded sage and russet share a base of flax, worn leather and dull iron.
// Keep the accent colours local to the host. Standards use their own palette.
const fieldKit={m:'555c48',M:'72795d',n:'959575',N:'b3ae8b',z:'3f4436',
 a:'302f2b',c:'4b4a40',e:'706d5e',i:'918973',l:'aca384',t:tones.soldier[1],
 b:'56412e',v:'796046',B:'927653',u:'af9063',r:'90553b',R:'683e2d',q:'ab734e'};
const baseTrim={...pal};
function outfit(role){
 Object.assign(pal,role==='soldier'?baseTrim:fieldKit);
 tone(role);
}
// Original 8x8 face, one-pixel eye slots. The underpaint is visible through torn cloth.
for(const who of ['soldier','scout','powder','veteran']){
 outfit(who);
 const p=grid(64,32), fill=(...v)=>rect(p,...v);
 fill(0,0,32,16,'wwwwwwswds');
 for(let x of [0,16,24]){
   stamp(p,x,8,['..ww..sw','ww..ww..','.....w..','w......w','...d...d','ddwwd..d','ddddwwdd','DddddddD']);
 }
 stamp(p,8,8,['wwsswwww','swwwwdww','wwwdwwsw','wwwwwwww','dxxwwxxd','wwdDDdww','dXXXXXXd','wwdwwwdw']);
 fill(16,16,24,4,'wwsww');
 for(let x of [20,32])stamp(p,x,20,['swwwwsww','dwwddwwd','...ww...','wwswwwww','...dd...','wwwwwwsw','...ww...','...wd...','...dd...','dwwwwwwd','wwwwswww','ddwddwwd']);
 for(let x of [16,28])stamp(p,x,20,['wwsw','ddwd','....','wsww','....','dwwd','....','....','....','dwwd','wwww','ddwd']);
 for(let x of [0,40]){
  fill(x,16,8,14,'wwwwwswwd');fill(x,23,8,1,'dDddwd');
  fill(x,28,8,2,'Dddd');
 }
 if(who!=='veteran'){
   fill(16,29,24,1,'bvbv');stamp(p,20,29,['...u....']);
   if(who!=='scout'){
    stamp(p,20,20,['B.......','bv......','.bv.....','..bv....','...bB...','....bB..','.....bB.','......bB','.......b']);
    stamp(p,32,20,['.......B','......Bv','.....Bv.','....Bb..','...Bb...','..Bb....','.Bb.....','Bb......']);
   }
 }
 if(who==='soldier'){
   // Chipped crown, a tarnished fastening, one frayed length of wrapping.
   stamp(p,8,8,['.DXD....','..Dd....','...D....','..d.....','Dxx..xx.','...DD...','.XXXXXD.','ddw..DD.']);
   stamp(p,8,5,['...d....','..Ddd...','.DXd....']);
   stamp(p,20,22,['.vB.....','..Ml....','..emB...']);
   fill(40,25,8,2,'bvvB');fill(0,25,8,1,'kFF');fill(0,26,8,2,'FffF');
   stamp(p,2,25,['Ff','fF','Fk','.F']);
 }else if(who==='scout'){
   stamp(p,8,12,['DttDDttD','ddDXXDdd','DxxxxxxD','ddddDddd']);
   fill(0,23,8,5,'ddDdd');fill(0,28,8,2,'FFkk');
   fill(40,24,8,3,'vBBv');fill(40,26,8,1,'kFkF');
   stamp(p,20,23,['......bv','.....bv.','....bu..','...bv...','..bv....','.bv.....']);
 }else if(who==='powder'){
   stamp(p,8,11,['dDdwwdDd','DxxddxxD','ddDXXDdd']);
   fill(40,24,8,4,'bbvBv');fill(40,24,8,1,'kFF');fill(40,27,8,1,'bKb');
   fill(0,26,8,3,'DkD');fill(0,29,8,1,'kkk');
 }else stamp(p,8,12,['DXXDDXXD','ddDXXDdd','DxxxxxxD','DddddddD']);
 // Worn bone at the joints links the head colour and the lower half.
 if(who==='soldier'){
   stamp(p,8,8,['.DXds...','..Dd....','D..d...d','d.....dD','.xx..xx.','...DDd..','dXXXXXxd','DdwddwDd']);
   stamp(p,2,20,['ws','sd','wd','dD','dd','FD','ff','kF','Dk','kk']);
   stamp(p,42,19,['sw','wd','.w','dD','Dd','wd']);
   stamp(p,20,24,['...wd...','dswdswwd','...Dd...']);
 }else if(who==='scout'){
   stamp(p,8,11,['DDdDddDD','DxxDDxxD','ddDXXDdd','DXXXXXXD','ddddDddd']);
   fill(0,23,8,5,'ddwdd');fill(0,27,8,1,'DDdd');fill(0,28,8,2,'mmzM');
   stamp(p,2,22,['w.','dD','dd','Dd','dD','Dm','Mm','zm']);
   stamp(p,42,24,['DD','dd','DD','wd','dD','DD']);
 }else if(who==='powder'){
   stamp(p,8,11,['dDdwwdDd','DxxDDxxD','ddDXXDdd']);
   fill(0,23,8,2,'dDddd');fill(0,25,8,2,'DDDdD');fill(0,27,8,3,'XKXXD');
   stamp(p,2,23,['Dd','dD','DD','XD','DX','XK','KK']);
   fill(40,25,8,1,'Rrr');fill(40,27,8,3,'DXDD');
 }else stamp(p,8,11,['DDDDDDDD','DxxDDxxD','DdDXXDdD','DXXXXXXD','DddddddD']);
 save('entity/ivory_'+who,p);
}
outfit('soldier');
for (const role of ['rag','archer','gunner','knight','greaves']){
 const p=grid(64,32),fill=(...args)=>rect(p,...args);
 if(role==='rag'){
  // Small shoulder remnant. Left arm is omitted by the renderer.
  fill(40,16,16,5,'FfFk');fill(40,21,16,1,'kkF');
  stamp(p,40,22,['F.kFkk..kF.k..Fk','..k.F....k....k.']);
  stamp(p,20,20,['Fk......','k.......']);
  stamp(p,32,20,['......kF','.......k']);
 }else if(role==='archer'){
  Object.assign(pal,fieldKit);
  // Notched hood and long back panel share the saddle cloth's muted sage.
  fill(8,0,8,8,'MnMMMM');fill(0,8,32,3,'MMnMMM');
  fill(0,11,8,5,'mMMm');fill(16,11,16,5,'mMMm');
  stamp(p,8,8,['MMnMMnMM','nNnMnnMM','MMmmmnMM','mz...zmM','m......m','z......M','.......m','.......z']);
  stamp(p,1,9,['.MMnnM.','.....mM','..Mm..m','..mzm.m','...z..z','.....zm']);
  stamp(p,16,9,['Mn.MMMM','mMnM..M','Mm..m..','mm..z..','m..zm..','z..m...']);
  stamp(p,9,0,['..mn..','..zM..','...m..']);
  for(let [u,v] of [[11,0],[11,1],[3,12],[3,13],[18,13],[18,14],[22,15],[30,11]])p[v][u]='.';
  fill(20,16,8,4,'mMMMM');fill(16,20,24,2,'mMMMM');
  stamp(p,20,20,['MMmnMMmn','mmMMnMMm','MMmtsmmm','mMmldmMm','mm.z..mM','m.....mm','......zm','.......z']);
  stamp(p,32,21,['MMmMnMMM','mMMMmnMm','MmMMmMMm','mmMmMmMM','mMmMmmMm','zmMmMmzm','z.mmmz.m','..mm.z..','..z.....']);
  fill(44,16,4,4,'MnMMM');fill(40,20,16,3,'mMMMm');
  stamp(p,44,20,['nnMn','MMmM','mMMm','zm.m','.m.z','.z..']);
  stamp(p,40,23,['m.m.....mmm.mm.m','..m......m...m..']);
 }else if(role==='gunner'){
  // Leather skullcap, dark iron brim and scarf pulled over the jaw.
  fill(8,0,8,8,'vBBvv');fill(0,8,32,3,'vBvvv');fill(0,10,32,1,'bbvb');
  fill(0,11,8,3,'bvvv');fill(16,11,16,3,'bbvv');
  fill(0,14,32,2,'RrrRr');
  stamp(p,8,8,['vBvvBvvB','BBBuvBvv','iiieeiii','acccccca','b......b','r......R','rrqrrrrR','RrrrRRRr']);
  stamp(p,0,10,['BBBvvbie','bbbvvbac','...Bvbm.','...vbb..','rrRrRRRr']);
  stamp(p,16,10,['eibvvBBB','cabbvbbb','.mbvB...','..bbv...','rRRRrrrR']);
  fill(20,16,8,4,'Rrr');fill(16,20,24,2,'Rrrr');
  stamp(p,20,20,['Rrrrqqrr','rrrRRrrR','RRRrrrRR','...RrrR.','....Rr..','....R...']);
  stamp(p,32,22,['RR.rRR..','...Rr...','....R...']);
  fill(44,16,4,4,'BvvB');fill(40,20,16,2,'vBvvv');fill(40,22,16,1,'bbvb');
  stamp(p,20,26,['uBB.....','bFv.....','vkb.....']);
 }else if(role==='knight'){
  // Tempered iron, central pale nasal and cheek plates. No plume or gilding.
  fill(8,0,8,8,'eeieee');fill(0,8,32,8,'eeceee');
  fill(0,10,32,1,'iiieii');fill(0,11,32,1,'cccaca');
  fill(0,15,32,1,'accc');
  fill(9,12,6,4,'.');
  stamp(p,8,8,['eeeeieee','eeeiieee','iiittiii','acciieca','c..ec..c','i..ca..i','ei....ie','ce....ec']);
  for(let x of [0,16])stamp(p,x,9,['eeiieeee','illiiiie','acccecca','eeceiiec','eecieeec','eeceeeec','cccaacca']);
  fill(16,16,40,4,'eeiee');fill(16,20,40,12,'eeceee');
  fill(16,20,40,1,'ccacc');fill(16,28,24,1,'cccaa');fill(16,29,24,2,'bbvb');
  fill(40,20,16,3,'iiiei');fill(40,23,16,1,'cecc');fill(40,25,16,3,'acca');
  fill(40,28,16,1,'iiii');fill(40,31,16,1,'aaac');fill(40,16,8,4,'iiiie');
  stamp(p,20,20,['ccaaaacc','iceeeeci','iiittiii','eeidDiee','eieiieie','eeeiieee','ceeeeeec','icceeecc','aaacccaa','bvbllbvb','bbbccbbb','ccceeecc']);
  for(let x of [40,44,48,52])stamp(p,x,20,['iiil','ieei','tllt','cccc','eece','aaca','cvbc','ceec','iiie','eeec','ceec','acca']);
 }else{
  fill(0,16,8,4,'accc');fill(0,20,16,12,'cccacc');
  fill(0,23,16,3,'eeeei');fill(0,26,16,1,'aaaac');fill(0,28,16,3,'eeeec');fill(0,31,16,1,'aaaa');
  stamp(p,4,20,['ccee','eeic','accc','ciic','ieei','ceec','aaca','bvvb','eiee','eiec','cccc','aaaa']);
 }
 // The lower face of a full sleeve would otherwise leave a floating cap by the wrist.
 if(role!=='knight' && role!=='greaves'){
  fill(48,16,4,4,'.');fill(28,16,8,4,'.');
 }
 save('entity/ivory_'+role,p);
}
{
 outfit('steed');
 const p=grid(64,64),fill=(...args)=>rect(p,...args);
 // Field harness, bone cheek plates, dark mane and interrupted rib cage.
 fill(26,0,38,18,'bbbBBv');fill(26,9,38,9,'mMmMMm');fill(26,15,38,1,'nnMn');fill(26,16,38,2,'mmmM');
 for(let x of [26,45])stamp(p,x,9,['KKbbbbbbK','bbbvBbvbb','mmmmmmmmm','mMMMMMMMm','mMMntnMMm','mMMwdwMMm','nnnnnnnnn','mmmmmmmmm','mmmmmmmmm']);
 fill(0,13,26,12,'wswwdw');fill(0,25,18,10,'wwwdwwdd');fill(19,16,6,4,'swdd');
 stamp(p,0,20,['wwdwwws','wdD##ww','swxxxdw','dwwddww','ddwddDd']);
 stamp(p,13,20,['swwwdww','ww##Ddw','wdxxxws','wwddwwd','dDddwdd']);
 stamp(p,7,20,['swswwd','wdssww','wwdwwd','dswwdd','dwwddd']);
 stamp(p,5,30,['swwd','dwwd','xwwx','d#d#','dddd']);
 fill(1,8,24,1,'bbBB');fill(1,7,24,1,'Mmn');fill(19,2,12,1,'bBB');fill(19,3,12,1,'ggD');
 fill(48,21,16,15,'dwwwwwwsw');fill(48,28,16,1,'ddDD');fill(48,31,16,1,'BBBb');fill(48,32,16,1,'bbb');fill(48,33,16,3,'KKxbb');
 fill(22,32,20,22,'wwwdsw');
 fill(0,35,22,19,'dwwwwsw');fill(0,46,22,1,'bbBB');fill(0,47,22,1,'mgmm');fill(0,50,22,1,'ddwD');
 fill(56,36,8,18,'bbBK');fill(42,36,14,18,'bbKKbB');fill(42,41,14,2,'gDgm');
 for(let x of [0,32]){
  fill(x,54,22,2,'swwwd');
  for(let k=0;k<22;k++)if(k<3 || k>17 || k%3!==1)fill(x+k,56,1,8-(k>2&&k<18?2:0),'wwwwdwww');
  fill(x+9,54,2,10,'bbBb');fill(x+9,59,2,2,'gGgD');
 }
 for(let x of [22,54]){fill(x,54,10,10,'ddwwwds');fill(x,58,10,2,'bbBb');stamp(p,x+3,58,['mbbm','mDDm']);}
 // Read the eye through the bridle. Interrupt the saddle blanket over the ribs.
 fill(1,7,24,5,'.');
 stamp(p,1,7,['bbbBBb','b.....','B.....','v.....','b....b']);
 stamp(p,13,7,['bBBbbb','.....b','.....B','.....v','b....b']);
 stamp(p,7,7,['bBvvBb','...u..']);
 stamp(p,0,20,['wdwwwww','dDxxxDw','wdxxXDd','dwdDddw','DddddDw']);
 stamp(p,13,20,['wwwwwdw','wDxxxDd','dDXxxdw','wddDdwd','wDddddD']);
 stamp(p,5,30,['wwsw','dwwd','xwwx','dDDd','DddD']);
 for(let x of [26,45]){
   fill(x,9,9,9,'.');
   stamp(p,x,9,['bbvvBvvbb','vBBvvvBBv','bbbmMmbbb','mMMntnMMm','mMndDdnMm','mMMmzmMMm','zmMMMMMmz','.zmMmMmz.','..zmzmz..']);
 }
 for(let x of [0,32]){
  fill(x+4,56,14,8,'.');
  for(let k of [4,7,10,13,16])stamp(p,x+k,56,['wd','sd','wd','dd','D.']);
 }
 fill(48,30,16,1,'Fkk');fill(48,32,16,1,'bbvv');fill(48,33,16,3,'caaca');
 fill(48,28,16,2,'DddDD');fill(48,31,16,2,'bbvb');
 stamp(p,0,20,['wddwwwd','dDxxXDd','dDxxXDd','dddDDdw','DDddddD']);
 stamp(p,13,20,['dwwwddw','dDXxxDd','dDXxxDd','wdDDddd','DddddDD']);
 save('entity/ivory_steed',p);
}

Object.assign(pal,beforeBone);
seed=874070111; // Keep the six flag patterns independent of character texture edits.
// Broken fan, spearhead, horse skull, rising shafts, match flame and winged chevron.
const signs=[
['.....gg.....','.s...gg...s.','..ss.gg.ss..','...ssggss...','....sGGs....','ggggGxxGgggg','....sGGs....','...ssggss...','..ss.gg.ss..','.s...gg...s.','.....gg.....'],
['.....ss.....','....sSSs....','...ssGGss...','..ss.GG.ss..','.s.s.GG.s.s.','.....GG.....','..gggGGggg..','...sgGGgs...','....sGGs....','.....gg.....','.....gg.....'],
['...s....ss..','...ss..ss...','...ssssss...','..ssGGsss...','..ss..gss...','.ssss.sss...','.sGsssss....','sssss.ss....','ss...ss.....','....ss......','...ss.......'],
['.....GG.....','....GSSG....','..s..GG..s..','.sss.GG.sss.','ss.s.GG.s.ss','..s..GG..s..','..s..GG..s..','..s..GG..s..','..s..GG..s..','..s..GG..s..','.....GG.....'],
['.....G......','.....GG.....','...g.GGs....','...ggGGs.g..','..gGGsss.gg.','.gGsSSssGGg.','.gsSssssGsg.','.gsSs..sssg.','..gss..ssg..','...gssssg...','....gggg....'],
['s....GG....s','ss...GG...ss','sss..GG..sss','.sss.GG.sss.','s.sssGGsss.s','ss.ssGGss.ss','.ss.sGGs.ss.','..ss.GG.ss..','...ssGGss...','....sGGs....','.....GG.....'],['s....GG....s','ss..GssG..ss','.ssG....Gss.','..Gss..ssG..','.G.sssssssG.','G..ssGGss..G','.G.sssssssG.','..Gss..ssG..','.ssG....Gss.','ss..GssG..ss','s....GG....s']];
let hems=[];
for(let k=0;k<7;k++){
 let p=grid(32,32),elite=k>=3,hem=[];
 let rect=(x,y,w,h,c)=>{for(let a=x;a<x+w;a++)for(let b=y;b<y+h;b++)p[b][a]=c};
 rect(15,2,2,30,'b');rect(15,3,1,29,'u');rect(3,4,26,2,'g');rect(3,5,26,1,'D');rect(14,2,5,3,'g');
 stamp(p,14,0,['..s..','.sws.','swgws','xdddx']);
 for(let x=0;x<20;x++){
  let cut=elite?Math.abs(x-9.5)*.58:Math.max(0,4-Math.abs(x-9.5)*.85);
  let end=hem[x]=Math.round((elite?29:25)-cut)-rn(2);
  for(let y=6;y<end;y++){
   let band=x==0||x==19||y==6||y==end-1;
   p[y][6+x]=band?(elite?'g':'l'):(x==1||x==18||y==7)?'a':(elite?'CECCAE':'ecacca')[rn(6)];
  }
 }
 if(elite){for(let x of [9,22])rect(x,8,1,14,'u');stamp(p,14,23,['.gg.','gggg','.gg.'])}
 if(k===6)for(let y=8;y<22;y++)for(let x=10;x<22;x++)p[y][x]=x<16?'e':'C';
 stamp(p,10,10,signs[k]);hems.push(hem);save('item/standard_'+(8+k),p)
}
fs.writeFileSync('src/main/java/dev/santalera/IvoryArt.java','package dev.santalera;\n// Generated from the seven hems in ivory-art.cjs.\nfinal class IvoryArt { static final int[][] HEMS='+JSON.stringify(hems).replaceAll('[','{').replaceAll(']','}')+'; }\n');
