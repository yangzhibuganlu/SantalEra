package dev.santalera;

import java.util.*;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static dev.santalera.SantalEra.*;

final class Folio extends Screen {
    final CompoundTag reader;
    int offset;
    int rows(){return Math.max(1,(h-103)/18);}
    // Persisted IDs never follow the category-local reading order.
    static final int[] ORDINAL={2,3,1,5,6,4,1,2,1,2,3,4,5,6,7,7,8,9,10,11,3,4,8,9,10,11,12,13,14};
    FolioItems showcase;
    static ItemIndex item(int i){return ItemIndex.PAGES.get(i);}
    static int ordinal(int i){return item(i)==null?ORDINAL[i]:item(i).ordinal();}
    static String label(int i){return item(i)!=null?"":String.format(Locale.ROOT,"%c %03d",65+section(i),ordinal(i));}
    static int order(int i){return i<0?-1:section(i)*1000+ordinal(i);}
    String number(int i){return item(i)==null?Ledger.IDS.get(i):item(i).bookmark();}
    int base(){return tab>=4 || tab==3 && showcase!=null?4:0;}
    boolean saved(int i){return reader.getBoolean("star"+number(i));}
    void mark(){
        String id=number(selected);
        boolean add=!saved(selected);
        reader.putBoolean("star"+id,add);
        PacketDistributor.sendToServer(new Tools.Pick(0,0,item(selected)==null?Integer.parseInt(id):selected,add?1:0));
        if(tab==3){
            int here=entries.indexOf(selected);
            directory(3);
            select(entries.isEmpty()?-1:entries.get(Math.min(here,entries.size()-1)));
        }
    }
    int tab,selected=-1,x,y,w,h,scroll,maxScroll,split;
    float angle,tilt,zoom=1,panX,panY;
    private void zoomAt(double mx,double my,float value){
        float next=Mth.clamp(value,1,3.5f);
        float halfW=((expanded?x+w-8:split-2)-x-116)*.5f,halfH=(h-78)*.5f;
        float dx=(float)(mx-x-116-halfW),dy=(float)(my-y-50-halfH);
        panX=Mth.clamp(dx+(panX-dx)*next/zoom,-halfW*(next-1),halfW*(next-1));
        panY=Mth.clamp(dy+(panY-dy)*next/zoom,-halfH*(next-1),halfH*(next-1));
        zoom=next;
    }
    long turn;
    boolean reverse,expanded,drag;
    final List<Integer> entries=new ArrayList<>();
    List<Soldier> models=new ArrayList<>();
    final Deque<Integer> history=new ArrayDeque<>();
    record Line(FormattedCharSequence text,int color,int link,int icon,int height){}
    List<Line> lines=new ArrayList<>();
    record Page(int id,List<Soldier> models,List<Line> lines,int scroll,int maxScroll,
                boolean expanded,float angle,float tilt,float zoom,float panX,float panY,FolioItems showcase){}
    Page old;
    Page snapshot(){return new Page(selected,models,lines,scroll,maxScroll,expanded,angle,tilt,zoom,panX,panY,showcase);}
    void restore(Page page){
        selected=page.id;models=page.models;lines=page.lines;scroll=page.scroll;
        maxScroll=page.maxScroll;expanded=page.expanded;angle=page.angle;tilt=page.tilt;zoom=page.zoom;panX=page.panX;panY=page.panY;showcase=page.showcase;
    }
    static final int GOLD=0xffebc381,INK=0xffe6e1c8,MOSS=0xffc7bacc;
    static final String[] TABS={"生物","骑组","军团","收藏","装备","物品","杂项"};
    static final String[] STATS={"生命值","护甲值","移动速度","攻击速度"};
    Folio(CompoundTag t){
        super(Component.literal("檀香伏魔录"));
        reader=t.copy();
    }
    @Override protected void init(){
        w=Math.min(574,width-10);h=Math.min(330,height-10);
        x=(width-w)/2;y=(height-h)/2;
        split=x+108+Math.max(70,(w-118)*46/100);
        if(selected<0)change(tab);else select(selected);
        turn=0;
    }
    boolean known(int i){return Ledger.known(reader,i);}
    static int section(int i){return item(i)!=null?item(i).section():i>=15?(i<20?0:i<22?1:2):i<6?0:i<8?1:2;}
    static int company(int i){return i>=22?i-14:i-7;}
    void directory(int value){
        tab=value;entries.clear();offset=0;
        for(int i=0;i<Ledger.IDS.size();i++)if(tab==3?saved(i):section(i)==tab)entries.add(i);
        for(var id:ItemIndex.PAGES.keySet())if(tab==3?saved(id):section(id)==tab)entries.add(id);
        entries.removeIf(i->!known(i));
        entries.sort(Comparator.comparingInt(Folio::order));
    }
    void change(int value){
        history.clear();
        directory(value);
        select(entries.isEmpty()?-1:entries.getFirst());
    }
    static String name(int i){
        if(item(i)!=null)return item(i).stack().getHoverName().getString();
        if(i>=22)return Component.translatable("company.santalera."+company(i)).getString();
        if(i>=20)return i==20?"骷髅骑射手":"骷髅重装骑士";
        if(i>=15)return HOST.get(i-15).get().getDescription().getString();
        if(i<6)return Ledger.TYPES.get(i).get().getDescription().getString();
        if(i<8)return i==6?"憎恶弩骑手":"憎恶巨盾弩骑手";
        return Component.translatable("company.santalera."+(i-7)).getString();
    }
    void text(String line){
        int width=x+w-split-26;
        // Leave punctuation attached to the preceding character in CJK prose.
        while(!line.isEmpty()){
            String part=font.plainSubstrByWidth(line,width);
            int n=Math.max(1,part.length());
            if(n>1 && n<line.length() && "，。；！？、）》".indexOf(line.charAt(n))>=0)n--;
            lines.add(new Line(Component.literal(line.substring(0,n)).getVisualOrderText(),INK,-1,-1,13));
            line=line.substring(n);
        }
    }
    void chapter(String line){
        lines.add(new Line(Component.literal(line).getVisualOrderText(),GOLD,-1,-1,18));
    }
    void link(int i,int count){
        var label=name(i)+(count>0?" ×"+count:"");
        lines.add(new Line(Component.literal(label).getVisualOrderText(),known(i)?INK:MOSS,i,-1,18));
    }
    void stat(int icon,String value){
        lines.add(new Line(Component.literal(value).getVisualOrderText(),INK,-1,icon,14));
    }
    void select(int i){
        if(i>=0 && !known(i))return;
        if(i>=0 && !entries.contains(i))directory(section(i));
        if(i>=0){int at=entries.indexOf(i);offset=Mth.clamp(offset,Math.max(0,at-rows()+1),at);}
        if(i!=selected){old=snapshot();turn=Util.getMillis();reverse=order(i)<order(selected);}
        pressed=hover=-1;selected=i;lines=new ArrayList<>();scroll=maxScroll=0;models=new ArrayList<>();expanded=drag=false;
        zoom=1;panX=panY=0;showcase=null;
        if(i<0)return;
        if(item(i)!=null){
            angle=item(i).item()==WALL.get()?-.58f:.55f;tilt=.13f;
            showcase=new FolioItems(item(i));
            showcase.describe(this);
            maxScroll=Math.max(0,lines.stream().mapToInt(Line::height).sum()-h+84);
            return;
        }
        boolean army=section(i)==2,ride=section(i)==1;
        angle=.67f;
        tilt=army?.60f:.38f;
        int role=ride?switch(i){case 6->0;case 7->3;case 20->16;default->18;}:army?0:i;
        var type=role>=15?HOST.get(role-15):Ledger.TYPES.get(role);
        var slots=army?Formation.layout(company(i)):new ArrayList<Formation.Slot>();
        if(!army){
            slots.add(new Formation.Slot(type,0,0));
            if(ride)slots.add(new Formation.Slot(i>=20?STEED:BRUTE,0,0));
        }
        for(var slot:slots){
            var m=slot.type().get().create(minecraft.level);
            m.moveTo(Formation.offset(180,slot.side(),slot.forward()));
            m.setYRot(180);
            m.yRotO=m.yBodyRot=m.yBodyRotO=m.yHeadRot=m.yHeadRotO=180;
            models.add(m);
        }
        var preview=models.getFirst();
        if(i==28)Kit.issue(preview,14,0);
        if(army || i==7)preview.standard(i==7?4:company(i));
        Formation.mountAll(slots,models);
        String key=army?"company."+company(i):(ride?"rider.":"")+preview.getType().toShortString();
        if(army){
            int id=company(i);
            chapter("军团构成  ·  "+slots.size()+" 名");
            int[] counts=new int[22];
            for(int k=0;k<slots.size();k++){
                var unit=slots.get(k).type();
                if(Formation.isRider(slots,k)){counts[unit==KNIGHT?21:unit==LONGBOWMAN?20:unit==HEAVY?7:6]++;k++;}
                else counts[HOST.contains(unit)?15+HOST.indexOf(unit):Ledger.TYPES.indexOf(unit)]++;
            }
            for(int k:new int[]{7,3,6,4,1,0,5,2,21,20,18,17,16,15,19})if(counts[k]>0)link(k,counts[k]);
            chapter("军团等级");
            text(id==14?"地狱":id<=3 || id>=8 && id<=10?"初级":"精英");
        }else if(ride){
            chapter("骑组成员");link(role,0);link(i>=20?19:4,0);
            chapter("特性");
            if(i==20){stat(4,"骑射 · 20 支箭");stat(13,"抛射");stat(8,"箭尽冲锋");}
            else if(i==21){stat(7,"冲撞");stat(8,"横扫");}
            else {stat(9,"背筐搭载");stat(4,"高处射击");}

        }else{
            chapter("基本属性");
            stat(0,""+(int)preview.getMaxHealth());
            stat(1,preview.guard()?"前 6  侧 2  后 0":""+(i==18?Ivory.fullDefense():preview.getArmorValue()));
            double speed=preview.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
            stat(2,speed<.2?"缓慢":speed>.24?"迅捷":"中等");
            stat(3,i>=15?switch(i){case 15,16->"中等";case 17->"很慢";case 18->"较慢";default->"回撤后冲撞";}:preview.heavy()?"刀快，弩慢":preview.gunner() || preview.interval()>30?"慢":preview.interval()<=18?"快":"中等");
            chapter("特性");
            for(var trait:TRAITS[i>=15?i-9:i])stat(trait,i==18?"横扫":TRAIT_NAMES[trait-4]);
        }
        chapter("简介");
        text(Component.translatable("book.santalera."+key).getString());
        if(section(i)==0){
            chapter("可能掉落");
            var loot=Salvage.possible(preview,true);
            int columns=Math.max(1,(x+w-split-26)/20);
            for(int start=0;start<loot.size();start+=columns)
                lines.add(new Line(FormattedCharSequence.EMPTY,INK,-1,-2-start,21));
            if(i>=15 && i!=19)text("白骨武器仅军团成员掉落。");
            if(i==3)text("十字弩仅初级军团的巨盾弩手掉落。");
        }
        chapter("附录");
        var note=Component.translatable("book.santalera."+key+".note");
        if(net.minecraft.client.resources.language.I18n.exists("book.santalera."+key+".note"))text(note.getString());
        maxScroll=Math.max(0,lines.stream().mapToInt(Line::height).sum()-h+84);
    }
    // Rotate a single world-space scene. Body, head, passenger and banner all
    // share one camera, with the same depth buffer and mount sockets as in play.
    final FolioPick picker=new FolioPick();
    int hover=-1,pressed=-1;
    double pressX,pressY;
    int destination(Soldier m){
        if(section(selected)==2 && (m.isVehicle() || m.isPassenger())){
            var rider=m.getFirstPassenger() instanceof Soldier first?first:m;
            return rider instanceof Ivory i?(i.bow()?20:21):rider.heavy()?7:6;
        }
        var types=m instanceof Ivory?HOST:Ledger.TYPES;
        for(int i=0;i<types.size();i++)if(types.get(i).get()==m.getType())return m instanceof Ivory?15+i:i;
        return -1;
    }
    void scene(GuiGraphics g,int l,int t,int b,int d,int mx,int my){
        boolean pick=old==null && section(selected)>0 && mx>=l && mx<b && my>=t && my<d;
        hover=-1;
        if(pick)picker.begin(l,t,b-l,d-t);
        var rotation=new Quaternionf().rotateZ(Mth.PI).rotateX(-tilt).rotateY(angle);
        float minX=999,maxX=-999,minY=999,maxY=-999;
        for(var m:models){
            boolean horse=m instanceof Ivory u && u.horse();
            float pad=horse?1.36f:m.brute()?1.92f:1f;
            float height=m.standard()>0?3.88f:horse || m.brute()?m.getBbHeight()+.15f:2.27f;
            for(float xx:new float[]{-pad,pad})for(float yy:new float[]{0,height})for(float zz:new float[]{-pad,pad}){
                var pt=rotation.transform(new Vector3f((float)m.getX()+xx,(float)m.getY()+yy,(float)m.getZ()+zz));
                minX=Math.min(minX,pt.x);maxX=Math.max(maxX,pt.x);minY=Math.min(minY,pt.y);maxY=Math.max(maxY,pt.y);
            }
        }
        float scale=zoom*Math.min((b-l-4)/(maxX-minX),(d-t-4)/(maxY-minY));
        var p=g.pose();var dispatcher=minecraft.getEntityRenderDispatcher();
        g.enableScissor(l,t,b,d);
        p.pushPose();
        try{
            p.translate(panX+(l+b-scale*(maxX+minX))/2,panY+(t+d-scale*(maxY+minY))/2,160);
            p.scale(scale,scale,-scale);p.mulPose(rotation);
            Lighting.setupForEntityInInventory();
            dispatcher.setRenderShadow(false);
            float clock=(Util.getMillis()%300000)/50f;
            RenderSystem.runAsFancy(()->{
                for(var m:models){
                    m.tickCount=(int)clock;
                    dispatcher.render(m,m.getX(),m.getY(),m.getZ(),180,clock-(int)clock,p,pick?picker.collect(g.bufferSource(),models.indexOf(m)):g.bufferSource(),15728880);
                }
                g.flush();
            });
        }finally{
            dispatcher.setRenderShadow(true);
            Lighting.setupFor3DItems();p.popPose();g.disableScissor();
        }
        if(pick){
            int id=picker.at(mx,my);
            if(id>=0){
                int target=destination(models.get(id));
                if(known(target)){hover=target;picker.outline(g,id);}
            }
        }
    }
    // Arrow, venom, shield, impact, blade, basket, burst, heal, broken shield.
    static final String[] TRAIT_NAMES={"远程打击","毒","防御远程","击退","近战","搭载生物","爆炸","治疗","破盾攻击","抛射","穿甲","冲撞"};
    static final int[][] TRAITS={{4,5,8},{6,7,8},{8},{4,6,8},{8,9,10,11},{8,12,5},{8},{4,13,8},{4,14,12,8},{8},{9,15,7}};
    static final int[][] ICONS={
        {0x66,0xff,0xff,0xff,0x7e,0x3c,0x18,0},
        {0x66,0xe7,0xff,0xff,0x7e,0x7e,0x7e,0x7e},
        {0x1e,0x1e,0x9e,0x1e,0xde,0x3f,0x7f,0},
        {0x03,0x07,0x0e,0x5c,0x38,0x30,0x68,0x80},
        {0x00,0x04,0x82,0xff,0xff,0x82,0x04,0x00},
        {0x08,0x18,0x3c,0x7e,0x5e,0x4e,0x3c,0},
        {0x7e,0xff,0x99,0x99,0xff,0x7e,0x3c,0x18},
        {0x00,0x44,0x22,0xff,0x22,0x44,0,0},
        {0x81,0xc3,0x66,0x3c,0x18,0x5a,0x24,0x42},
        {0x18,0x24,0xff,0x81,0xff,0x5a,0x5a,0x7e},
        {0x81,0x52,0x3c,0xef,0x3c,0x5a,0x81,0},
        {0,0x18,0x18,0x7e,0x7e,0x18,0x18,0},
        {0x77,0xe7,0xcf,0xf3,0x67,0x2e,0x14,0x08},
        {0x38,0x44,0x82,0x02,0x07,0x02,0,0x07},
        {0x7e,0x42,0x4a,0xff,0x4a,0x42,0x24,0x18},
        {0,0x44,0x22,0x11,0x22,0x44,0,0},
        {0x63,0x66,0x3c,0x18,0x38,0x6c,0xc6,0x82},
        {0x3c,0x42,0x91,0x91,0x89,0x42,0x3c,0},
        {0xff,0x81,0xbd,0xa5,0x99,0x42,0x24,0x18},
        {0,0x3c,0x42,0x81,0x01,0x16,0x1c,0x1e},
        {0x18,0x3c,0x7e,0x18,0x18,0x18,0x7e,0},
        {0x76,0xe7,0xce,0x39,0x36,0x64,0xc2,0x81},
        {0x7e,0x99,0xbd,0xdb,0x99,0x42,0x3c,0}};
    void icon(GuiGraphics g,int n,int l,int t){
        int color=switch(n){case 0->0xffed4945;case 1->0xffc2d3da;case 2,11->0xff85cf9b;case 5,22->0xffc0da62;case 16,18->0xffaccbe2;case 6->0xffa2c7c4;case 10,12->0xffe58458;default->GOLD;};
        for(int j=0;j<8;j++)for(int i=0;i<8;i++)if((ICONS[n][j]&(128>>i))!=0)
            g.fill(l+i,t+j,l+i+1,t+j+1,j==1 && i==2?0xffffefce:color);
    }
    void chip(GuiGraphics g,int l,int t,int size,String label,boolean active,int mx,int my){
        boolean over=mx>=l && mx<l+size && my>=t && my<t+17;
        g.fill(l,t,l+size,t+17,over?0xff574831:active?0xff514057:0xff322935);
        if(active)g.fill(l,t,l+2,t+17,GOLD);
        int space=Math.min(size-6,font.width(label));
        fit(g,Component.literal(label).getVisualOrderText(),l+(size-space)/2,t+4,space,active?GOLD:INK);
    }
    int linkAt(double mx,double my){
        if(mx<split+8 || mx>=x+w-13 || my<y+51 || my>=y+h-26 || expanded)return -1;
        int top=y+53-scroll;
        for(var line:lines){
            if(my>=top && my<top+line.height-1)return line.link;
            top+=line.height;
        }
        return -1;
    }
    void fit(GuiGraphics g,FormattedCharSequence label,int x0,int y0,int available,int color){
        float size=Math.min(1f,(float)available/Math.max(1,font.width(label)));
        var pose=g.pose();pose.pushPose();pose.translate(x0,y0+(1-size)*4,0);pose.scale(size,size,1);
        g.drawString(font,label,0,0,color,false);pose.popPose();
    }
    void body(GuiGraphics g,int mx,int my){
        int l=split+9,b=x+w-14,top=y+53-scroll;
        int over=linkAt(mx,my);
        net.minecraft.world.item.ItemStack hover=null;
        g.enableScissor(split+5,y+51,b+1,y+h-26);
        for(var line:lines){
            if(line.link>=0){
                boolean open=known(line.link);
                g.fill(l-2,top,b,top+16,!open?0xff302833:over==line.link?0xff554730:0xff42364a);
                fit(g,line.text,l+4,top+4,b-l-17,line.color);
                g.drawString(font,open?">":"?",b-10,top+4,open?GOLD:MOSS,false);
            }else if(line.icon<=-2){
                var loot=Salvage.possible(models.getFirst(),true);
                int columns=Math.max(1,(x+w-split-26)/20),start=-2-line.icon;
                for(int i=0;i<columns && start+i<loot.size();i++){
                    int at=l+i*20;
                    var stack=loot.get(start+i).getDefaultInstance();
                    if(top+18>y+51 && top<y+h-26)g.renderItem(stack,at,top);
                    if(mx>=at && mx<at+16 && my>=top && my<top+16 && my>=y+51 && my<y+h-26)hover=stack;
                }
            }else if(line.icon>=0){
                icon(g,line.icon,l,top+2);
                fit(g,line.text,l+17,top+1,b-l-17,INK);
            }else{
                if(line.color==GOLD){
                    int edge=l+font.width(line.text)+6;
                    if(edge<b)g.fill(edge,top+9,b,top+10,0xff574930);
                }
                g.drawString(font,line.text,l,top+(line.color==GOLD?5:1),line.color,false);
            }
            top+=line.height;
        }
        g.disableScissor();
        if(maxScroll>0){
            int track=h-80,bar=track*track/(track+maxScroll);
            int start=y+52+(track-bar)*scroll/maxScroll;
            g.fill(b+4,y+52,b+6,y+52+track,0xff57495b);
            g.fill(b+4,start,b+6,start+bar,GOLD);
        }
        if(section(selected)==0 && mx>=l-2 && mx<l+14 && my>=y+51 && my<y+h-26){
            int at=(int)my-y-71+scroll;
            if(at>=0 && at<56)g.renderTooltip(font,Component.literal(STATS[at/14]),mx,my);
        }
        if(hover!=null)g.renderTooltip(font,hover,mx,my);
    }
    // A curved, shaded page edge travels over the spread in reading direction.
    private TextureTarget sheet;
    private Page printed;
    void releaseSheet(){
        if(sheet!=null)sheet.destroyBuffers();
        sheet=null;printed=null;
    }
    @Override public void removed(){releaseSheet();super.removed();}
    private void printPage(GuiGraphics g){
        var main=minecraft.getMainRenderTarget();
        if(sheet!=null && (main.width!=sheet.width || main.height!=sheet.height))releaseSheet();
        if(printed==old)return;
        g.flush();
        var current=snapshot();
        try{
            if(sheet==null)sheet=new TextureTarget(main.width,main.height,true,net.minecraft.client.Minecraft.ON_OSX);
            sheet.clear(net.minecraft.client.Minecraft.ON_OSX);
            sheet.bindWrite(true);
            restore(old);
            g.fill(x,y,x+w,y+h,0xff1e1924);
            page(g,-1,-1);
            g.flush();printed=old;
        }finally{
            main.bindWrite(true);restore(current);
        }
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float p){}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        g.fill(0,0,width,height,0x97070708);
        g.fill(x,y,x+w,y+h,0xff987550);g.fill(x+2,y+2,x+w-2,y+h-2,0xff1e1924);
        g.fill(x+5,y+5,x+107,y+h-5,0xff2a2230);
        g.fill(x+109,y+7,x+110,y+h-7,0xff80674b);
        g.renderItem(BOOK.get().getDefaultInstance(),x+9,y+9);
        g.drawString(font,title,x+30,y+13,GOLD,false);
        chip(g,x+8,y+32,47,"生灵",base()==0,mx,my);
        chip(g,x+57,y+32,47,"道具",base()==4,mx,my);
        for(int i=0;i<3;i++)chip(g,x+8+32*i,y+52,31,TABS[base()+i],tab==base()+i,mx,my);
        for(int row=0;row<rows() && row+offset<entries.size();row++){
            int i=entries.get(row+offset);
            int top=y+73+row*18;
            chip(g,x+8,top,96,"",i==selected,mx,my);
            int color=i==selected?GOLD:INK;
            if(item(i)!=null){
                g.renderItem(item(i).stack(),x+11,top);
                fit(g,Component.literal(name(i)).getVisualOrderText(),x+30,top+4,71,color);
                continue;
            }
            fit(g,Component.literal(label(i)).getVisualOrderText(),x+12,top+4,34,i==selected?GOLD:MOSS);
            fit(g,Component.literal(name(i)).getVisualOrderText(),x+49,top+4,53,color);
        }
        if(entries.size()>rows()){
            int track=rows()*18,start=y+73+offset*track/entries.size();
            g.fill(x+104,start,x+106,start+rows()*track/entries.size(),GOLD);
        }
        chip(g,x+8,y+h-27,96,"我的收藏  "+(java.util.stream.IntStream.range(0,Ledger.IDS.size()).filter(this::known).filter(this::saved).count()+ItemIndex.PAGES.keySet().stream().filter(this::known).filter(this::saved).count()),tab==3,mx,my);
        float f=(Util.getMillis()-turn)/510f;
        if(old==null || turn==0 || f>=1){old=null;releaseSheet();page(g,mx,my);return;}
        printPage(g);
        page(g,mx,my);
        PageTurn.draw(g,sheet,x+111,y+5,x+w-5,y+h-5,reverse,f);
    }
    int previewButton(){
        int available=expanded?w-124:split-x-118;
        return Math.min(65,showcase!=null && item(selected).armor()?(available-2)/2:available);
    }
    void page(GuiGraphics g,int mx,int my){
        int l=x+116,b=x+w-8;
        if(selected<0){
            if(tab!=3){
                g.drawCenteredString(font,"尚未收录",(l+b)/2,y+h/2-11,GOLD);
                String help=switch(tab){
                    case 0->"击杀对应生物后收录";
                    case 1->"参与击杀，骑手与坐骑全部阵亡后收录";
                    case 2->"参与击杀，军团全灭后收录";
                    default->"获得对应道具后收录";
                };
                g.drawCenteredString(font,help,(l+b)/2,y+h/2+8,MOSS);
                return;
            }
            g.drawCenteredString(font,"还没有收藏",(l+b)/2,y+h/2-11,GOLD);
            g.drawCenteredString(font,"打开条目，点击右下角收藏",(l+b)/2,y+h/2+8,MOSS);
            return;
        }
        g.fillGradient(l,y+8,b,y+44,0xff4b3b52,0xff302738);
        int start=l+9;
        if(section(selected)==2){g.renderItem(FLAGS.get(company(selected)-1).get().getDefaultInstance(),start,y+18);start+=21;}
        String meta=label(selected);
        if(showcase!=null){
            g.renderItem(item(selected).stack(),start,y+18);start+=21;
            meta="道具  /  "+TABS[section(selected)];
        }else{
            meta+="  ·  击杀 "+reader.getLong("kills"+number(selected));
            meta+="  ·  隶属："+(selected==28?"阴暗尸潮、森白骸骨":selected>=15?"森白骸骨":"阴暗尸潮");
        }
        fit(g,Component.literal(meta).getVisualOrderText(),start,y+30,b-start-(history.isEmpty()?4:46),MOSS);
        var pose=g.pose();pose.pushPose();pose.translate(start,y+12,0);
        float sz=Math.min(1.56f,(b-start-46f)/font.width(name(selected)));
        pose.scale(sz,sz,1);
        g.drawString(font,name(selected),0,0,GOLD,true);pose.popPose();
        if(!history.isEmpty())chip(g,b-43,y+17,39,"< 返回",false,mx,my);
        g.fill(l,y+45,b,y+46,0xff856846);
        int edge=expanded?b:split-2;
        g.fillGradient(l,y+50,edge,y+h-28,0xff514559,0xff292433);
        if(showcase==null)scene(g,l,y+50,edge,y+h-28,mx,my);
        else showcase.render(this,g,l,y+50,edge,y+h-28);
        if(mx>=l && mx<edge && my>=y+50 && my<y+h-28 && !drag){
            String label=zoom>1?Math.round(zoom*100)+"% · 右键复位":"滚轮缩放";
            int wide=font.width(label);
            if(wide+8<edge-l){
                g.fill(l+2,y+52,l+wide+6,y+65,0xb8201826);
                g.drawString(font,label,l+4,y+54,GOLD,false);
            }
        }
        int button=previewButton();
        chip(g,l,y+h-23,button,expanded?"收起":"放大",false,mx,my);
        if(showcase!=null && item(selected).armor())
            chip(g,l+button+2,y+h-23,button,showcase.outfit?"单件":"整套",showcase.outfit,mx,my);
        int hintWidth=edge-l-72-(expanded?50:0);
        if(hover>=0 && !drag && hintWidth>=36)
            fit(g,Component.literal("› "+name(hover)).getVisualOrderText(),l+71,y+h-19,hintWidth,GOLD);
        else if(hintWidth>=44 && section(selected)<5 && (showcase==null || !item(selected).armor()))g.drawString(font,"拖动旋转",l+71,y+h-19,MOSS,false);
        chip(g,b-46,y+h-23,46,saved(selected)?"取消收藏":"收藏",saved(selected),mx,my);
        if(!expanded){
            body(g,mx,my);
            fit(g,Component.literal(maxScroll>0?"滚轮翻阅":"Esc 合卷").getVisualOrderText(),split+8,y+h-19,b-split-57,MOSS);
        }
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(selected>=0 && mx>=x+116 && mx<(expanded?x+w-8:split-2) && my>=y+50 && my<y+h-28){
            zoomAt(mx,my,zoom*(float)Math.pow(1.17,dy));pressed=hover=-1;return true;
        }
        if(mx>=x+5 && mx<x+108){
            offset=Mth.clamp(offset-(int)Math.signum(dy),0,Math.max(0,entries.size()-rows()));return true;
        }
        if(!expanded)scroll=Mth.clamp(scroll-(int)Math.signum(dy)*28,0,maxScroll);
        return true;
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy){
        if(drag && button==0){
            if(Math.hypot(mx-pressX,my-pressY)>2)pressed=-1;
            angle+=(float)dx*.023F;
            tilt=Mth.clamp(tilt+(float)dy*.012f,-.3f,showcase==null?1.38f:.7f);return true;
        }
        return super.mouseDragged(mx,my,button,dx,dy);
    }
    @Override public boolean mouseReleased(double mx,double my,int button){
        if(drag && button==0 && pressed>=0 && known(pressed) && pressed==hover && Math.hypot(mx-pressX,my-pressY)<=2){
            drag=false;history.push(selected);select(pressed);pressed=hover=-1;return true;
        }
        drag=false;return super.mouseReleased(mx,my,button);
    }
    @Override public boolean mouseClicked(double mx,double my,int button){
        int a=(int)mx-x,b=(int)my-y;
        if(a>=8 && a<104){
            if(b>=32 && b<49)change(a<56?0:4);
            if(b>=52 && b<69)change(base()+(a-8)/32);
            if(b>=h-27 && b<h-10)change(3);
            else if(b>=73 && b<73+rows()*18 && offset+(b-73)/18<entries.size()){
                history.clear();select(entries.get(offset+(b-73)/18));
            }
            return true;
        }
        if(selected>=0){
            if(a>=w-54 && a<w-8 && b>=h-23 && b<h-6){mark();return true;}
            if(!history.isEmpty() && a>=w-51 && a<w-12 && b>=17 && b<34){select(history.pop());return true;}
            if(b>=h-23 && b<h-6 && a>=116){
                int size=previewButton();
                if(a<116+size){expanded=!expanded;zoomAt(mx,my,1);return true;}
                if(showcase!=null && item(selected).armor() && a>=118+size && a<118+2*size){
                    showcase.toggle();return true;
                }
            }
            if(a>=116 && mx<(expanded?x+w-8:split-2) && b>=50 && b<h-28){if(button==1){zoomAt(mx,my,1);return true;}drag=true;pressed=hover;pressX=mx;pressY=my;return true;}
            int id=linkAt(mx,my);
            if(id>=0 && known(id)){history.push(selected);select(id);return true;}
        }
        return super.mouseClicked(mx,my,button);
    }
}
