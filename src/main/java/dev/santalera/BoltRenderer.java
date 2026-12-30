package dev.santalera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A broken iron broadhead, tapered barbs, wrapped shaft and crossed green fletching. */
final class BoltRenderer extends EntityRenderer<CarrionBolt> {
    private final ModelPart bolt;
    BoltRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        var mesh=new MeshDefinition();
        var cubes=CubeListBuilder.create()
            .texOffs(0,0).addBox(-10,-.48F,-.48F,17,1,1)
            .texOffs(0,4).addBox(4,-.75F,-.75F,2,1.5F,1.5F)
            .texOffs(0,9).addBox(6,-1.9F,-1.9F,2,3.8F,3.8F)
            .texOffs(0,9).addBox(8,-1.2F,-1.2F,1.8F,2.4F,2.4F)
            .texOffs(0,9).addBox(9.8F,-.55F,-.55F,1.7F,1.1F,1.1F)
            .texOffs(0,18).addBox(-10,-2.1F,-.15F,4,4.2F,.3F)
            .texOffs(0,18).addBox(-10,-.15F,-2.1F,4,.3F,4.2F)
            .texOffs(0,4).addBox(-6,-.7F,-.7F,1,1.4F,1.4F);
        mesh.getRoot().addOrReplaceChild("bolt",cubes,net.minecraft.client.model.geom.PartPose.ZERO);
        bolt=LayerDefinition.create(mesh,64,32).bakeRoot();
    }
    @Override public ResourceLocation getTextureLocation(CarrionBolt a) {
        return SantalEra.id("textures/entity/carrion_bolt.png");
    }
    @Override public void render(CarrionBolt a,float yaw,float partial,PoseStack p,MultiBufferSource buffers,int light) {
        p.pushPose();
        p.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial,a.yRotO,a.getYRot())-90));
        p.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partial,a.xRotO,a.getXRot())));
        p.mulPose(Axis.XP.rotationDegrees(45));
        p.scale(.82F,.82F,.82F);
        p.translate(-.37,0,0);
        bolt.render(p,buffers.getBuffer(RenderType.entityCutout(getTextureLocation(a))),light,OverlayTexture.NO_OVERLAY);
        p.popPose();
        super.render(a,yaw,partial,p,buffers,light);
    }
}
