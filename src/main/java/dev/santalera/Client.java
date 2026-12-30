package dev.santalera;

import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import static dev.santalera.Soldier.Action.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CrossbowItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import static dev.santalera.SantalEra.*;

@EventBusSubscriber(modid=ID, value=Dist.CLIENT)
public final class Client {
    @SubscribeEvent public static void hideMannequinLabel(net.neoforged.neoforge.client.event.RenderNameTagEvent event){
        if(event.getEntity() instanceof FolioItems.Mannequin)
            event.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
    }
    @SubscribeEvent public static void clothItems(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event){
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions(){
            private net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer flags;
            @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer(){
                if(flags==null){
                    var mc=net.minecraft.client.Minecraft.getInstance();
                    flags=new net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(),mc.getEntityModels()){
                        @Override public void renderByItem(net.minecraft.world.item.ItemStack stack,ItemDisplayContext context,PoseStack p,
                                MultiBufferSource buffers,int light,int overlay){
                            for(int i=0;i<FLAGS.size();i++)if(stack.is(FLAGS.get(i).get())){
                                float age=mc.level==null?0:mc.level.getGameTime()%6000+mc.getTimer().getGameTimeDeltaPartialTick(false);
                                p.pushPose();
                                p.translate(.5,0,.5);p.scale(1.18F,1,1);
                                Cloth.draw(i+1,age,0,p,buffers,light);
                                p.popPose();return;
                            }
                        }
                    };
                }
                return flags;
            }
        }, FLAGS.stream().map(java.util.function.Supplier::get).toArray(net.minecraft.world.item.Item[]::new));
    }
    @SubscribeEvent public static void flags(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(Standard.TYPE.get(),ctx->new Cloth());
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            Tools.open=StaffScreen::show;
            ItemProperties.register(BoneGear.LONGBOW.get(),id("draw"),(s,l,m,i)->progress(s,m,BoneRules.DRAW));
            ItemProperties.register(BoneGear.GUN.get(),id("ram"),(s,l,m,i)->progress(s,m,BoneRules.LOAD));
            ItemProperties.register(BoneGear.GUN.get(),id("primed"),(s,l,m,i)->(m instanceof Ivory u && u.gun() && u.action()==PRIME && u.elapsed()>=u.loadTicks()-19 || Matchlock.primed(s))?1:0);
            ItemProperties.register(BoneGear.GUN.get(),id("flash"),(s,l,m,i)->kick(m,0)>.78F?1:0);
            NeoForge.EVENT_BUS.addListener(Client::musket);
            NeoForge.EVENT_BUS.addListener(Client::loadGauge);
            Horn.open=()->net.minecraft.client.Minecraft.getInstance().setScreen(new MusterScreen());
            ItemProperties.register(BOW.get(),id("loaded"),(s,l,m,i) -> CrossbowItem.isCharged(s) ? 1 : 0);
            ItemProperties.register(BOW.get(),id("pull"),(s,l,m,i) -> m!=null && m.getUseItem()==s ?
                (float)m.getTicksUsingItem()/Arms.RustBow.ticks(s,m) : 0);
            ItemProperties.register(SHIELD.get(),id("blocking"),(s,l,m,i)->m!=null && m.isUsingItem() && m.getItemInHand(m.getUsedItemHand())==s?1:0);
            ItemProperties.register(WALL.get(),id("braced"),(s,l,m,i) ->
                m instanceof net.minecraft.world.entity.player.Player p && Arms.planted(p) ? 1 : 0);
            ItemProperties.register(SHIELD.get(),id("grip"),(s,l,m,i)->
                m instanceof net.minecraft.world.entity.player.Player && (m.getMainHandItem()==s || m.getOffhandItem()==s)?1:0);
            NeoForge.EVENT_BUS.addListener(Client::shieldHand);
            NeoForge.EVENT_BUS.addListener(Client::input);
            NeoForge.EVENT_BUS.addListener(Client::brace);
            NeoForge.EVENT_BUS.addListener(Client::tooltip);
        });
    }
    private static void loadGauge(net.neoforged.neoforge.client.event.RenderGuiEvent.Post event){
        var mc=net.minecraft.client.Minecraft.getInstance();
        var player=mc.player;
        if(player==null || mc.options.hideGui || mc.screen!=null || !player.isUsingItem()
            || !player.getUseItem().is(BoneGear.GUN.get()))return;
        var g=event.getGuiGraphics();
        int x=g.guiWidth()/2-27,y=g.guiHeight()/2+17;
        float load=progress(player.getUseItem(),player,BoneRules.LOAD);
        g.fill(x-2,y-2,x+56,y+5,0xcd201a22);
        g.fill(x,y,x+54,y+3,0xff605056);
        g.fill(x,y,x+(int)(54*load),y+3,load>=1?0xffffedb3:0xffd3a260);
        for(int k=1;k<6;k++)g.fill(x+9*k,y,x+9*k+1,y+3,0x99000000);
        if(load>=1)g.drawCenteredString(mc.font,"松开完成装填",x+27,y+7,0xfff6deae);
    }
    private static float progress(net.minecraft.world.item.ItemStack s,net.minecraft.world.entity.LivingEntity m,int ticks){
        if(m instanceof Ivory i){
            if(i.bow() && (i.action()==LOB || i.action()==VOLLEY))return Math.min(1,(i.elapsed()+1)/(float)i.loadTicks());
            if(i.gun() && i.action()==PRIME)return i.elapsed()/(float)i.loadTicks();
            return 0;
        }
        if(m==null || !m.isUsingItem() || m.getItemInHand(m.getUsedItemHand())!=s)return 0;
        return Mth.clamp((float)m.getTicksUsingItem()/ticks,0,1);
    }
    private static float kick(net.minecraft.world.entity.LivingEntity m,float partial){
        if(m instanceof Ivory u && u.gun() && u.action()==RECOIL && u.elapsed()<3)return 1;
        return m instanceof net.minecraft.world.entity.player.Player p?p.getCooldowns().getCooldownPercent(BoneGear.GUN.get(),partial):0;
    }
    public static float bowTime(net.minecraft.world.item.ItemStack stack,float vanilla){
        return stack.is(BoneGear.LONGBOW.get())?BoneRules.DRAW:vanilla;
    }
    public static int chargeTime(net.minecraft.world.entity.LivingEntity user,int vanilla){
        return user.getUseItem().is(BoneGear.GUN.get())?BoneRules.LOAD:vanilla;
    }
    private static void musket(RenderHandEvent e){
        if(!e.getItemStack().is(BoneGear.GUN.get()))return;
        var mc=net.minecraft.client.Minecraft.getInstance();
        var pl=mc.player;
        if(pl==null || pl.isSpectator())return;
        var stack=pl.getItemInHand(e.getHand());
        if(!stack.is(BoneGear.GUN.get()))return;
        boolean right=(pl.getMainArm()==HumanoidArm.RIGHT)==(e.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND);
        int side=right?1:-1;
        float load=progress(stack,pl,BoneRules.LOAD),lift=Mth.sin(load*Mth.PI);
        float ram=Mth.sin(load*Mth.PI*4)*lift;
        float recoil=kick(pl,e.getPartialTick());
        float ready=Matchlock.primed(stack)?1:recoil;
        var p=e.getPoseStack();
        e.setCanceled(true);
        p.pushPose();
        p.translate(side*(.53-.10*ready-.13*lift),-.39+.07*ready+.07*ram+.1*recoil-.4*e.getEquipProgress()*(1-recoil),-1.12+.18*recoil);
        p.mulPose(Axis.XP.rotationDegrees(9+26*lift+10*ram+19*recoil));
        p.mulPose(Axis.YP.rotationDegrees(90+side*(23+28*lift-6*ready)));
        p.mulPose(Axis.ZP.rotationDegrees(-45));
        p.scale(1.04F,1.04F,1.50F);
        mc.getItemRenderer().renderStatic(pl,stack,ItemDisplayContext.NONE,!right,p,e.getMultiBufferSource(),
            pl.level(),e.getPackedLight(),OverlayTexture.NO_OVERLAY,0);
        p.popPose();
    }
    // The item origin is the middle of the handle. Both arm and panel share this pivot.
    private static void shieldHand(RenderHandEvent e){
        if(!e.getItemStack().is(SHIELD.get()))return;
        var mc=net.minecraft.client.Minecraft.getInstance();
        var player=mc.player;
        if(player==null || player.isSpectator() || !player.getItemInHand(e.getHand()).is(SHIELD.get()))return;
        boolean right=(player.getMainArm()==HumanoidArm.RIGHT)==(e.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND);
        int side=right?1:-1;
        // Damage sync may replace a held stack while the same hand continues blocking.
        float t=player.isUsingItem() && player.getUsedItemHand()==e.getHand()
            ?ease((player.getTicksUsingItem()+e.getPartialTick())/4):0;
        var p=e.getPoseStack();
        var buf=e.getMultiBufferSource();
        int light=e.getPackedLight();
        e.setCanceled(true);
        p.pushPose();
        // Match the vanilla first-person framing. The palm and grip sit below the
        // viewport. Keep the third-person grip, mob and inventory transforms separate.
        p.translate(side*(.78-.43*t),-.92+.26*t-e.getEquipProgress()*.6*(1-t)+.045*Mth.sin(e.getSwingProgress()*Mth.PI),-1.12);
        p.mulPose(Axis.ZP.rotationDegrees(side*(-5+10*t)));
        p.mulPose(Axis.YP.rotationDegrees(side*(10-7*t)));
        p.scale(1.42F,1.26F,1.5F);
        mc.getItemRenderer().renderStatic(null,player.getItemInHand(e.getHand()),ItemDisplayContext.NONE,false,p,buf,player.level(),light,OverlayTexture.NO_OVERLAY,0);
        p.popPose();
    }
    private static void tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        var stack=event.getItemStack();
        if(stack.getItem() instanceof net.minecraft.world.item.ArmorItem a && a.getMaterial()==BoneGear.BONE)
            event.getToolTip().add(net.minecraft.network.chat.Component.literal("拉弓和装填速度 +25% · 四件加倍").withStyle(net.minecraft.ChatFormatting.GOLD));
        if(stack.is(BoneGear.ESSENCE.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("铁砧或砂轮 · 仅修复白骨装备，每枚 300 耐久").withStyle(net.minecraft.ChatFormatting.GOLD));
        if(stack.is(BoneGear.GUN.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal(Matchlock.primed(stack)?"已装填 · 右键开火":"按住右键装填碎骨弹，蓄满松开 · 散布大").withStyle(net.minecraft.ChatFormatting.GOLD));
        if(stack.is(BoneGear.LONGBOW.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("蓄满直伤 12 · 远射、抛射不衰减").withStyle(net.minecraft.ChatFormatting.GOLD));
        if(stack.is(BoneGear.SWORD.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("碎骨 · 防具或盾牌耐久损耗 ×5").withStyle(net.minecraft.ChatFormatting.GOLD));
        if(stack.getItem() instanceof net.minecraft.world.item.ArmorItem armor && armor.getMaterial()==Kit.METAL)
            event.getToolTip().add(net.minecraft.network.chat.Component.literal("中毒抗性 +25% · 四件免疫中毒伤害").withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
        if(stack.is(SABER.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("斩杀  "+Relics.kills(stack)+" / 100").withStyle(net.minecraft.ChatFormatting.GOLD));
        if(stack.is(ESSENCE.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("铁砧或砂轮 · 每枚修复 300 点僵尸装备耐久").withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
        if(stack.is(CALL.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("右键选择军团 · 需要开阔地").withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
        if(stack.is(AXE.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("砍击附加中毒 I · 3 秒").withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
        if(stack.is(CLEAVER.get()))event.getToolTip().add(net.minecraft.network.chat.Component.literal("满蓄横扫 5 点 · 可破盾").withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
        if (stack.is(WALL.get()) || stack.is(BOW.get()) || stack.is(ARROW.get())) {
            event.getToolTip().add(net.minecraft.network.chat.Component.translatable(stack.getDescriptionId()+".hint")
                .withStyle(net.minecraft.ChatFormatting.DARK_GREEN));
            if (!stack.is(ARROW.get())) event.getToolTip().add(net.minecraft.network.chat.Component
                .translatable(stack.getDescriptionId()+".detail").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
    private static void brace(RenderPlayerEvent.Pre e) {
        if (!Arms.planted(e.getEntity())) return;
        var model=e.getRenderer().getModel();
        if(e.getEntity().getMainArm()==HumanoidArm.RIGHT) model.rightArmPose=HumanoidModel.ArmPose.BLOCK;
        else model.leftArmPose=HumanoidModel.ArmPose.BLOCK;
    }
    private static void input(MovementInputUpdateEvent e) {
        var in = e.getInput();
        if (in.shiftKeyDown && e.getEntity().getMainHandItem().is(WALL.get())
            && !e.getEntity().getCooldowns().isOnCooldown(WALL.get()) && !e.getEntity().isPassenger()
            && !e.getEntity().isSpectator()) {
            in.leftImpulse = in.forwardImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = false;
        }
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for (var t:java.util.List.of(SHOOTER,GUARD,HUSK,HEAVY,AXEMAN)) e.registerEntityRenderer(t.get(), Render::new);
        for(var t:HOST)if(t!=STEED)e.registerEntityRenderer(t.get(),IvoryRender::new);
        e.registerEntityRenderer(STEED.get(),IvoryRender.Horse::new);
        e.registerEntityRenderer(BRUTE.get(),ctx->new Render(ctx,true));
        e.registerEntityRenderer(BOLT.get(),BoltRenderer::new);
        e.registerEntityRenderer(BoneGear.SHOT.get(),ctx->new ThrownItemRenderer<>(ctx,.48F,true));
    }
    static final class Render extends MobRenderer<Soldier,Pose> {
        Render(EntityRendererProvider.Context ctx) {
            this(ctx,false);
        }
        Render(EntityRendererProvider.Context ctx,boolean large){
            super(ctx,new Pose(large),large?.95F:.5F);
            addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
                new HumanoidModel<Soldier>(ctx.bakeLayer(net.minecraft.client.model.geom.ModelLayers.ZOMBIE_INNER_ARMOR)),
                new HumanoidModel<Soldier>(ctx.bakeLayer(net.minecraft.client.model.geom.ModelLayers.ZOMBIE_OUTER_ARMOR)),ctx.getModelManager()));
            addLayer(new Gear(this,ctx.getItemRenderer()));
        }
        @Override protected float getFlipDegrees(Soldier s){return s.brute()?0:super.getFlipDegrees(s);}
        @Override protected void scale(Soldier s,PoseStack p,float partial) {
            IvoryRender.stagger(s,p,partial);
            if(s.rising()){
                float t=(s.elapsed()+partial)/100;
                float depth=s.brute()?3.35F:s.isPassenger()?5.05F:s.getBbHeight()+.15F;
                if(s.standard()>0)depth+=1.45F*(1-ease(t/.6F));
                p.translate(0,depth*(1-.32F*ease(t/.33F)-.4F*ease((t-.27F)/.45F)-.28F*ease((t-.69F)/.31F)),0);
            }
            float swell=0;
            if(s.brute() && s.deathTime>0){
                float f=(s.deathTime+partial)/100;
                swell=.16F*f+(.05F+.13F*f)*(.5F-.5F*Mth.cos(f*(19+f*16)));
                p.translate(0,.04F*ease(f*4),0);
            }
            float width=s.brute()?1.8F+swell:1;
            p.scale(width,s.getType().getHeight()/1.95F+swell*.55F,width);
        }
        @Override public ResourceLocation getTextureLocation(Soldier s) {
            String kit = s.brute()?"abomination":s.axeman()?"axeman":s.heavy()?"bulwark":s.guard()?"shield_bearer":s.gunner()?"crossbowman":"remnant";
            return id("textures/entity/"+kit+".png");
        }
    }
    private static float ease(float t) {
        t=Mth.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    private static ModelPart skeleton(boolean large) {
        MeshDefinition mesh=HumanoidModel.createMesh(CubeDeformation.NONE,0);
        for(boolean left:new boolean[]{false,true}) {
            var thigh=mesh.getRoot().addOrReplaceChild(left?"left_leg":"right_leg",
                CubeListBuilder.create().texOffs(0,16).mirror(left).addBox(-2,0,-2,4,6,4),
                PartPose.offset(left?1.9F:-1.9F,12,0));
            thigh.addOrReplaceChild("shin",CubeListBuilder.create().texOffs(0,22).mirror(left)
                .addBox(-2,0,-2,4,6,4),PartPose.offset(0,6,0));
        }
        if(large){
            var root=mesh.getRoot();
            var torso=root.getChild("body");
            torso.addOrReplaceChild("gut",CubeListBuilder.create().texOffs(16,16)
                .addBox(-4,2,-2,8,10,4,new CubeDeformation(1.4F)),PartPose.offset(0,.5F,0));
            var head=root.getChild("head");
            head.addOrReplaceChild("tusks",CubeListBuilder.create().texOffs(0,56)
                .addBox(-3,-3,-4.5F,1,3,1).addBox(2,-4,-4.5F,1,4,1),PartPose.ZERO);
            torso.addOrReplaceChild("ribs",CubeListBuilder.create().texOffs(0,56)
                .addBox(-4,5,-3.8F,3,1,1).addBox(-4,7,-3.8F,3,1,1).addBox(1,5,-3.8F,3,1,1)
                .addBox(1,7,-3.8F,3,1,1),PartPose.ZERO);
            // The floor aligns to the server passenger attachment, with low wicker rails.
            var frame=root.addOrReplaceChild("basket",CubeListBuilder.create().texOffs(0,32)
                .addBox(-4,0,1,8,1,8).texOffs(0,32).addBox(-4,-4,8,8,4,1)
                .addBox(-4,-4,1,1,4,7).addBox(3,-4,1,1,4,7)
                .texOffs(0,44).addBox(-4,-5,8,8,1,1).addBox(-4,-5,1,1,1,7).addBox(3,-5,1,1,1,7)
                ,PartPose.offset(0,-3,0));
            for(int side:new int[]{-1,1})frame.addOrReplaceChild("brace"+side,CubeListBuilder.create().texOffs(0,32)
                .addBox(-.8F,0,-.8F,1.6F,8,1.6F),PartPose.offset(side*3,.5F,3));
            for(boolean left:new boolean[]{false,true}){
                var arm=root.getChild(left?"left_arm":"right_arm");
                arm.addOrReplaceChild("patch",CubeListBuilder.create().texOffs(40,16)
                    .addBox(left?-1:-3,-2,-2,4,10,4,new CubeDeformation(.85F)),PartPose.ZERO);
            }
        }
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }
    static final class Pose extends ZombieModel<Soldier> {
        float kneel,draw,bash,load,recoil,aim;
        final ModelPart basket;
        Pose(boolean large) { this(skeleton(large),large); }
        Pose(ModelPart root,boolean large){super(root);basket=large?root.getChild("basket"):null;}
        @Override public Iterable<ModelPart> bodyParts(){
            if(basket==null)return super.bodyParts();
            return java.util.List.of(body,rightArm,leftArm,rightLeg,leftLeg,hat,basket);
        }
        @Override public void setupAnim(Soldier s,float stride,float speed,float age,float yaw,float pitch) {
            super.setupAnim(s,stride,speed,age,yaw,pitch);
            float t=s.elapsed()+Mth.clamp(age-s.tickCount,0,1);
            var action=s.action();
            float rise=action==DRAW?ease(t/11):action==STOW?1-ease((t-4)/9):action==IDLE?0:1;
            if(action==RISE || action==CHOP)rise=0;
            kneel=s.heavy() && s.hasShield() && !s.isPassenger()?rise:0;
            draw=s.heavy()?(action==DRAW?ease((t-4)/12):action==STOW?1-ease(t/10):rise):1;
            if(s.heavy() && !s.hasShield()){
                draw=action==DRAW?ease((t-5)/11):action==STOW?1-ease(t/8):
                    action==READY || action==RECOIL || action==LOAD?1:0;
            }
            bash=action==BASH?(0.8F+0.2F*ease(t/1.4F))*(1-ease((t-2)/10)):0;
            recoil=action==RECOIL?1-ease(t/6):0;
            load=action==LOAD?Mth.sin((float)Math.PI*ease(t/s.loadTicks())):0;
            aim=action==READY || action==RECOIL ? 1 : action==LOAD?ease((t-s.loadTicks()+10)/10):0;
            float drop=5.2F*kneel;
            float sway=Mth.sin(age*.114F)*.028F;
            body.y=drop;
            head.y=drop;
            body.z=-3* bash;
            body.xRot=.15F+.16F*load+.29F*bash+sway;
            head.z=-1.7F-5.8F*bash-.8F*load;
            head.xRot+=.22F*load-.11F*recoil;
            rightArm.y=leftArm.y=drop+2;
            rightArm.z=leftArm.z=-1.2F-5*bash;
            rightLeg.y=leftLeg.y=12+drop;
            rightLeg.xRot=Mth.lerp(kneel,rightLeg.xRot,.18F);
            leftLeg.xRot=Mth.lerp(kneel,leftLeg.xRot,-1.45F);
            rightLeg.getChild("shin").xRot=1.42F*kneel;
            leftLeg.getChild("shin").xRot=1.45F*kneel;
            if (s.guard()) {
                rightArm.xRot=leftArm.xRot=-1.08F-.47F*bash+sway+.41F*s.stagger(age-s.tickCount);
                rightArm.yRot=-.41F;
                leftArm.yRot=.41F;
                rightArm.zRot=leftArm.zRot=0;
                rightLeg.xRot-=.42F*bash;
                leftLeg.xRot+=.4F*bash;
                head.y+=1.2F*bash;
            } else if(s.gunner()) {
                float reach=action==DRAW?Mth.sin((float)Math.PI*ease(t/16)):action==STOW?Mth.sin((float)Math.PI*ease(t/13)):0;
                rightArm.xRot=Mth.lerp(draw,-.27F+sway,-1.12F-.43F*aim+.28F*load-.22F*recoil)-2.45F*reach;
                rightArm.yRot=-.16F*draw+.25F*reach;
                rightArm.zRot=.42F*reach+.07F;
                if(s.heavy()) {
                    leftArm.xRot=s.hasShield()?-.78F-.29F*kneel+.2F*load:-.45F-.75F*draw+.3F*load;
                    leftArm.xRot+=.30F*s.stagger(age-s.tickCount);
                    leftArm.yRot=.06F;
                    leftArm.zRot=0;
                } else {
                    leftArm.xRot=-1.03F-.39F*aim+.41F*load-.15F*recoil;
                    leftArm.yRot=.61F+.32F*load;
                    leftArm.zRot=-.05F;
                }
            } else {
                head.z-=.55F;
                body.xRot+=.09F;
                rightArm.xRot+=.16F*Mth.sin(stride*.64F)+.18F;
                leftArm.xRot-=.09F*Mth.sin(stride*.64F);
                head.zRot=.07F*Mth.sin(age*.15F);
            }
            if(s.brute() || s.axeman() || s.getMainHandItem().is(SABER.get())){
                float end=s.strikeTime();
                float wind=s.slicing()?ease(t/(end-4)):0;
                float chop=s.slicing()?ease((t-end+4)/4):0;
                float relax=s.slicing()?ease((t-end)/(s.brute()?19:9)):0;
                float strike=(wind-chop)*(1-relax);
                float fall=chop*(1-relax);
                float hunch=s.brute()?.26F:.08F;
                body.xRot+=hunch-.28F*strike+.43F*fall;
                head.z-=hunch*7+3*fall;
                head.xRot+=.26F*fall-.16F*strike;
                rightArm.xRot=-.51F-strike*1.99F-(s.heavy()?.91F:.61F)*fall+sway;
                rightArm.yRot=-.05F+.4F*strike-(s.brute()?.85F:.37F)*fall;
                rightArm.zRot=.15F-.42F*strike;
                rightArm.z-=2.4F*fall;
                leftArm.xRot=-.81F-.43F*strike+.23F*fall;
                leftArm.yRot=.16F;
                leftArm.zRot=-.16F;
                if(s.swapping()){
                    float reach=1-ease(t/s.swapTicks());
                    rightArm.xRot+=.55F*reach;
                    rightArm.yRot-=.4F*reach;
                }
                if(s.brute()){
                    head.y+=1.1F;
                    rightArm.x=-6;leftArm.x=6;
                    rightLeg.x=-2.5F;leftLeg.x=2.5F;
                    if(s.deathTime>0){
                        float f=(s.deathTime+age-s.tickCount)/100F;
                        float pulse=Mth.sin(f*(19+16*f));
                        head.xRot=.3F+.23F*pulse;
                        rightArm.xRot=leftArm.xRot=-.4F-.3F*pulse;
                        rightArm.zRot=.45F+.28F*pulse;
                        leftArm.zRot=-rightArm.zRot;
                        body.xRot=.37F+.16F*pulse;
                    }
                }
            }
            if(s.isPassenger()){
                rightLeg.xRot=-.12F;
                leftLeg.xRot=.12F;
                rightLeg.y=leftLeg.y=12;
                rightLeg.getChild("shin").xRot=leftLeg.getChild("shin").xRot=0;
            }
            if(action==RISE){
                float phase=t*.16F;
                float crawl=1-ease((t-67)/33);
                float pull=Mth.sin(phase);
                body.xRot+=.67F*crawl;
                body.y+=3*crawl;
                head.y+=3.5F*crawl;
                head.xRot+=.32F*crawl;
                head.z-=3*crawl;
                rightArm.xRot=Mth.lerp(crawl,rightArm.xRot,-1.94F+pull*.92F);
                leftArm.xRot=Mth.lerp(crawl,leftArm.xRot,-1.94F-pull*.92F);
                rightArm.zRot+=.42F*crawl; leftArm.zRot-=.42F*crawl;
                rightLeg.xRot-=.8F*crawl;leftLeg.xRot+=.42F*crawl;
            }
            // Solve from the hips. The local lower edge of the torso is always the thigh root.
            var spine=new org.joml.Quaternionf().rotationZYX(body.zRot,body.yRot,body.xRot);
            var neck=spine.transform(new org.joml.Vector3f(0,-12,0)).add(0,rightLeg.y,0);
            body.setPos(neck.x,neck.y,neck.z);
            head.setPos(neck.x,neck.y,neck.z-.55F);
            if(basket!=null)for(int side:new int[]{-1,1}){
                var rod=basket.getChild("brace"+side);
                var span=spine.transform(new org.joml.Vector3f(side*3,5,2.8F)).add(neck)
                        .sub(rod.x,basket.y+rod.y,rod.z);
                rod.xRot=(float)Math.atan2(span.z,span.y);
                rod.zRot=(float)Math.atan2(-span.x,Math.hypot(span.y,span.z));
                rod.yScale=span.length()/8;
            }
            for(var arm:java.util.List.of(leftArm,rightArm)){
                var joint=spine.transform(new org.joml.Vector3f((arm==leftArm?1:-1)*(s.brute()?6:5),2,0)).add(neck);
                arm.setPos(joint.x,joint.y,joint.z);
            }
            if(s.heavy() && s.hasShield()){
                leftArm.xRot=-.89F-.42F*kneel+.06F*load;
                leftArm.xRot+=.30F*s.stagger(age-s.tickCount);
                    leftArm.yRot=.06F;leftArm.zRot=0;
            }
            if(s.heavy() && !s.hasShield() && !s.slicing() && !s.rising()){
                // A free left hand drops when carrying the saber and supports the stock when aiming.
                leftArm.xRot=Mth.lerp(draw,-.21F+sway,-1.06F-.4F*aim+.39F*load);
                leftArm.yRot=.58F*draw;
                leftArm.zRot=-.09F;
            }
            if(action==UNSHEATHE){
                float grasp=ease(t/3), raise=ease((t-3)/7);
                rightArm.xRot=Mth.lerp(raise,Mth.lerp(grasp,s.guard()?-1.08F:-.28F,.12F),-.51F+sway)-.64F*Mth.sin(raise*Mth.PI);
                rightArm.yRot=Mth.lerp(raise,-.42F,-.05F);
                rightArm.zRot=.15F+.22F*Mth.sin(raise*Mth.PI);
                leftArm.xRot=Mth.lerp(grasp,-1.05F,s.guard()?-.81F:-.21F);
                body.yRot+=.14F*Mth.sin(raise*Mth.PI);
            }
            hat.copyFrom(head);
        }
    }
    /** All gear is anchored in model space (16 model units per block, forward is -Z). */
    static final class Gear extends RenderLayer<Soldier,Pose> {
        final ItemRenderer renderer;
        private final net.minecraft.world.item.ItemStack poisoned=new net.minecraft.world.item.ItemStack(ARROW.get());
        private final net.minecraft.world.item.ItemStack plain=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW);
        Gear(Render parent,ItemRenderer renderer) { super(parent); this.renderer=renderer; }
        private void item(Soldier s,boolean left,PoseStack p,MultiBufferSource buffers,int light) {
            renderer.renderStatic(s,left?s.getOffhandItem():s.getMainHandItem(),ItemDisplayContext.NONE,false,
                p,buffers,s.level(),light,OverlayTexture.NO_OVERLAY,s.getId());
            p.popPose();
        }
        private void accessory(Soldier s,net.minecraft.world.item.ItemStack stack,PoseStack p,MultiBufferSource buffers,int light){
            renderer.renderStatic(s,stack,ItemDisplayContext.NONE,false,p,buffers,s.level(),light,OverlayTexture.NO_OVERLAY,s.getId());
            p.popPose();
        }
        private void hand(Soldier s,Pose a,PoseStack p,MultiBufferSource b,int light) {
            p.pushPose();
            a.rightArm.translateAndRotate(p);
            // Rotate about the grip, keeping the sharpened side on the outward stroke.
            p.translate(-.055,.55,0);
            p.mulPose(Axis.XP.rotationDegrees(-18));
            p.mulPose(Axis.YP.rotationDegrees(s.brute()?106:103));
            p.translate(.48,0,0);
            if(s.heavy() || s.knife())p.mulPose(Axis.XP.rotationDegrees(180));
            p.mulPose(Axis.ZP.rotationDegrees(-45));
            p.scale(1.16F,1.16F,1.5F);
            item(s,false,p,b,light);
        }
        @Override public void render(PoseStack p,MultiBufferSource buffers,int light,Soldier s,
                float limb,float amount,float partial,float age,float yaw,float pitch) {
            if (s.isInvisible()) return;
            Pose a=getParentModel();
            if(s.standard()>0){
                p.pushPose();
                // A promoted mount carries the pole on the rear basket rail.
                if(s.brute()){
                    a.basket.translateAndRotate(p);
                    p.translate(0,.02,.59);
                    p.mulPose(Axis.XP.rotationDegrees(176));
                }else{
                    a.body.translateAndRotate(p);
                    double pad=s.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()?0:.045;
                    p.translate(0,.27,.155+pad+(s.gunner()?.055*(1-a.draw):0));
                    p.mulPose(Axis.XP.rotation(Mth.PI-a.body.xRot-.08F));
                }
                p.scale(1.36F,1.68F,1);
                Cloth.draw(s.standard(),age,amount*Mth.sin(limb*.64F),p,buffers,light,true);
                p.popPose();
            }
            if(s.brute() || s.axeman()){
                hand(s,a,p,buffers,light);
                return;
            }
            if(s.guard() || s.gunner()){
                boolean drawn=s.getMainHandItem().is(SABER.get());
                float progress=s.swapping()?ease((s.elapsed()+partial)/4):1;
                float pull=drawn?progress:1-progress;
                if(s.action()==UNSHEATHE)pull=ease((s.elapsed()+partial-3)/7);
                if(s.heavy() && !s.hasShield()){
                    if(s.action()==DRAW)pull=1-ease((s.elapsed()+partial)/5);
                    if(s.action()==STOW)pull=ease((s.elapsed()+partial-8)/5);
                }
                // Interpolate a single grip between the belt and the right palm.
                var arm=a.rightArm;
                var rot=new org.joml.Quaternionf().rotationZYX(arm.zRot,arm.yRot,arm.xRot);
                var grip=new org.joml.Vector3f(-.88F,8.8F,0).rotate(rot).add(arm.x,arm.y,arm.z);
                var torso=new org.joml.Quaternionf().rotationZYX(a.body.zRot,a.body.yRot,a.body.xRot);
                var belt=new org.joml.Vector3f(-5,10,-1).rotate(torso).add(a.body.x,a.body.y,a.body.z);
                boolean unsheathe=s.action()==UNSHEATHE;
                grip=belt.lerp(grip,unsheathe?ease((s.elapsed()+partial-3)/2):pull);
                if(unsheathe)grip.x-=1.3F*Mth.sin(Mth.PI*pull);
                var carry=torso.rotateX(-.75F).rotateY(-Mth.HALF_PI);
                var raised=rot.rotateX(-18*Mth.DEG_TO_RAD).rotateY(103*Mth.DEG_TO_RAD);
                p.pushPose();
                p.translate(grip.x/16,grip.y/16,grip.z/16);
                if(unsheathe){
                    // Take the tip down and clear of the hip, then bring it forward.
                    var down=new org.joml.Quaternionf().rotateZ(Mth.HALF_PI).rotateX(Mth.HALF_PI);
                    p.mulPose(pull<.5F?carry.slerp(down,pull*2):down.slerp(raised,2*pull-1));
                }else p.mulPose(carry.slerp(raised,pull));
                p.translate(Mth.lerp(pull,.35F,.48F),0,0);
                p.mulPose(Axis.XP.rotationDegrees(180));
                p.mulPose(Axis.ZP.rotationDegrees(-45));
                float size=Mth.lerp(pull,.82F,1.16F);
                p.scale(size,size,1.5F);
                accessory(s,SABER.get().getDefaultInstance(),p,buffers,light);
                if(s.guard() && !s.hasShield())return;
            }
            if (s.guard()) {
                p.pushPose();
                float sink=s.stagger(partial);
                p.translate(0,(8.7F-2*a.bash+3*sink)/16,(-11.5F-7.5F*a.bash+2*sink)/16);
                p.mulPose(Axis.XP.rotationDegrees(178+9*a.bash));
                p.scale(1.05F,1.19F,1.8F);
                
                item(s,false,p,buffers,light);
                return;
            }
            if (!s.gunner()) return;
            if (s.heavy() && s.hasShield()) {
                p.pushPose();
                var arm=a.leftArm;
                var palm=new org.joml.Vector3f(1,9.3F,0).rotate(new org.joml.Quaternionf()
                        .rotationZYX(arm.zRot,arm.yRot,arm.xRot)).add(arm.x,arm.y,arm.z);
                p.translate(palm.x/16,palm.y/16,(palm.z-1.95F)/16);
                p.mulPose(Axis.XP.rotationDegrees(164+16*a.kneel));
                p.mulPose(Axis.YP.rotationDegrees(-21+18*a.kneel));
                p.scale(1.05F,1.5F,1.6F);
                item(s,true,p,buffers,light);
            }
            p.pushPose();
            boolean blade=s.getMainHandItem().is(SABER.get());
            float draw=blade?0:a.draw;
            if(s.swapping() && !s.heavy()){
                float phase=ease((s.elapsed()+partial)/4);
                draw=blade?1-phase:phase;
            }
            float arc=Mth.sin((float)Math.PI*draw);
            float lift=6.2F+4.6F*a.kneel-4.4F*a.aim+2.2F*a.load-1.2F*a.recoil;
            float x=s.heavy() && s.hasShield()?-5.4F:-2.2F;
            // Follow the torso in its local frame until the stock is drawn around the right shoulder.
            var torso=a.body;
            var back=new org.joml.Quaternionf().rotationZYX(torso.zRot,torso.yRot,torso.xRot);
            float padding=s.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()?0:.72F;
            var mount=back.transform(new org.joml.Vector3f(-1,6,2.70F+padding)).add(torso.x,torso.y,torso.z);
            p.translate((Mth.lerp(draw,mount.x,x)-9*arc)/16,(Mth.lerp(draw,mount.y,lift)-7*arc)/16,
                (Mth.lerp(draw,mount.z,-13.5F+2*a.recoil+1.8F*a.load)+4*arc)/16);
            var held=new org.joml.Quaternionf().rotateY(-Mth.clamp(yaw,-12,12)*a.aim*Mth.DEG_TO_RAD)
                .rotateX((270+pitch*a.aim-15*(1-a.aim)+8*a.recoil)*Mth.DEG_TO_RAD).rotateZ(45*Mth.DEG_TO_RAD);
            p.mulPose(back.rotateX(Mth.PI).rotateZ(10*Mth.DEG_TO_RAD).slerp(held,draw).rotateY(arc*.6F));
            p.scale(.87F,.87F,1.35F);
            if (s.action()==LOAD && s.elapsed()>=10 && s.elapsed()<s.loadTicks()) {
                // Slide the actual bolt onto the rail; the loaded item model takes over on the last tick.
                float progress=ease((s.elapsed()+partial-10)/(s.loadTicks()-13));
                p.pushPose();
                p.translate(-.29F*(1-progress),-.29F*(1-progress),-.06F-.14F*(1-progress));
                p.mulPose(Axis.ZP.rotationDegrees(23*(1-progress)));
                p.scale(.22F+.44F*progress,.22F+.44F*progress,.55F);
                renderer.renderStatic(s,s.heavy()?plain:poisoned,ItemDisplayContext.NONE,false,
                    p,buffers,s.level(),light,OverlayTexture.NO_OVERLAY,s.getId());
                p.popPose();
            }
            if(blade)accessory(s,BOW.get().getDefaultInstance(),p,buffers,light);
            else item(s,false,p,buffers,light);
        }
    }
}
