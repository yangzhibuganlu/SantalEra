package dev.santalera;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import static net.minecraft.world.level.block.Blocks.*;
import static dev.santalera.SantalEra.*;

/** Local +Z faces the outer gate. Only write into the chunk being decorated. */
final class Masonry {
    final Outpost.Site site;
    final WorldGenLevel world;
    final BoundingBox clip;
    final Rotation rotation;
    final BlockPos o;
    final int radius;
    final boolean camp;
    static final Block TIMBER=DARK_OAK_LOG, BOARDS=SPRUCE_PLANKS, TRIM=STRIPPED_SPRUCE_LOG;
    static final Block[] TRACK={PACKED_MUD,PACKED_MUD,MUD_BRICKS,PACKED_MUD,PACKED_MUD};
    Masonry(Outpost.Site site,WorldGenLevel w,BoundingBox clip){
        plan=new Census(site.seed,site.roster);this.site=site;world=w;this.clip=clip;rotation=Rotation.values()[site.turn];o=site.origin;
        camp=site.roster>0;radius=camp?26:24;
    }
    int noise(int x,int y,int z,int max){
        long v=site.seed+x*6327121L+z*31123L+y*1009L;
        v=(v^(v>>>33))*0xff51afd7ed558ccdL;
        return Math.floorMod(v^(v>>>32),max);
    }
    BlockPos at(int x,int y,int z){return o.offset(new BlockPos(x,y,z).rotate(rotation));}
    void b(int x,int y,int z,BlockState state){
        var pos=at(x,y,z);
        if(!clip.isInside(pos))return;
        var result=state.rotate(rotation);
        world.setBlock(pos,result,2);
        if(result.getBlock() instanceof FenceBlock || result.getBlock() instanceof IronBarsBlock || result.getBlock() instanceof WallBlock)
            world.getChunk(pos).markPosForPostprocessing(pos);
    }
    void b(int x,int y,int z,Block block){b(x,y,z,block.defaultBlockState());}
    void box(int x,int y,int z,int xx,int yy,int zz,Block block){
        for(int i=x;i<=xx;i++)for(int k=z;k<=zz;k++)for(int h=y;h<=yy;h++)b(i,h,k,block);
    }
    void ground(){
        for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){
            BlockPos p=at(x,0,z);
            if(!clip.isInside(p))continue;
            int d=Math.max(Math.abs(x),Math.abs(z));
            int top=world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,p.getX(),p.getZ())-o.getY();
            int edge=Math.max(0,d-(radius-4));
            // Keep the full gate clear, including its posts and the road through the apron.
            // A tree trunk counts as ocean floor during decoration, so never let it raise this road.
            int floor=camp && z>=20 && Math.abs(x)<=7 ? 0 : Math.clamp(top,-edge,edge);
            for(int y=Math.max(-10,Math.min(top-1,floor-3));y<floor-1;y++)b(x,y,z,y==floor-2?DIRT:STONE);
            boolean road=camp && (Math.abs(x)<=5 || Math.abs(z)<=3 || d>=19 && d<=22 || d<10);
            Block layer=road?TRACK[noise(x,1,z,5)]:GRASS_BLOCK;
            b(x,floor-1,z,layer);
            for(int h=floor;h<=17;h++)if(!world.isEmptyBlock(at(x,h,z)))b(x,h,z,AIR);
            if(!camp && !road && d<radius-3 && noise(x,10,z,13)==0 && layer==GRASS_BLOCK)b(x,floor,z,SHORT_GRASS);
        }
    }
    void build(){
        ground();
        if(camp)fort();else village();
    }

    final Block brick=Ashlar.BRICK.get(),slab=Ashlar.SLAB.get(),wall=Ashlar.WALL.get();
    String section;
    int house,renew;
    final Census plan;
    void spawn(java.util.function.Supplier<EntityType<Soldier>> role,int x,int y,int z,boolean reserve){
        var p=at(x,y,z);
        if(!clip.isInside(p))return;
        var s=soldier(role.get(),p.getX()+.5,p.getZ()+.5,site.turn*90);
        s.moveTo(Vec3.atBottomCenterOf(p));assign(s,p);
        var tag=s.getPersistentData();
        tag.putString("santalera:section",section);
        if(house>0)tag.putInt("santalera:house",house);
        if(section.startsWith("tower"))tag.putBoolean(Watch.TOWER,true);
        if(reserve)tag.putLong(Watch.POST,p.asLong());
        world.addFreshEntity(s);
    }
    void stoneCross(int x,int z){
        b(x,0,z,brick);b(x,1,z,CHISELED_TUFF_BRICKS);
        b(x,2,z,slab);
    }
    BlockState chest(ChestType kind){
        return CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.SOUTH).setValue(ChestBlock.TYPE,kind);
    }
    void path(int x1,int z1,int x2,int z2){
        for(int x=x1;x<=x2;x++)for(int z=z1;z<=z2;z++){
            if(!clip.isInside(at(x,0,z)))continue;
            int top=world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,at(x,0,z).getX(),at(x,0,z).getZ())-o.getY();
            for(int h=Math.max(-9,top-1);h<-1;h++)b(x,h,z,DIRT);
            b(x,-1,z,noise(x,1,z,10)<2?MUD_BRICKS:PACKED_MUD);
            b(x,0,z,AIR);
        }
    }
    final class Lodge {
        final int x,z,w,depth;
        final Rotation face;
        Lodge(int x,int z,int turn,int w,int depth){
            this.x=x;this.z=z;this.w=w;this.depth=depth;face=Rotation.values()[turn];
        }
        BlockPos local(int u,int v){return new BlockPos(u,0,v).rotate(face).offset(x,0,z);}
        void set(int u,int y,int v,BlockState state){
            var p=local(u,v);b(p.getX(),y,p.getZ(),state.rotate(face));
        }
        void set(int u,int y,int v,Block block){set(u,y,v,block.defaultBlockState());}
        void sarcophagus(int u,int v){
            set(u,0,v,brick);set(u,1,v,CHISELED_TUFF_BRICKS);
            set(u,2,v,slab);set(u,0,v+1,slab);
        }
        void build(int size,boolean storage,int count){
            int lintel=camp?6:size==3?5:4;
            int opening=camp?3:1;
            for(int u=-w;u<=w;u++)for(int v=-depth;v<=depth;v++){
                set(u,-1,v,DARK_OAK_PLANKS);set(u,0,v,AIR);
                if(Math.abs(u)<w && Math.abs(v)<depth)continue;
                boolean post=Math.abs(u)==w && (Math.abs(v)==depth || v==0) ||
                    Math.abs(v)==depth && (Math.abs(u)==opening+1 || camp && Math.abs(u)==w-1);
                boolean door=v==depth && Math.abs(u)<=opening;
                for(int y=0;y<=lintel;y++){
                    if(door && y<lintel)continue;
                    boolean window=y>=1 && y<=2 && (Math.abs(u)==w || v==-depth && Math.abs(u)<w-1);
                    Block part=y==lintel?TRIM:y==0?brick:post?TIMBER:
                        window?IRON_BARS:y==lintel-1?DARK_OAK_PLANKS:camp?TUFF_BRICKS:BOARDS;
                    set(u,y,v,part);
                }
            }
            int gap=noise(x,4,z,w*2-3)-w+2;
            for(int v=-depth-1;v<=depth+1;v++){
                int y=lintel+1+depth-Math.abs(v);
                for(int u=-w-1;u<=w+1;u++){
                    if(Math.abs(u)==w)for(int h=lintel+1;h<y;h++)
                        set(u,h,v,v==0?TIMBER:BOARDS);
                    // A continuous breach in the downslope, plus missing ends of the eaves.
                    int side=(house%2==0?1:-1);
                    if(v*side>=1 && v*side<=depth && u>=gap && u<=gap+(Math.abs(v)==2?1:0))continue;
                    if(v*side==-depth && u==-gap && size>=2)continue;
                    if(Math.abs(v)==depth+1 && (u==-w-1 || u==gap+1))continue;
                    if(v==0)set(u,y,v,WEATHERED_CUT_COPPER_SLAB);
                    else set(u,y,v,DEEPSLATE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,v<0?Direction.SOUTH:Direction.NORTH));
                }
            }
            for(int sign:new int[]{-1,1}){
                set(sign*(opening+1),lintel-1,depth+1,CHAIN);
                set(sign*(opening+1),lintel-2,depth+1,SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            }
            if(!camp){
                if(size>=2){
                    for(int h=lintel+1;h<=lintel+depth+1;h++)set(w-1,h,-depth,brick);
                    set(w-1,lintel+depth+2,-depth,wall);
                    set(w-1,0,-depth+1,SMOKER);
                }
                sarcophagus(1-w,1-depth);
                if(size==3)sarcophagus(w-2,1-depth);
                set(w-1,0,depth-1,BOARDS);set(w-1,1,depth-1,POTTED_DEAD_BUSH);
                set(1-w,0,depth-1,storage?CHEST:house%2==0?FLETCHING_TABLE:SMITHING_TABLE);
                if(size==3){set(w-1,0,0,BOOKSHELF);set(w-1,1,0,RED_CANDLE);}
                for(int i=0;i<count;i++){
                    var p=local(new int[]{-1,1,0,0}[i],i==3?-1:0);
                    spawn(plan.resident(size,house,i),p.getX(),0,p.getZ(),i==0 && house<=9);
                }
            }else{
                boolean command=section.equals("command");
                for(int sign:new int[]{-1,1}){
                    sarcophagus(sign*(w-1),-depth+1);
                    set(sign*(w-1),0,depth-1,command?BOOKSHELF:SMITHING_TABLE);
                    if(command){
                        // Facing +Z has west on its clockwise side.
                        int u=sign*3;
                        set(u,0,-depth+1,chest(ChestType.RIGHT));
                        set(u+1,0,-depth+1,chest(ChestType.LEFT));
                        set(sign*(w-1),1,depth-1,BOOKSHELF);
                    }
                }
                if(!command && storage)set(0,0,1-depth,CHEST);
                if(command){
                    set(0,0,-depth+1,CARTOGRAPHY_TABLE);
                    set(0,1,-depth+1,SOUL_LANTERN);
                }
                for(int i=0;i<count;i++){
                    var p=local((i%5-2)*2,i<5?-1:1);
                    spawn(!command?AXEMAN:switch(i%4){case 0->SHOOTER;case 1->GUARD;case 2->AXEMAN;default->HUSK;},
                        p.getX(),0,p.getZ(),renew++<15);
                }
            }
        }
    }
    void village(){
        for(int x:new int[]{-8,8})path(x-1,-20,x+1,20);
        for(int z:new int[]{-11,0,11})path(-24,z-1,24,z+1);
        path(-4,-2,4,2);
        for(var lot:plan.lots){
            int x=lot.x(),z=lot.z(),size=lot.size(),side=lot.turn()==0?1:-1;
            if(size==4){
                section="graveyard";house=0;
                for(int u=-4;u<=4;u+=2)stoneCross(x+u,z-side*2);
                for(int u=-3;u<=3;u+=3)stoneCross(x+u,z+side*2);
                for(int i=0;i<5;i++)spawn(i==1?GUARD:i==2?AXEMAN:HUSK,x+2*i-4,0,z,i==0);
                for(int d:new int[]{-1,1}){
                    box(x+d*5,0,z-3,x+d*5,0,z+3,wall);
                    b(x+d*5,1,z,SOUL_LANTERN);
                }
            }else if(size>0){
                house=++housesBuilt;
                section="house"+size;
                int depth=size==1?2:3;
                int end=side*(z==-6 || z==6?6:5);
                path(x-1,Math.min(z+end,z+side*depth),x+1,Math.max(z+end,z+side*depth));
                new Lodge(x,z,lot.turn(),size+2,depth).build(size,lot.chest(),lot.people());
            }else{
                for(int d:new int[]{-1,1}){
                    box(x+d*3,0,z-2,x+d*3,0,z+2,SPRUCE_TRAPDOOR);
                    for(int v=-2;v<=2;v++){
                        b(x+d*2,-1,z+v,MYCELIUM);b(x+d*2,0,z+v,v%2==0?RED_MUSHROOM:BROWN_MUSHROOM);
                    }
                }
            }
        }
        section="well";house=0;
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            b(x,0,z,x==0 && z==0?WATER:brick);
            if(Math.abs(x)==1 && x==z){
                box(x,1,z,x,3,z,TRIM);b(x,4,z,OXIDIZED_CUT_COPPER);
            }
        }
        box(-1,4,-1,1,4,0,DEEPSLATE_BRICK_SLAB);b(1,4,0,AIR);
        b(0,3,0,CHAIN);
        for(int k:new int[]{-1,1})spawn(k==1?SHOOTER:HUSK,3*k,0,0,false);
    }
    int housesBuilt;
    void tower(int x,int z,int id){
        int turn=z<0?0:2;
        Lodge t=new Lodge(x,z,turn,4,4);
        for(int u=-4;u<=4;u++)for(int v=-4;v<=4;v++){
            t.set(u,0,v,AIR);t.set(u,-1,v,brick);
            if(Math.max(Math.abs(u),Math.abs(v))==4){
                if(v==4 && u>=-3 && u<=-1){
                    for(int y=5;y<9;y++)t.set(u,y,v,y==8?TRIM:brick);
                }else for(int y=0;y<9;y++){
                    boolean corner=Math.min(Math.abs(u),Math.abs(v))==4;
                    t.set(u,y,v,y==8?TRIM:corner?y<3?POLISHED_TUFF:TIMBER:
                        y==2?POLISHED_TUFF:y==7?WEATHERED_CUT_COPPER:y==5&&(u==0||v==0)?IRON_BARS:brick);
                }
                if(Math.abs(u)==4 && Math.abs(v)==4){
                    for(int y=9;y<=13;y++)t.set(u,y,v,TIMBER);
                    t.set(u,14,v,OXIDIZED_CUT_COPPER);
                    t.set(u,15,v,SOUL_LANTERN);
                }else if(Math.abs(u)==3 || Math.abs(v)==3)t.set(u,9,v,slab);
            }else if(!(u>=0 && v<=-2 || u>=2 && v==-1))t.set(u,8,v,DARK_OAK_PLANKS);
            if(Math.abs(u)==1 && Math.abs(v)==1 && v!=-1)for(int h=0;h<8;h++)t.set(u,h,v,TIMBER);
            int edge=Math.max(Math.abs(u),Math.abs(v));
            if(edge==4)t.set(u,13,v,TRIM);
            if(edge<=3)t.set(u,14,v,edge==3?DEEPSLATE_BRICK_SLAB:WEATHERED_CUT_COPPER);
            if(edge<=1)t.set(u,15,v,OXIDIZED_CUT_COPPER_SLAB);
        }
        // Three flights, each two blocks wide, with level 2 x 2 landings.
        for(int w=2;w<=3;w++){
            for(int i=0;i<3;i++){
                t.set(i-1,i,w,Ashlar.STAIR.get().defaultBlockState().setValue(StairBlock.FACING,Direction.EAST));
                t.set(w,3+i,1-i,Ashlar.STAIR.get().defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
                t.set(1-i,6+i,-w,Ashlar.STAIR.get().defaultBlockState().setValue(StairBlock.FACING,Direction.WEST));
            }
            for(int u=2;u<=3;u++){
                t.set(w,2,u,brick);t.set(w,5,-u,brick);
                t.set(-w,8,-u,DARK_OAK_PLANKS);
            }
        }
        // The high step at v=-1 also needs headroom at y=8.
        for(int i=2;i<=3;i++)for(int v=-1;v<=0;v++)t.set(i,8,v,AIR);
        if(id==plan.heavyTower)t.set(0,9,2,CHEST);
        section="tower"+id;
        for(int u:new int[]{-2,2}){
            var p=t.local(u,-4);
            spawn(u==-2 && id==plan.heavyTower?HEAVY:SHOOTER,p.getX(),9,p.getZ(),false);
        }
        // Torn garrison drape: a split copper chevron on a dark moss field.
        for(int u=-2;u<=2;u++){
            t.set(u,7,-5,TRIM);
            for(int h=6;h>=(u==-1?3:u==1?1:2);h--)
                t.set(u,h,-5,h==4+Math.abs(u)?WEATHERED_CUT_COPPER:h==3 && u==0?OXIDIZED_COPPER:GREEN_TERRACOTTA);
        }
    }
    void rampart(int x,int z,int n){
        for(int h=0;h<=5;h++)
            b(x,h,z,h==0?POLISHED_TUFF:h==4?TRIM:h==5?slab:brick);
        if(n%5==0) {
            box(x,0,z,x,4,z,POLISHED_TUFF);b(x,5,z,CHISELED_TUFF_BRICKS);b(x,6,z,slab);
        }
    }
    void fort(){
        for(int side:new int[]{-1,1})for(int i=-14;i<=14;i++){
            rampart(side*22,i,i);
            if(side<0 || Math.abs(i)>4)rampart(i,side*22,i);
        }
        for(int i=0;i<4;i++)tower(i%2==0?-19:19,i<2?-19:19,i);
        for(int side:new int[]{-1,1})for(int w=5;w<=7;w++){
            box(side*w,0,20,side*w,7,23,w==6?POLISHED_TUFF:brick);
            b(side*w,8,22,TRIM);
        }
        for(int x=-8;x<=8;x++){
            box(x,7,20,x,7,23,TRIM);
            box(x,8,20,x,8,23,WEATHERED_CUT_COPPER);
            b(x,8,19,DEEPSLATE_BRICK_SLAB);b(x,8,24,DEEPSLATE_BRICK_SLAB);
            if(Math.abs(x)<=4)b(x,6,22,IRON_BARS);
            if(x%3==0)b(x,9,22,brick);
        }
        for(int sign:new int[]{-1,1}){
            box(sign*6,1,24,sign*6,3,24,CHISELED_TUFF_BRICKS);
            b(sign*6,4,24,SOUL_LANTERN);
            box(sign*6,9,22,sign*6,10,22,wall);
            b(sign*6,11,22,SOUL_LANTERN);
            for(int i=0;i<3;i++)for(int y=7;y>=3+i;y--)
                b(sign*(i+5),y,24,y==5+i?WEATHERED_CUT_COPPER:GREEN_TERRACOTTA);
        }
        section="axes";
        new Lodge(-14,0,3,7,4).build(3,plan.crate,plan.camp[0]);
        section="command";
        new Lodge(14,0,1,7,4).build(3,true,plan.camp[3]);
        section="range";
        for(int x=-8;x<=8;x+=4){
            box(x,0,-19,x,1,-19,TRIM);b(x,2,-19,TARGET);
            box(x-1,0,-20,x+1,1,-20,HAY_BLOCK);
        }
        for(int i=0;i<plan.camp[1];i++)spawn(SHOOTER,-6+i*3,0,-12,renew++<15);
        section="burial";
        for(int x=-13;x<=-7;x+=2)for(int z=10;z<=18;z+=4)stoneCross(x,z);
        b(-11,-2,14,CHEST);
        for(int i=0;i<plan.camp[2];i++)
            spawn(i%5==2?GUARD:i%5==4?AXEMAN:HUSK,-13+2*(i%4),0,11+i/4*2,renew++<15);
        section="pen";
        for(int x=7;x<=13;x++)for(int z=10;z<=18;z++){
            b(x,-1,z,brick);b(x,0,z,AIR);
            boolean pillar=(x==7 || x==13)&&(z==10 || z==18);
            if(x==7 || x==13 || z==18 || z==10 && Math.abs(x-10)>2)
                box(x,0,z,x,5,z,pillar?TIMBER:IRON_BARS);
            if(x==7 || x==13 || z==10 || z==18)b(x,6,z,TRIM);
            if(pillar)b(x,7,z,SOUL_LANTERN);
        }
        b(8,0,17,CHEST);
        var p=at(10,0,14);
        if(clip.isInside(p)){
            var mount=soldier(BRUTE.get(),p.getX()+.5,p.getZ()+.5,site.turn*90+180);
            assign(mount,p);mount.getPersistentData().putString("santalera:section",section);
            if(plan.rider){
                var rider=soldier(SHOOTER.get(),p.getX()+.5,p.getZ()+.5,site.turn*90+180);
                rider.getPersistentData().putBoolean(Ledger.PAIR,true);assign(rider,p);rider.getPersistentData().putString("santalera:section",section);
                rider.startRiding(mount,true);mount.positionRider(rider);
            }
            world.addFreshEntity(mount);
        }
        if(clip.isInside(o))garrison();
    }
    Soldier soldier(EntityType<Soldier> type,double x,double z,float yaw){
        var mob=Objects.requireNonNull(type.create(world.getLevel()));
        mob.moveTo(x,o.getY(),z,yaw,0);mob.setYBodyRot(yaw);mob.setYHeadRot(yaw);
        mob.setPersistenceRequired();
        return mob;
    }
    void assign(Soldier s,BlockPos home){
        var data=s.getPersistentData();
        data.putLong("santalera:site",o.asLong());
        data.putLong("santalera:home",home.asLong());
    }
    void garrison(){
        int id=site.roster;
        var units=new ArrayList<Soldier>();
        float yaw=site.turn*90;
        var assembly=at(0,0,-3);
        var slots=Formation.layout(id);
        for(var slot:slots){
            var d=Formation.offset(yaw,slot.side(),slot.forward());
            Soldier s=soldier(slot.type().get(),assembly.getX()+.5+d.x,assembly.getZ()+.5+d.z,yaw);
            assign(s,o);
            Formation.join(s,units.isEmpty()?s.getUUID():units.getFirst().getUUID(),slot,yaw,id);
            s.finishRise();
            Kit.equip(s,id>3);
            units.add(s);
        }
        if(!Formation.mountAll(slots,units))throw new IllegalStateException("Invalid garrison seats for "+id);
        Salvage.allocate(units);
        // A protochunk serializes its passenger tree with the vehicle, never add the rider twice.
        for(var root:units)if(!root.isPassenger())world.addFreshEntity(root);
    }
}
