package dev.santalera;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import java.util.TreeSet;

/** Bend the outgoing sheet round a cylinder. Along its axis the paper keeps its length. */
final class PageTurn {
    private final float width,height,corner,sign,top,sx,sy,slope,crease,radius,arc;
    private final Matrix4f pose;
    private BufferBuilder mesh;
    private PageTurn(GuiGraphics g,TextureTarget sheet,int l,int t,int r,int b,boolean reverse,float f){
        float scale=(float)Minecraft.getInstance().getWindow().getGuiScale();
        sx=scale/sheet.width;sy=scale/sheet.height;
        pose=g.pose().last().pose();
        width=r-l;height=b-t;corner=reverse?l:r;sign=reverse?1:-1;top=t;
        float eased=f*f*(3-2*f);
        slope=(.64f-.44f*eased)*Math.min(1,width/height);
        radius=Math.min(width,height)*.070f*Mth.sin(f*Mth.PI);
        arc=radius*Mth.PI;
        crease=(width+slope*height)*eased+arc*.5f;
    }
    static void draw(GuiGraphics g,TextureTarget sheet,int l,int t,int r,int b,boolean reverse,float f){
        g.flush();
        var page=new PageTurn(g,sheet,l,t,r,b,reverse,Mth.clamp(f,0,1));
        g.enableScissor(l,t,r,b);
        RenderSystem.disableCull();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        try{
            // Contact shadow on the revealed page, fading away from the curl.
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            page.strip(0,0,0);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0,sheet.getColorTextureId());
            page.strip(1,0,0);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            page.strip(2,0,0);
            page.strip(2,1.0f,1);
            page.strip(2,4.0f,2);
            page.strip(2,4.6f,1);
        }finally{
            RenderSystem.enableCull();RenderSystem.disableBlend();g.disableScissor();
        }
    }
    // Source strips parallel to the spine of the bend, split at all four corners.
    private void strip(int layer,float inset,int paint){
        float lo=(1+slope)*inset,hi=width+slope*height-lo;
        float ridge=crease-arc*.5f;
        float boundary=crease-radius;
        if(layer==0){lo=Math.max(lo,boundary-radius*1.3f);hi=Math.min(hi,boundary);}
        if(layer==1)lo=Math.max(lo,ridge);
        if(layer==2)hi=Math.min(hi,ridge);
        if(hi-lo<.001f)return;
        var cuts=new TreeSet<Float>();cuts.add(lo);cuts.add(hi);
        cuts.add(Mth.clamp(width-inset+slope*inset,lo,hi));
        cuts.add(Mth.clamp(inset+slope*(height-inset),lo,hi));
        for(int k=0;k<=40;k++)cuts.add(Mth.clamp(crease-arc*k/40f,lo,hi));
        mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,layer==1?DefaultVertexFormat.POSITION_TEX_COLOR:DefaultVertexFormat.POSITION_COLOR);
        float prev=lo;
        for(float s:cuts){
            if(s<=prev)continue;
            point(prev,false,inset,layer,paint);point(prev,true,inset,layer,paint);
            point(s,true,inset,layer,paint);point(s,false,inset,layer,paint);
            prev=s;
        }
        BufferUploader.drawWithShader(mesh.buildOrThrow());
    }
    private void point(float s,boolean end,float pad,int layer,int paint){
        float v=end?Math.min(height-pad,(s-pad)/slope):Math.max(pad,(s-width+pad)/slope);
        float u=s-v*slope;
        float x=corner+sign*u,y=top+v;
        if(layer==0){
            float fade=1-(crease-radius-s)/(1.3f*radius);
            mesh.addVertex(pose,x,y,510).setColor((int)(Mth.clamp(fade,0,1)*128)<<24|0x0f0913);
            return;
        }
        float distance=Math.max(0,crease-s);
        float theta=Math.min(Mth.PI,distance/Math.max(.00001f,radius));
        float shift=(distance+(distance>=arc?distance-arc:-radius*Mth.sin(theta)))/(1+slope*slope);
        float light=Mth.sin(theta);
        var vertex=mesh.addVertex(pose,x+sign*shift,y+shift*slope,511+layer+pad);
        if(layer==1){
            int tone=(int)(255-104*light*light);
            vertex.setUv(x*sx,1-y*sy).setColor(tone,tone,tone,255);
        }else{
            // Unprinted reverse in the binding colours, with a narrow inset rule.
            int base=paint==0?0xffac926f:paint==2?0xff816c59:0xff483c50;
            vertex.setColor(Mth.lerpInt(light*light,base>>16&255,128),
                Mth.lerpInt(light*light,base>>8&255,111),Mth.lerpInt(light*light,base&255,132),255);
        }
    }
}
