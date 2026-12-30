package dev.santalera;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import java.util.*;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** GUI-resolution depth and owner buffer for the current preview, only while hovered.
 * The dispatcher supplies vertices after camera, mount, poses and equipment transforms.
 * No world entities, GPU readbacks or extra render passes. */
final class FolioPick {
    private int left,top,width,height;
    private float[] depth=new float[0];
    private int[] owners=new int[0];
    void begin(int x,int y,int w,int h){
        left=x;top=y;width=w;height=h;
        if(depth.length<w*h){depth=new float[w*h];owners=new int[w*h];}
        Arrays.fill(depth,0,w*h,Float.NEGATIVE_INFINITY);
        Arrays.fill(owners,0,w*h,-1);
    }
    // Alpha is tested at each covered pixel. The two flat faces of a generated
    // item span its whole sprite, including the empty space around the blade.
    private interface Mask { boolean solid(float u,float v); }
    private static final Mask OPAQUE=(u,v)->true;
    private final Map<RenderType,Mask> layers=new IdentityHashMap<>();
    private final Map<TextureAtlasSprite,Mask> items=new IdentityHashMap<>();
    private final List<TextureAtlasSprite> sprites=new ArrayList<>();
    private static final java.util.regex.Pattern DIRECT=java.util.regex.Pattern.compile("santalera:textures/[a-z0-9_./-]+[.]png");
    private static int pixel(float t,int size){return Math.max(0,Math.min(size-1,(int)(size*t)));}
    private Mask load(RenderType layer){
        var id=DIRECT.matcher(layer.toString());
        if(!id.find())return OPAQUE;
        try(var stream=Minecraft.getInstance().getResourceManager().open(ResourceLocation.parse(id.group()));
            var image=NativeImage.read(stream)){
            int w=image.getWidth(),h=image.getHeight();
            var mask=new boolean[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)mask[y*w+x]=(image.getPixelRGBA(x,y)>>>24)>25;
            return (u,v)->mask[pixel(v,h)*w+pixel(u,w)];
        }catch(java.io.IOException ignored){return OPAQUE;}
    }
    private Mask sprite(float u,float v){
        if(sprites.isEmpty()){
            var mc=Minecraft.getInstance();
            var atlas=mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            for(var id:mc.getResourceManager().listResources("textures/item",k->k.getNamespace().equals("santalera") && k.getPath().endsWith(".png")).keySet()){
                String path=id.getPath();
                sprites.add(atlas.apply(SantalEra.id(path.substring(9,path.length()-4))));
            }
        }
        for(var s:sprites)if(u>=s.getU0() && u<=s.getU1() && v>=s.getV0() && v<=s.getV1()){
            return items.computeIfAbsent(s,key->{
                int w=key.contents().width(),h=key.contents().height();
                return (a,b)->(key.getPixelRGBA(0,pixel((a-key.getU0())/(key.getU1()-key.getU0()),w),
                        pixel((b-key.getV0())/(key.getV1()-key.getV0()),h))>>>24)>25;
            });
        }
        return OPAQUE;
    }
    MultiBufferSource collect(MultiBufferSource buffers,int index){
        return layer->new VertexConsumer(){
            final VertexConsumer delegate=buffers.getBuffer(layer);
            final float[] xyz=new float[12];
            final float[] uv=new float[12];
            final boolean atlas=layer.toString().contains("textures/atlas/blocks.png");
            int n;
            public VertexConsumer addVertex(float x,float y,float z){
                delegate.addVertex(x,y,z);
                xyz[n++]=x-left;xyz[n++]=y-top;xyz[n++]=z;
                return this;
            }
            public VertexConsumer setColor(int r,int g,int b,int a){delegate.setColor(r,g,b,a);return this;}
            public VertexConsumer setUv(float u,float v){delegate.setUv(u,v);
                uv[n-3]=u;uv[n-2]=v;
                if(n==12){
                    Mask mask=atlas?sprite((uv[0]+uv[6])*.5f,(uv[1]+uv[7])*.5f):layers.computeIfAbsent(layer,FolioPick.this::load);
                    triangle(index,xyz,uv,mask,3,6);triangle(index,xyz,uv,mask,6,9);n=0;
                }
                return this;}
            public VertexConsumer setUv1(int u,int v){delegate.setUv1(u,v);return this;}
            public VertexConsumer setUv2(int u,int v){delegate.setUv2(u,v);return this;}
            public VertexConsumer setNormal(float x,float y,float z){delegate.setNormal(x,y,z);return this;}
        };
    }
    private void triangle(int index,float[] p,float[] uv,Mask mask,int b,int c){
        float ax=p[0],ay=p[1],dx=p[b]-ax,dy=p[b+1]-ay,ex=p[c]-ax,ey=p[c+1]-ay;
        float det=dx*ey-dy*ex;
        if(Math.abs(det)<.001f)return;
        int x0=Math.max(0,(int)Math.min(ax,Math.min(p[b],p[c])));
        int x1=Math.min(width-1,(int)Math.max(ax,Math.max(p[b],p[c])));
        int y0=Math.max(0,(int)Math.min(ay,Math.min(p[b+1],p[c+1])));
        int y1=Math.min(height-1,(int)Math.max(ay,Math.max(p[b+1],p[c+1])));
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
            float u=x+.5f-ax,v=y+.5f-ay;
            float m=(u*ey-v*ex)/det,n=(dx*v-dy*u)/det;
            if(m<0 || n<0 || m+n>1)continue;
            float z=p[2]+m*(p[b+2]-p[2])+n*(p[c+2]-p[2]);
            int k=y*width+x;
            if(z>depth[k] && mask.solid(uv[0]*(1-m-n)+uv[b]*m+uv[c]*n,uv[1]*(1-m-n)+uv[b+1]*m+uv[c+1]*n)){depth[k]=z;owners[k]=index;}
        }
    }
    int at(int x,int y){
        x-=left;y-=top;
        return x<0 || y<0 || x>=width || y>=height?-1:owners[y*width+x];
    }
    void outline(GuiGraphics g,int id){
        g.pose().pushPose();g.pose().translate(0,0,485);
        for(int y=1;y<height-1;y++)for(int x=1;x<width-1;x++){
            int k=y*width+x;
            if(owners[k]==id)continue;
            if(owners[k-1]==id || owners[k+1]==id || owners[k-width]==id || owners[k+width]==id)
                g.fill(left+x,top+y,left+x+1,top+y+1,0xffffdc86);
        }
        g.pose().popPose();
    }
}
