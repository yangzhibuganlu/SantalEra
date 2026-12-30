package dev.santalera;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.network.PacketDistributor;
import static dev.santalera.Tools.*;

final class StaffScreen extends Screen {
    final CompoundTag t;
    final boolean team,draft;
    boolean clear;
    int x,y,page;
    final int[] sizes=new int[2];
    StaffScreen(CompoundTag t){
        super((t.getInt("tool")==1?SantalEra.MOTION:SantalEra.HATE).get().getDescription());
        this.t=t;team=t.getInt("tool")==2;draft=t.getBoolean("draft");clear=t.getBoolean("clear");
        for(int i=0;i<t.getInt("size");i++)sizes[t.getBoolean("a"+i)?0:1]++;
        page=pages()-1;
    }
    static void show(CompoundTag t){
        net.minecraft.client.Minecraft.getInstance().setScreen(t.contains("pages")?new Folio(t):new StaffScreen(t));
    }
    int pages(){return Math.max(1,(Math.max(sizes[0],sizes[1])+2)/3);}
    void send(int command,int arg){
        PacketDistributor.sendToServer(new Tools.Pick(t.getInt("token"),t.getInt("tool"),command,arg));onClose();
    }
    void button(int l,int top,int w,String label,Runnable run,boolean chosen,boolean enabled){
        addRenderableWidget(new Button(x+l,y+top,w,17,Component.literal(label),b->run.run(),msg->msg.get()){
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){
                int a=getX(),b=getY();boolean over=active && isHoveredOrFocused();
                g.fill(a,b,a+w,b+17,over?0xffeac17f:chosen?0xffbd9a68:0xff59495d);
                g.fill(a+1,b+1,a+w-1,b+16,over?0xff574459:chosen?0xff48394e:0xff2d2635);
                g.drawCenteredString(font,getMessage(),a+w/2,b+4,!active?0xff867889:chosen?0xfff7d292:0xffeee3d4);
            }
        }).active=enabled;
    }
    void btn(int l,int top,int w,String text,Runnable r,boolean selected){button(l,top,w,text,r,selected,true);}
    String toggle(){return clear?"清除个体例外":"保留个体例外";}
    @Override protected void init(){
        x=(width-300)/2;y=(height-218)/2;
        if(draft){
            int[] pos=new int[2];
            for(int i=0;i<t.getInt("size");i++){
                int side=t.getBoolean("a"+i)?0:1,row=pos[side]++-page*3,idx=i;
                if(row>=0 && row<3)btn(10+143*side,82+row*18,137,
                    font.plainSubstrByWidth(t.getString("row"+i),118)+"  ×",()->send(DROP,idx),false);
            }
            if(t.contains("who")){
                button(10,42,137,"加入甲方",()->send(LEFT,0),true,t.getBoolean("left"));
                button(153,42,137,"加入乙方",()->send(RIGHT,0),true,t.getBoolean("right"));
            }else btn(10,42,280,"继续选取  ·  返回世界右击"+(team?"领队":"生物"),this::onClose,false);
            button(10,138,25,"<",()->{page--;rebuildWidgets();},false,page>0);
            button(83,138,25,">",()->{page++;rebuildWidgets();},false,page<pages()-1);
            btn(114,138,176,team?toggle():t.getBoolean("mutual")?"双方互攻":"仅甲方攻击乙方",()->send(MODE,0),false);
            btn(10,177,90,"取消编组",()->send(CANCEL,0),false);
            button(105,177,185,"确认开始",()->send(START,0),true,sizes[0]>0 && sizes[1]>0 && !t.contains("who"));
        }else if(team){
            for(int i=0;i<6;i++){
                int k=i;
                btn(10+94*(i%3),53+20*(i/3),92,ACTIONS[i],()->send(STATE,k|(clear?256:0)),t.getInt("action")==i);
            }
            for(int i=0;i<3;i++){
                int k=i;
                btn(10+94*i,111,92,i==1?"全团对外攻击":HATES[i],()->send(HOSTILITY,k|(clear?256:0)),t.getInt("enemies")==0 && t.getInt("hate")==i);
            }
            btn(10,132,137,toggle(),()->{clear=!clear;rebuildWidgets();},clear);
            button(153,132,137,"本团退出对阵",()->send(LEAVE,0),false,t.getInt("enemies")>0);
            btn(10,162,280,"追加仇恨  ·  编排双方",()->send(BEGIN,clear?1:0),true);
        }else{
            btn(10,63,137,"恢复正常",()->send(RESET,0),false);
            btn(153,63,137,"无差别攻击",()->send(ALL,0),t.getInt("hate")==1 && t.getInt("enemies")==0);
            btn(10,112,280,"指派攻击  ·  选择目标",()->send(BEGIN,0),true);
        }
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float p){}
    void line(GuiGraphics g,int left,int top,String text,int color){
        g.drawString(font,font.plainSubstrByWidth(text,290-left),x+left,y+top,color,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        int gold=0xffebc381,soft=0xffc7bacc;
        g.fill(0,0,width,height,0x72100d14);
        g.fill(x,y,x+300,y+218,0xff987550);g.fill(x+2,y+2,x+298,y+216,0xff1e1924);
        g.fill(x+5,y+5,x+295,y+24,0xff423549);
        g.renderItem((team?SantalEra.HATE:SantalEra.MOTION).get().getDefaultInstance(),x+9,y+6);
        line(g,30,10,title.getString(),gold);
        line(g,183,10,draft?"编组中 · 尚未生效":team?"全军指令":"个体指令",soft);
        if(draft){
            line(g,11,29,t.contains("who")?"当前选中  "+t.getString("who"):"点击名单移除，重新选取可换边",soft);
            line(g,12,68,"甲方   "+sizes[0],gold);line(g,155,68,"乙方   "+sizes[1],0xffbdd5e5);
            g.drawCenteredString(font,(page+1)+" / "+pages(),x+59,y+142,soft);
            String error=t.getString("error");
            line(g,11,161,error.isEmpty()?(team?"双方互攻，已有盟军并入，待命团恢复自主":"点击上方模式键切换单向或互攻"):error,error.isEmpty()?soft:0xffff9882);
            line(g,11,201,"Esc 保留名单  ·  右击空气重新打开",soft);
        }else{
            line(g,11,30,t.getString("who"),0xffffecd1);
            int n=t.getInt("enemies"),hate=t.getInt("hate");
            if(team){
                line(g,11,41,"军团行为",gold);
                line(g,11,98,"仇恨  ·  "+(n>0?"对阵 "+n+" 团，切换仇恨将退出对阵":"当前"+(hate==1?"无差别攻击团外目标":HATES[hate])),gold);
                line(g,11,186,"编组需要最后确认，其他指令立即生效",soft);
                line(g,11,200,"待命、游荡、巡游期间暂停攻击",soft);
            }else{
                line(g,11,46,"当前  ·  "+(n>0?(hate==3?"指定目标 ":"军团对阵 ")+n:HATES[hate]),gold);
                line(g,11,87,t.getBoolean("member")?"恢复后重新听从军团指令":"恢复后使用原有行为",soft);
                line(g,11,140,"先选甲方，再右击其他生物加入任意一方。",soft);
                line(g,11,155,"可单向指派，也可切换为双方互攻。",soft);
                line(g,11,170,"编组期间不改变原有仇恨。",soft);
                line(g,11,197,"没有攻击能力的生物只会追逐。",gold);
            }
        }
        super.render(g,mx,my,partial);
    }
}
