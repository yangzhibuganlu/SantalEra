package dev.santalera;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/** A per-operator staging area. No orders or live entity references are stored while editing. */
final class BattleDraft {
    record Choice(UUID entity,UUID unit,String name,boolean left){}
    final LinkedHashMap<UUID,Choice> roster=new LinkedHashMap<>();
    final boolean team;
    boolean mutual,clear;
    BattleDraft(boolean team){this.team=team;mutual=team;}
    static boolean actor(LivingEntity v){return v instanceof Mob m && m.isAlive() && !m.isNoAi();}
    static boolean target(LivingEntity v){
        return v.isAlive() && v.isAttackable() && !v.isInvulnerable() && v.canBeSeenAsEnemy()
            && !(v instanceof Player p && (p.isCreative() || p.isSpectator()));
    }
    boolean accepts(LivingEntity v,boolean left){
        if(team)return actor(v) && Tools.officer((Mob)v);
        return (left || mutual?actor(v):true) && (left && !mutual || target(v));
    }
    UUID key(LivingEntity v){return team?Orders.squad((Mob)v):v.getUUID();}
    boolean add(LivingEntity v,boolean left){
        if(!accepts(v,left))return false;
        UUID id=key(v);
        var label=team?net.minecraft.network.chat.Component.translatable("company.santalera."+((Soldier)v).standard()):v.getName();
        roster.put(id,new Choice(v.getUUID(),id,label.getString()+" #"+v.getId(),left));return true;
    }
    String start(ServerLevel level){
        var left=new LinkedHashMap<UUID,LivingEntity>();var right=new LinkedHashMap<UUID,LivingEntity>();
        for(var row:roster.values()){
            if(!(level.getEntity(row.entity) instanceof LivingEntity v) || !accepts(v,row.left) || !row.unit.equals(key(v)))
                return row.name+" 已失效，请移除或重选";
            (row.left?left:right).put(row.unit,v);
        }
        if(left.isEmpty() || right.isEmpty())return "双方都需要至少一名对象";
        if(team){
            if(!Orders.battle(Ledger.of(level),left.keySet(),right.keySet(),clear,true))return "与已有同盟冲突，请先退出原对阵";
        }else{
            for(var a:left.values())for(var b:right.values())
                if(a.isPassengerOfSameVehicle(b))return "同一骑组不能分到敌对两方";
            for(var v:left.values())Orders.individual((Mob)v,Orders.DIRECT,right.keySet());
            if(mutual)for(var v:right.values())Orders.individual((Mob)v,Orders.DIRECT,left.keySet());
        }
        return null;
    }
}
