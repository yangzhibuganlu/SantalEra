package dev.santalera;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static dev.santalera.SantalEra.*;

/** A client-only dressing room. Never add the mannequin to the level or touch local equipment. */
final class FolioItems {
    private static final PlayerSkin WIDE=new PlayerSkin(
        ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png"),
        null,null,null,PlayerSkin.Model.WIDE,true);
    static final class Mannequin extends RemotePlayer {
        Mannequin(){super(Minecraft.getInstance().level,
            new GameProfile(UUID.fromString("ef20bc6e-beca-45d6-9bfe-a1e13b329510"),"Steve"));}
        @Override public PlayerSkin getSkin(){return WIDE;}
    }
    private final RemotePlayer model=new Mannequin();
    private final ItemIndex entry;
    private final ItemStack stack;
    boolean outfit;
    FolioItems(ItemIndex entry){
        this.entry=entry;stack=entry.stack();
        model.setYRot(180);
        model.yRotO=model.yBodyRot=model.yBodyRotO=model.yHeadRot=model.yHeadRotO=180;
        if(entry.section()==ItemIndex.GEAR)equip();
    }
    void equip(){
        if(stack.getItem() instanceof ArmorItem piece){
            var set=BoneGear.equipment(stack)?BoneGear.ARMOR:Kit.PIECES;
            for(var part:set){
                var slot=part.get().getEquipmentSlot();
                model.setItemSlot(slot,outfit || piece==part.get()?new ItemStack(part.get()):ItemStack.EMPTY);
            }
        }else{
            // The upright display pose is confined to the mannequin's copy.
            var held=stack.copy();
            if(held.is(WALL.get()))held.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                    new net.minecraft.world.item.component.CustomModelData(3));
            model.setItemSlot(stack.is(SHIELD.get())?EquipmentSlot.OFFHAND:EquipmentSlot.MAINHAND,held);
        }
    }
    void toggle(){outfit=!outfit;equip();}
    private static String decimal(double d){
        return java.math.BigDecimal.valueOf(Math.round(d*100)).movePointLeft(2).stripTrailingZeros().toPlainString();
    }
    private void charge(Folio book,int ticks,String action){
        book.stat(17,action+"  "+decimal(ticks/20d)+" 秒");
    }
    void describe(Folio book){
        if(entry.section()==ItemIndex.GEAR){
            book.chapter("基本属性");
            if(stack.getItem() instanceof ArmorItem piece){
                book.stat(1,"护甲  "+piece.getDefense());
                book.stat(18,"韧性  "+decimal(piece.getToughness()));
            }else if(stack.is(BOW.get())){
                book.stat(3,"伤害  "+Arms.ARROW_DAMAGE+" 普通箭 / "+Arms.ROT_DAMAGE+" 腐尸箭");
                charge(book,Arms.PLAYER_LOAD,"装填");
            }else if(stack.is(BoneGear.LONGBOW.get())){
                book.stat(3,"满弓伤害  "+BoneBow.MAX_HIT);
                charge(book,BoneRules.DRAW,"拉满");
            }else if(stack.is(BoneGear.GUN.get())){
                book.stat(3,"伤害  "+BoneShot.PLAYER_DAMAGE);
                charge(book,BoneRules.LOAD,"装填");
            }else if(stack.is(WALL.get())){
                book.stat(6,"正面格挡  低于 10 点");
            }else if(!stack.is(SHIELD.get())){
                // The unenchanted weapons use additive main-hand modifiers on a bare player.
                double[] attack={model.getAttributeBaseValue(Attributes.ATTACK_DAMAGE),model.getAttributeBaseValue(Attributes.ATTACK_SPEED)};
                stack.forEachModifier(EquipmentSlot.MAINHAND,(attribute,modifier)->{
                    if(attribute.equals(Attributes.ATTACK_DAMAGE))attack[0]+=modifier.amount();
                    if(attribute.equals(Attributes.ATTACK_SPEED))attack[1]+=modifier.amount();
                });
                book.stat(3,"伤害  "+decimal(attack[0]));
                book.stat(17,"攻速  "+decimal(attack[1])+" 次/秒");
            }
            book.stat(16,"耐久  "+stack.getMaxDamage());
        }
        var traits=switch(entry.path()){
            case "saber"->new int[]{8,19,20};
            case "war_axe"->new int[]{8,12,5};
            case "cleaver"->new int[]{8,19,12};
            case "shard_longsword"->new int[]{8,19,21};
            case "bone_dagger"->new int[]{8,19};
            case "bone_matchlock"->new int[]{4,12};
            case "crossbow","bone_longbow"->new int[]{4};
            case "carrion_arrow"->new int[]{5};
            case "zombie_shield","greatshield"->new int[]{6};
            case "carrion_essence","bone_essence"->new int[]{11};
            default->entry.armor()?new int[]{BoneGear.equipment(stack)?17:22}:new int[0];
        };
        if(traits.length>0)book.chapter("特性");
        for(int icon:traits)book.stat(icon,switch(icon){
            case 6->stack.is(WALL.get())?"立盾":"格挡";
            case 11->"修复";case 17->"蓄力加速";case 19->"横扫";case 20->"成长";
            case 21->"磨损";case 22->"中毒抗性";default->Folio.TRAIT_NAMES[icon-4];
        });
        book.chapter("简介");
        if(entry.standard()>0){
            String army="company.santalera."+entry.standard();
            book.text(Component.translatable("book.santalera.item.standard",Component.translatable(army)).getString());
        }else book.text(Component.translatable("book.santalera.item."+entry.path()).getString());

    }
    void render(Folio book,GuiGraphics g,int l,int t,int r,int b){
        g.enableScissor(l,t,r,b);
        try{
            int w=r-l,h=b-t,cx=(l+r)/2+Math.round(book.panX),cy=(b+t)/2+Math.round(book.panY);
            if(entry.section()==ItemIndex.GEAR){
                float scale=book.zoom*Math.min((w-8)/(entry.armor()?1.62f:2.32f),(h-12)/2.25f);
                model.tickCount=(int)((net.minecraft.Util.getMillis()%300000)/50);
                var view=new Quaternionf().rotateZ(Mth.PI).rotateX(-book.tilt).rotateY(book.angle);
                InventoryScreen.renderEntityInInventory(g,cx,cy,scale,new Vector3f(0,.94f*Mth.cos(book.tilt),0),view,null,model);
            }else{
                int factor=Math.round(book.zoom*Math.max(1,Math.min(w,h)/23));
                int half=factor*8;
                for(int dx:new int[]{-1,1})for(int dy:new int[]{-1,1}){
                    int x=cx+dx*(half+6),y=cy+dy*(half+6);
                    g.fill(x,y,x-dx*7,y+1,0xffae8b60);g.fill(x,y,x+1,y-dy*7,0xffae8b60);
                }
                g.pose().pushPose();
                g.pose().translate(cx-half,cy-half,0);
                g.pose().scale(factor,factor,1);
                g.renderItem(stack,0,0);
                g.pose().popPose();
            }
        }finally{g.disableScissor();}
    }
}
