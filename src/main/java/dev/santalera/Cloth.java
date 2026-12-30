package dev.santalera;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;


final class Cloth implements BlockEntityRenderer<Standard.Pole> {
    // Per-column hem traced from the seven original 32 px item sprites.
    static final int[][] HEMS={{25, 23, 25, 23, 23, 23, 25, 23, 25, 24, 24, 23, 23, 24, 23, 24, 23, 23, 23, 25}, {24, 23, 24, 23, 25, 25, 23, 23, 22, 24, 24, 21, 22, 22, 24, 25, 25, 23, 23, 23}, {20, 21, 22, 22, 22, 22, 24, 23, 24, 24, 24, 23, 23, 22, 24, 22, 23, 21, 23, 22}, {21, 22, 23, 24, 25, 25, 24, 25, 26, 24, 24, 27, 27, 25, 25, 25, 24, 25, 24, 24}, {22, 24, 22, 25, 23, 24, 23, 25, 22, 24, 24, 24, 24, 24, 24, 25, 23, 23, 22, 22}, {19, 20, 20, 23, 23, 25, 25, 25, 27, 24, 24, 27, 25, 24, 23, 23, 23, 23, 21, 19}, {23, 23, 22, 23, 23, 25, 24, 26, 25, 24, 24, 26, 27, 25, 26, 24, 24, 23, 22, 23}};
    @Override public boolean shouldRenderOffScreen(Standard.Pole pole){return true;}
    @Override public void render(Standard.Pole pole,float partial,PoseStack p,MultiBufferSource buffers,int light,int overlay){
        var state=pole.getBlockState();
        if(!(state.getBlock() instanceof Standard.Flag) || pole.getLevel()==null)return;
        int n=-1;
        for(int i=0;i<Standard.poles.size();i++)if(Standard.poles.get(i).get()==state.getBlock()){n=i/2+1;break;}
        if(n<1)return;
        p.pushPose();
        boolean wall=state.getBlock() instanceof Standard.Wall;
        p.translate(.5,wall?-.72:0,.5);
        float angle=wall?state.getValue(Standard.Wall.FACE).toYRot():state.getValue(Standard.Standing.ROT)*22.5F;
        p.mulPose(Axis.YP.rotationDegrees(-angle));
        if(wall)p.translate(0,0,-.37);
        p.scale(1,1.75F,1);
        draw(n,(pole.getLevel().getGameTime()%6000)+partial+(pole.getBlockPos().getX()%200)*0.13F,0,p,buffers,light);
        p.popPose();
    }
    static void draw(int n,float time,float stride,PoseStack p,MultiBufferSource buffers,int light){
        draw(n,time,stride,p,buffers,light,false);
    }
    static void draw(int n,float time,float stride,PoseStack p,MultiBufferSource buffers,int light,boolean carried){
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SantalEra.id("textures/item/standard_"+n+".png")));
        p.pushPose();
        p.scale(1/32f,1/32f,1/32f);
        var mesh=new Mesh(p.last(),out,light);
        if(carried){
            for(int i=0;i<6;i++){
                mesh.box(15,30,17,32,0,2);
                p.translate(0,2,0);
            }
        }
        mesh.box(15,2,17,32,0,2);
        mesh.box(3,4,29,6,0,2);
        mesh.box(14,0,19,4,0,1.7F);
        // The pole stays planted, only the cloth below the crossbar swings.
        p.translate(0,26,1.85);
        p.mulPose(Axis.XP.rotationDegrees(3*Mth.sin(time*Mth.TWO_PI/60)+1.7F*stride));
        p.translate(0,-26,0);
        for(int x=6;x<26;x++)mesh.box(x,6,x+1,n<=7?HEMS[n-1][x-6]:IvoryArt.HEMS[n-8][x-6],0,1.5F);
        p.popPose();
    }
    record Mesh(PoseStack.Pose pose,VertexConsumer out,int light){
        void v(float x,float y,float z,float u,float v,float nx,float ny,float nz){
            out.addVertex(pose,x-16,32-y,z).setColor(255,255,255,255).setUv(u/32,v/32)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,nx,ny,nz);
        }
        void box(float a,float t,float b,float d,float z,float width){
            float f=z+width/2,k=z-width/2;
            for(int i:new int[]{1,-1}){
                float h=i==1?f:k;
                v(a,t,h,a,t,0,0,i);v(a,d,h,a,d,0,0,i);v(b,d,h,b,d,0,0,i);v(b,t,h,b,t,0,0,i);
                float x=i==1?b:a,u=x-i*.4F;
                v(x,t,f,u,t,i,0,0);v(x,d,f,u,d,i,0,0);v(x,d,k,u,d,i,0,0);v(x,t,k,u,t,i,0,0);
                float y=i==1?t:d,w=y+i*.4F;
                v(a,y,f,a,w,0,i,0);v(b,y,f,b,w,0,i,0);v(b,y,k,b,w,0,i,0);v(a,y,k,a,w,0,i,0);
            }
        }
    }
}
