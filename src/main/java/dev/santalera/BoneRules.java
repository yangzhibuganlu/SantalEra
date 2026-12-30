package dev.santalera;
// Development preview only. No release policy selected.
final class BoneRules {
    static final int DRAW=32,LOAD=80,RECOIL=12,SPREAD=10;
    static float draw(int elapsed){float f=Math.min(1,elapsed/(float)DRAW);return (f*f+2*f)/3;}
    static boolean free(net.minecraft.world.entity.player.Player p){return p.isCreative();}
    static boolean frontWear(net.minecraft.world.entity.LivingEntity target,net.minecraft.world.damagesource.DamageSource src,float damage){
        if(src.getSourcePosition()==null || !Arms.facing(target,src.getSourcePosition().subtract(target.position())))return false;
        int wear=damage>=3?(1+(int)damage)*5:0;
        if(target instanceof Soldier s && s.shieldReady()){s.wearShield(wear);return true;}
        if(target instanceof net.minecraft.world.entity.player.Player p && Arms.planted(p)){
            p.getMainHandItem().hurtAndBreak(wear,p,net.minecraft.world.entity.EquipmentSlot.MAINHAND);return true;
        }
        return false;
    }
    static boolean intercept(BoneShot shot,Soldier s){
        if(s.heavy()){
            var wall=s.getOffhandItem();
            var key=net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA;
            if(!wall.has(key) || wall.get(key).value()!=2){
                wall.set(key,new net.minecraft.world.item.component.CustomModelData(2));
                s.playSound(net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,1,.52F);
                return true;
            }
        }
        s.brokenShield();
        return true;
    }
}
