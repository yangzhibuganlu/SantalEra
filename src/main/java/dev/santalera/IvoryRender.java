package dev.santalera;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.SkeletonHorse;
import static dev.santalera.Soldier.Action.*;

/** Stock joint and UV layout, original SantalEra skins, backed by the actual equipment. */
final class IvoryRender extends MobRenderer<Soldier,IvoryRender.Pose> {
    private static final ResourceLocation SKIN=SantalEra.id("textures/entity/ivory_soldier.png");
    private static final ResourceLocation HORSE=SantalEra.id("textures/entity/ivory_steed.png");
    static float ease(float f){float t=Mth.clamp(f,0,1);return t*t*(3-2*t);}
    static void rise(Soldier mob,PoseStack p,float partial){
        stagger(mob,p,partial);
        if(mob.rising())p.translate(0,(mob.isPassenger()?4.7:3.4)*(1-ease((mob.elapsed()+partial)/100)),0);
    }
    static void stagger(Soldier mob,PoseStack p,float partial){
        if(!mob.stunned() || !mob.isAlive())return;
        float t=60-mob.stunnedFor()+partial;
        float tumble=ease(t/6)*(1-ease((t-6)/10)),recover=1-ease((t-37)/22);
        float roll=17*tumble+4*recover*Mth.sin(t*.35f);
        // Feet stay above the collision floor. The entity supplies the real descent.
        p.translate(0,-.11*tumble,0);
        p.mulPose(Axis.ZP.rotationDegrees(roll));
        p.mulPose(Axis.XP.rotationDegrees(-12*tumble-5*recover));
    }
    static void flag(Soldier mob,PoseStack p,MultiBufferSource b,int light,float time,float limb,float amount,boolean horse){
        if(mob.standard()==0 || mob.isInvisible())return;
        p.pushPose();
        if(horse)p.translate(0,.28,.51);
        else p.translate(0,.26,((Ivory)mob).knight()?.23:.17);
        p.mulPose(Axis.XP.rotationDegrees(176));
        p.scale(1.24f,1.66f,1);
        Cloth.draw(mob.standard(),time,amount*Mth.sin(limb*.64f),p,b,light,true);
        p.popPose();
    }
    IvoryRender(EntityRendererProvider.Context ctx){
        super(ctx,new Pose(Pose.skeleton()),.5f);
        addLayer(new Dress(this,ctx));
        addLayer(new HumanoidArmorLayer<>(this,
            new HumanoidModel<>(ctx.bakeLayer(ModelLayers.SKELETON_INNER_ARMOR)),
            new HumanoidModel<>(ctx.bakeLayer(ModelLayers.SKELETON_OUTER_ARMOR)),ctx.getModelManager()));
        addLayer(new ItemInHandLayer<>(this,ctx.getItemInHandRenderer()));
    }
    @Override public ResourceLocation getTextureLocation(Soldier s){var i=(Ivory)s;
        return !i.gunner() && !i.knight()?SKIN:SantalEra.id("textures/entity/ivory_"+(i.knight()?"veteran":i.bow()?"scout":"powder")+".png");}
    @Override protected void scale(Soldier s,PoseStack p,float partial){rise(s,p,partial);if(s.isPassenger())p.translate(0,.75,0);}
    @Override protected void setupRotations(Soldier s,PoseStack p,float age,float yaw,float pt,float scale){
        float body=s instanceof Ivory i && i.saddleAligned() && s.getVehicle() instanceof Ivory horse
            ?Mth.rotLerp(pt,horse.yBodyRotO,horse.yBodyRot)
            :s.isPassenger()?Mth.rotLerp(pt,s.yHeadRotO,s.yHeadRot):yaw;
        super.setupRotations(s,p,age,body,pt,scale);
    }
    static final class Pose extends HumanoidModel<Soldier> {
        static ModelPart skeleton(){
            MeshDefinition mesh=HumanoidModel.createMesh(CubeDeformation.NONE,0);
            for(boolean left:new boolean[]{false,true}){
                int side=left?1:-1;
                String prefix=left?"left_":"right_";
                mesh.getRoot().addOrReplaceChild(prefix+"arm",CubeListBuilder.create().texOffs(40,16).mirror(left)
                    .addBox(-1,-2,-1,2,12,2),PartPose.offset(side*5,2,0));
                var thigh=mesh.getRoot().addOrReplaceChild(prefix+"leg",CubeListBuilder.create().texOffs(0,16).mirror(left)
                    .addBox(-1,0,-1,2,6,2),PartPose.offset(side*2,12,0));
                thigh.addOrReplaceChild("shin",CubeListBuilder.create().texOffs(0,22).mirror(left)
                    .addBox(-1,0,-1,2,6,2),PartPose.offset(0,6,0));
            }
            return LayerDefinition.create(mesh,64,32).bakeRoot();
        }
        float gearScale,bank;
        boolean reverseBlade;
        Pose(ModelPart root){super(root);}
        @Override public void translateToHand(HumanoidArm hand,PoseStack p){
            p.translate((hand==HumanoidArm.RIGHT?1:-1)/16f,0,0);
            super.translateToHand(hand,p);
            p.translate(0,.59,0);
            if(reverseBlade){
                // Reverse the edge around the local weapon axis, keeping the point out in front.
                p.mulPose(Axis.ZP.rotationDegrees(180));
                p.mulPose(Axis.YP.rotationDegrees(bank));
                p.mulPose(Axis.XP.rotationDegrees(gearScale>1?-19:-12));
            }
            p.scale(gearScale,gearScale,gearScale);
            p.translate(0,-.59,0);
        }
        @Override public void setupAnim(Soldier mob,float limb,float amount,float age,float yaw,float look){
            var s=(Ivory)mob;
            reverseBlade=s.knight() || s.getMainHandItem().is(BoneGear.DAGGER.get());
            bank=0;
            // The player's longbow already has a 1.82x third-person transform.
            // Keep the same grip and length across the draw stages and on horseback.
            gearScale=s.knight()?1.48f:s.gun()?.83f:s.bow() && !reverseBlade?.71f:1;
            float t=s.elapsed()+age-s.tickCount;
            boolean draw=s.action()==VOLLEY || s.action()==LOB;
            boolean release=s.action()==RECOIL;
            float recoil=release?1-ease(t/7):0;
            boolean shooting=draw || release || s.action()==PRIME;
            float tilt=shooting?s.aimAngle(age-s.tickCount)*(release?recoil:1):0;
            float stride=Mth.sin(limb*.6662f)*amount;
            float bob=s.isPassenger()?0:stride*stride*.48f;
            rightArmPose=draw || release && s.bow()?ArmPose.BOW_AND_ARROW:ArmPose.ITEM;
            leftArmPose=ArmPose.EMPTY;
            for(var part:new ModelPart[]{body,head,hat,rightArm,leftArm,rightLeg,leftLeg})part.resetPose();
            super.setupAnim(s,limb,amount,age,s.isPassenger()?0:yaw,shooting?-tilt*Mth.RAD_TO_DEG:look);
            if(s.bow() && !s.saddleAligned() && s.getVehicle() instanceof Ivory horse){
                float pt=age-s.tickCount;
                float turn=(Mth.rotLerp(pt,s.yHeadRotO,s.yHeadRot)-Mth.rotLerp(pt,horse.yBodyRotO,horse.yBodyRot))*Mth.DEG_TO_RAD;
                rightLeg.yRot+=turn;leftLeg.yRot+=turn;
            }
            float kneel=s.isPassenger()?0:s.crouchAmount(age-s.tickCount);
            float drop=5.2f*kneel+bob*(1-kneel);
            for(var part:new ModelPart[]{body,head,hat,rightArm,leftArm,rightLeg,leftLeg})part.y+=drop;
            rightLeg.xRot=Mth.lerp(kneel,rightLeg.xRot,.18f);
            leftLeg.xRot=Mth.lerp(kneel,leftLeg.xRot,-1.45f);
            rightLeg.getChild("shin").xRot=1.42f*kneel;
            leftLeg.getChild("shin").xRot=1.45f*kneel;
            if(!shooting && !s.slicing() && !s.isPassenger()){
                head.xRot+=.04f*stride;
                body.yRot+=.085f*stride;
            }
            if(s.knight()){
                float wind=s.slicing()?ease(t/8):0,cut=s.slicing()?ease((t-9)/6):0;
                float recover=1-ease((t-15)/4);
                float arc=(wind-2*cut)*recover;
                float lift=wind*recover,diagonal=s.diagonal()?.39f:0;
                bank=lift*(s.diagonal()?54:79);
                float sweep=arc*(s.isPassenger()?.86f:1.04f);
                float pitch=-1.03f-.37f*lift-diagonal*arc+.10f*stride*(1-lift);
                body.yRot=sweep*.67f;
                float span=5.15f*Mth.cos(body.yRot);
                rightArm.x=-span;leftArm.x=span;
                rightArm.z=5.15f*Mth.sin(body.yRot);leftArm.z=-rightArm.z;
                rightArm.setRotation(pitch,-.32f+sweep,.03f+.23f*lift);
                leftArm.setRotation(pitch-.29f,.31f+sweep,-.03f-.18f*lift);
            }else if(s.gun() && s.slicing()){
                float blow=ease(t/5)-1.55f*ease((t-5)/3)+.55f*ease((t-8)/6);
                rightArm.setRotation(-1.22f-.74f*blow,-.28f,.18f);
                leftArm.setRotation(-1.46f-.66f*blow,.58f,-.17f);
                body.yRot=.39f*blow;
            }else if(s.gun()){
                if(s.action()==PRIME)t*=80f/s.loadTicks();
                // Turn the barrel up, pour, press the ramrod, then shoulder the stock.
                boolean priming=s.action()==PRIME;
                float load=priming?ease(t/12)*(1-ease((t-53)/14)):0;
                float aim=priming?ease((t-55)/17):.64f+.36f*recoil;
                float pour=ease((t-10)/9)*(1-ease((t-23)/7));
                float ram=ease((t-29)/7)-ease((t-36)/6)+ease((t-42)/6)-ease((t-48)/6);
                float lift=-.96f-1.38f*load-(.64f+tilt)*aim-recoil*.19f+.16f*stride;
                rightArm.setRotation(lift,-.22f-.24f*load,load*.18f);
                leftArm.setRotation(lift-.18f+load*(.65f-.82f*pour-.74f*ram),.68f+.24f*load,-.09f);
                // Keep the player item transform. Lower the whole arm to carry the stock
                // beside the ribs and leave the muzzle pointing ahead of the feet.
                float carry=1-ease(s.armsUp(age-s.tickCount));
                if(carry>0){
                    rightArm.xRot=Mth.lerp(carry,rightArm.xRot,-.42f+.075f*stride);
                    rightArm.yRot*=1-carry;
                    rightArm.zRot=Mth.lerp(carry,rightArm.zRot,.085f);
                    leftArm.xRot=Mth.lerp(carry,leftArm.xRot,-.09f-.54f*stride);
                    leftArm.yRot*=1-carry;leftArm.zRot*=1-carry;
                }
                head.xRot+=.27f*load;
                head.yRot-=.26f*load;
            }else if(s.bow() && (draw || release)){
                float pull=draw?ease(t/s.loadTicks()):recoil;
                float hold=draw?ease(t/7):recoil;
                rightArm.xRot=Mth.lerp(hold,-.45f,rightArm.xRot);
                leftArm.xRot*=hold;leftArm.yRot*=hold;rightArm.yRot*=hold;
                leftArm.yRot+=.46f*pull;
                leftArm.xRot+=.13f*(1-pull)*hold;
                rightArm.xRot+=.24f*(1-pull)*hold;
            }else if(s.slicing()){
                float wind=ease(t/5),cut=ease((t-5)/3),recover=1-ease((t-8)/6);
                rightArm.xRot=Mth.lerp(recover,rightArm.xRot,-.55f-1.94f*wind+2.12f*cut);
                rightArm.yRot=(.36f*wind-.85f*cut)*recover;
                body.yRot=(.29f*wind-.56f*cut)*recover;
                leftArm.xRot-=.44f*wind*recover;
            }
            if((s.gun() || s.knight()) && s.action()==Soldier.Action.IDLE){
                float breath=Mth.sin(age*.097f)*(1-Math.min(1,amount));
                head.xRot+=.032f*breath;
                rightArm.xRot+=.052f*breath;leftArm.xRot+=.052f*breath;
                body.zRot+=.015f*breath;
            }
            if(s.rising()){
                float f=1-ease((t-55)/45);
                rightArm.xRot=Mth.lerp(f,rightArm.xRot,-2.4F+.48F*Mth.sin(t*.13F));
                leftArm.xRot=Mth.lerp(f,leftArm.xRot,-2.4F-.48F*Mth.sin(t*.13F));
            }
        }
    }
    static final class Dress extends RenderLayer<Soldier,Pose> {
        private final HumanoidModel<Soldier> cloth;
        Dress(IvoryRender parent,EntityRendererProvider.Context ctx){
            super(parent);
            cloth=new HumanoidModel<>(net.minecraft.client.model.geom.builders.LayerDefinition.create(
                HumanoidModel.createMesh(new net.minecraft.client.model.geom.builders.CubeDeformation(.19f),0),64,32).bakeRoot());
        }
        void piece(HumanoidModel<Soldier> layer,String name,PoseStack p,MultiBufferSource b,int light,Soldier s){
            getParentModel().copyPropertiesTo(layer);
            layer.hat.visible=false;
            layer.leftArm.visible=!name.equals("rag");
            layer.renderToBuffer(p,b.getBuffer(RenderType.armorCutoutNoCull(SantalEra.id("textures/entity/ivory_"+name+".png"))),
                light,LivingEntityRenderer.getOverlayCoords(s,0));
        }
        @Override public void render(PoseStack p,MultiBufferSource b,int light,Soldier mob,float limb,float amount,
                    float partial,float time,float yaw,float pitch){
            var s=(Ivory)mob;
            if(s.isInvisible())return;
            if(!s.knight())piece(cloth,s.gunner()?(s.gun()?"gunner":"archer"):"rag",p,b,light,s);
            p.pushPose();
            getParentModel().body.translateAndRotate(p);
            if(s.bow() && !s.getMainHandItem().is(BoneGear.DAGGER.get())){
                p.pushPose();
                p.translate(.29,.75,.11);
                p.mulPose(Axis.YP.rotationDegrees(90));
                p.mulPose(Axis.ZP.rotationDegrees(-112));
                p.scale(.62f,.62f,.62f);
                net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(
                    BoneGear.DAGGER.get().getDefaultInstance(),net.minecraft.world.item.ItemDisplayContext.FIXED,
                    light,OverlayTexture.NO_OVERLAY,p,b,s.level(),s.getId());
                p.popPose();
            }
            flag(s,p,b,light,time,limb,amount,false);
            p.popPose();
        }
    }

    static final class Horse extends MobRenderer<Soldier,SteedPose> {
        Horse(EntityRendererProvider.Context ctx){
            super(ctx,new SteedPose(ctx),.73f);
            addLayer(new RenderLayer<Soldier,SteedPose>(this){
                @Override public void render(PoseStack p,MultiBufferSource b,int light,Soldier mob,float limb,float amount,
                        float partial,float time,float yaw,float pitch){
                    flag(mob,p,b,light,time,limb,amount,true);
                }
            });
        }
        @Override protected void scale(Soldier s,PoseStack p,float partial){rise(s,p,partial);}
        @Override public ResourceLocation getTextureLocation(Soldier s){return HORSE;}
    }
    static final class SteedPose extends EntityModel<Soldier> {
        final HorseModel<SkeletonHorse> mesh;
        final ModelPart root;
        // Pose adapter for HorseModel, never added to the level or exposed to gameplay.
        java.lang.ref.WeakReference<SkeletonHorse> proxy=new java.lang.ref.WeakReference<>(null);
        SteedPose(EntityRendererProvider.Context ctx){
            root=ctx.bakeLayer(ModelLayers.SKELETON_HORSE);
            mesh=new HorseModel<>(root);
        }
        @Override public void setupAnim(Soldier s,float limb,float amount,float age,float yaw,float pitch){
            SkeletonHorse visual=proxy.get();
            if(visual==null || visual.level()!=s.level()){
                visual=new SkeletonHorse(EntityType.SKELETON_HORSE,s.level());
                proxy=new java.lang.ref.WeakReference<>(visual);
            }
            visual.tickCount=s.tickCount;
            visual.yHeadRot=visual.yHeadRotO=yaw;
            visual.yBodyRot=visual.yBodyRotO=0;
            visual.xRotO=s.action()==CHARGE?27:s.action()==RETREAT?-12:pitch;
            visual.setXRot(visual.xRotO);
            amount=((Ivory)s).stride(age-s.tickCount);
            mesh.young=false;
            mesh.prepareMobModel(visual,limb,amount,age-s.tickCount);
            mesh.setupAnim(visual,limb,amount,age,yaw,pitch);
            float idle=1-Math.min(1,amount);
            root.getChild("head_parts").xRot+=idle*.065f*Mth.sin(age*.088f);
            root.getChild("head_parts").yRot+=idle*.075f*Mth.sin(age*.052f);
            root.getChild("body").getChild("saddle").visible=true;
            root.getChild("head_parts").getChild("head_saddle").visible=true;
            root.getChild("head_parts").getChild("mouth_saddle_wrap").visible=true;
        }
        @Override public void renderToBuffer(PoseStack p, VertexConsumer out,int l,int o,int color){
            mesh.renderToBuffer(p,out,l,o,color);
        }
    }
}
