package dev.santalera;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.phys.Vec3;

/** Prefer a nearby reachable roof before ignition. RestrictSunGoal keeps idle patrols under cover. */
final class Shelter extends FleeSunGoal {
    private final Soldier unit;
    private int retry;
    Shelter(Soldier unit){super(unit,1.05);this.unit=unit;}
    private boolean eligible(){
        return !unit.isPassenger() && unit.getTarget()==null && !unit.stunned()
            && !Orders.plan(unit).active() && unit.level().isDay() && unit.level().dimensionType().hasSkyLight()
            && unit.isSunSensitive();
    }
    @Override public boolean canUse(){
        if(unit.tickCount<retry || !eligible())return false;
        retry=unit.tickCount+22+unit.getRandom().nextInt(12);
        return unit.level().canSeeSky(BlockPos.containing(unit.getEyePosition())) && setWantedPos();
    }
    @Override public boolean canContinueToUse(){return eligible() && super.canContinueToUse();}
    @Override protected Vec3 getHidePos(){
        var level=unit.level();
        int attempts=0;
        Vec3 edge=null;
        outer: for(var column:BlockPos.withinManhattan(unit.blockPosition(),9,0,9)){
            if(!level.hasChunkAt(column) || level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    column.getX(),column.getZ())<=column.getY()-1)continue;
            for(int i=0;i<5;i++){
                var p=column.above((i%2==0?1:-1)*((i+1)/2));
                if(!level.isEmptyBlock(p) || !level.isEmptyBlock(p.above())
                    || level.canSeeSky(p.above()) || !unit.getNavigation().isStableDestination(p)
                    || !level.noCollision(unit,unit.getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(unit.position()))))continue;
                var path=unit.getNavigation().createPath(p.immutable(),0);
                if(path!=null && path.canReach()){
                    if(edge==null)edge=Vec3.atBottomCenterOf(p);
                    if(level.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1))
                        && !level.canSeeSky(p.east().above()) && !level.canSeeSky(p.west().above())
                        && !level.canSeeSky(p.north().above()) && !level.canSeeSky(p.south().above()))return Vec3.atBottomCenterOf(p);
                }
                if(++attempts>=6)break outer;
            }
        }
        return edge;
    }
}
