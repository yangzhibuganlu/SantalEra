package dev.santalera;

import java.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;

final class Focus {
    static LivingEntity scan(Soldier s,LivingEntity current){
        var plan=Orders.plan(s);
        int r=s.searchRange();
        var choices=s.level().getEntitiesOfClass(LivingEntity.class,s.getBoundingBox().inflate(r),
            v->Orders.visible(s,v,plan,r));
        return choose(s,choices,current);
    }
    static LivingEntity choose(Soldier s,List<LivingEntity> choices,LivingEntity current){
        if(choices.isEmpty())return null;
        if(choices.size()==1)return choices.getFirst();
        if(!s.inCompany() || s.isPassenger() && s instanceof Ivory){
            var best=choices.stream().min(Comparator.comparingDouble(v->base(s,v))).orElseThrow();
            return current!=null && choices.contains(current) && base(s,best)>=base(s,current)*.75?current:best;
        }
        // Fixed preferences per member. Keep room for small fire teams and avoid
        // switching targets just because another shooter joined a volley.
        var assigned=new HashMap<Integer,Integer>();
        var leader=Formation.lead(s);
        for(var peer:s.level().getEntitiesOfClass(Soldier.class,s.getBoundingBox().inflate(40),
            m->s!=m && m.isAlive() && m.gunner()==s.gunner() && Formation.same(s,m) && m.getTarget()!=null))
            assigned.merge(peer.getTarget().getId(),1,Integer::sum);
        int role=Math.floorMod(s.getUUID().hashCode(),4);
        double best=Double.POSITIVE_INFINITY;
        LivingEntity pick=null;
        for(var v:choices){
            double distance=s.distanceToSqr(v), score=base(s,v);
            boolean ranged=v instanceof Soldier t?t.gunner():v.getMainHandItem().getItem() instanceof ProjectileWeaponItem;
            if(distance<=12)score*=.1;
            else {
                if(s.gunner() && role<2 && ranged)score*=.63;
                if(leader!=null && (s.escort || role==2) && leader.distanceToSqr(v)<64)score*=.46;
                if(!ranged && (role==3 || !s.gunner()))score*=.86;
                int overload=Math.max(0,assigned.getOrDefault(v.getId(),0)-(s.gunner()?1:2));
                score+=Math.min(5,overload)*(.25*score+6);
            }
            if(v==current)score*=.81;
            if(score<best){best=score;pick=v;}
        }
        return pick;
    }
    private static double base(Soldier s,LivingEntity v){
        return s instanceof Ivory i?i.priority(v):s.distanceToSqr(v);
    }
}
