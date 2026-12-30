package dev.santalera;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;

final class Ballistics {
    // In air, position advances by velocity, then drag and gravity modify the next step.
    // Solve the low trajectory using the geometric sum of the per-tick velocity.
    static boolean launch(Soldier s,LivingEntity target,AbstractArrow arrow,Vec3 delta){
        float speed=3.15F;
        var movement=target.position().subtract(target.xo,target.yo,target.zo).multiply(1,0,1);
        if(movement.lengthSqr()>.16)movement=Vec3.ZERO;
        double t=delta.length()/speed;
        Vec3 path=delta;
        for(int i=0;i<7;i++){
            double travel=(1-Math.pow(.99,t))/.01;
            path=delta.add(movement.scale(t)).add(0,5*(t-travel),0);
            t=Math.log1p(-.01*path.length()/speed)/Math.log(.99);
        }
        if(!Double.isFinite(t) || t>30)return false;
        arrow.shoot(path.x,path.y,path.z,speed,.52F);
        var pos=arrow.position();
        var velocity=arrow.getDeltaMovement();
        var world=(ServerLevel)s.level();
        for(int i=0;i<t;i++){
            var end=pos.add(velocity.scale(Math.min(1,t-i)));
            int x0=(int)Math.floor(pos.x)>>4,x1=(int)Math.floor(end.x)>>4;
            int z0=(int)Math.floor(pos.z)>>4,z1=(int)Math.floor(end.z)>>4;
            for(int x=Math.min(x0,x1);x<=Math.max(x0,x1);x++)
                for(int z=Math.min(z0,z1);z<=Math.max(z0,z1);z++)
                    if(world.getChunkSource().getChunkNow(x,z)==null)return false;
            if(world.clip(new ClipContext(pos,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,s)).getType()!=HitResult.Type.MISS)return false;
            pos=end;velocity=velocity.scale(.99).add(0,-.05,0);
        }
        return true;
    }
}
