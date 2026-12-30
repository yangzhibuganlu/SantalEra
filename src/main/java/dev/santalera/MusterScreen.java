package dev.santalera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import static dev.santalera.SantalEra.*;

final class MusterScreen extends Screen {
    private static final String[] COUNTS={"巨盾1·盾3·弩3·尸5","巨盾1·盾5·尸10","巨盾1·弩5·尸10",
        "骑组1·弩3·斧8·尸10","骑组3·盾8","骑组6·地弩8","骑组1·巨盾8",
        "剑1 枪2 弓5 兵10","剑5 枪2 兵15","弓骑3 兵15",
        "弓骑1 弓15 兵6","骑士1 枪15","骑士7 骑射2","地狱 · 双军25"};
    private int x,y;
    private int page;
    private static final String[] PAGES={"阴暗尸潮","森白骸骨","综合军团"};
    MusterScreen(){super(Component.literal("军团号角"));}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        x=(width-310)/2; y=(height-208)/2;
        for(int i=0;i<PAGES.length;i++){
            int tab=i;
            addRenderableWidget(new Button(x+9+99*i,y+6,94,19,Component.literal(PAGES[i]),
                    b->{page=tab;rebuildWidgets();},label->label.get()){
                @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){
                    int a=getX(),b=getY();
                    boolean active=tab==page;
                    int trim=active?0xffecc27b:isHoveredOrFocused()?0xffc79f68:0xff715871;
                    g.fill(a,b,a+94,b+19,trim);
                    g.fill(a+1,b+1,a+93,b+18,active?0xff534054:0xff302636);
                    g.drawCenteredString(font,getMessage(),a+47,b+5,active?0xffffe4a0:0xffeed6ae);
                }
            });
        }
        for(int i=0;i<(page==0?7:page==1?6:1);i++){
            int n=i+(page==0?1:page==1?8:14);
            addRenderableWidget(new Button(x+9+(n==14?74:i<3?0:149),y+50+(i<3?i:i-3)*34,143,32,Component.translatable("company.santalera."+n),
                    b->{onClose(); PacketDistributor.sendToServer(new Horn.Choice(n));},label->label.get()){
                @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){
                    int a=getX(),b=getY();
                    boolean hi=isHoveredOrFocused();
                    g.fill(a,b,a+143,b+32,hi?0xffe5c482:n==14?0xffd98a54:(n<=3 || n>=8 && n<=10)?0xff79638a:0xff875442);
                    g.fill(a+1,b+1,a+142,b+31,hi?0xff45392b:0xff302636);
                    g.pose().pushPose();
                    g.pose().translate(a+3,b+2,0);
                    g.pose().scale(1.75f,1.75f,1);
                    g.renderItem(FLAGS.get(n-1).get().getDefaultInstance(),0,0);
                    g.pose().popPose();
                    g.drawString(font,getMessage(),a+34,b+4,hi?0xffffe4a0:0xfff3e6cd,false);
                    g.drawString(font,COUNTS[n-1],a+34,b+18,0xffcabecc,false);
                }
            });
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        g.fill(0,0,width,height,0x8a0d110f);
        g.fill(x,y,x+310,y+208,0xff907451);
        g.fill(x+2,y+2,x+308,y+206,0xff1e1924);
        g.fill(x+10,y+29,x+300,y+30,0xff67513a);
        if(page==2){
            g.drawCenteredString(font,"地狱军团",x+155,y+36,0xffe19975);
            g.drawCenteredString(font,"阴暗尸潮  ×  森白骸骨",x+155,y+103,0xffecc27b);
            g.drawCenteredString(font,"盾阵在前，枪弓在后，骑兵分守两翼。",x+155,y+122,0xffd4c4bc);
        }else{
            g.drawCenteredString(font,"初级军团",x+80,y+36,0xffb9c79c);
            g.drawCenteredString(font,"精英军团",x+229,y+36,0xffe19975);
        }
        g.drawCenteredString(font,"选择军团预览落点  ·  右键确认  ·  潜行右键取消",x+155,y+188,0xffafa891);
        super.render(g,mx,my,partial);
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial){}
}
