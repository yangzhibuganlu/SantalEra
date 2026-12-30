package dev.santalera;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.*;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.*;
import java.util.function.Supplier;

@Mod(SantalEra.ID)
public final class SantalEra {
    public static final String ID = "santalera";
    static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(ID, name); }
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    static final Supplier<SoundEvent> ROAR=SOUNDS.register("abomination_bellow",()->SoundEvent.createVariableRangeEvent(id("abomination_bellow")));
    static final Supplier<SoundEvent> HORN = SOUNDS.register("warning", () -> SoundEvent.createFixedRangeEvent(id("warning"), 80));
    static final DeferredItem<ShieldItem> SHIELD=ITEMS.register("zombie_shield",()->new ShieldItem(new Item.Properties().durability(1200)));
    static final DeferredItem<Item> ESSENCE=ITEMS.register("carrion_essence",()->new Item(new Item.Properties()){
        @Override public boolean canGrindstoneRepair(ItemStack stack){return true;}
    });
    static final DeferredItem<Item> WALL = ITEMS.registerSimpleItem("greatshield", new Item.Properties().durability(1400));
    static final DeferredItem<Arms.RustBow> BOW = ITEMS.register("crossbow", Arms.RustBow::new);
    static final DeferredItem<Arms.RotArrow> ARROW = ITEMS.register("carrion_arrow", Arms.RotArrow::new);
    static final DeferredItem<SwordItem> SABER = ITEMS.register("saber", () -> new Relics.Saber());
    static final DeferredItem<AxeItem> AXE=ITEMS.register("war_axe",()->new AxeItem(Relics.IRON,new Item.Properties()
            .attributes(AxeItem.createAttributes(Relics.IRON,6,-3.1F))));
    static final DeferredItem<Relics.Cleaver> CLEAVER=ITEMS.register("cleaver",Relics.Cleaver::new);
    static final DeferredItem<Item> MOTION=ITEMS.register("action_staff",()->new Tools.Staff(1));
    static final DeferredItem<Item> HATE=ITEMS.register("enmity_staff",()->new Tools.Staff(2));
    static final DeferredItem<Item> BOOK=ITEMS.register("bestiary",()->new Item(new Item.Properties().stacksTo(1)){
        @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level l, net.minecraft.world.entity.player.Player p,net.minecraft.world.InteractionHand hand){
            if(p instanceof net.minecraft.server.level.ServerPlayer sp)Tools.book(sp);
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),l.isClientSide());
        }
    });
    static final DeferredItem<Horn> CALL=ITEMS.register("horde_horn",Horn::new);
    static final java.util.List<DeferredItem<StandingAndWallBlockItem>> FLAGS=java.util.stream.IntStream.rangeClosed(1,14)
        .mapToObj(Standard::register).toList();
    static final Supplier<EntityType<Soldier>> BRUTE=unit("abomination");
    static final Supplier<EntityType<Soldier>> AXEMAN=unit("axeman");
    static final Supplier<EntityType<Soldier>> SHOOTER = unit("crossbowman");
    static final Supplier<EntityType<Soldier>> GUARD = unit("shield_bearer");
    static final Supplier<EntityType<Soldier>> HUSK = unit("remnant");
    static final Supplier<EntityType<Soldier>> HEAVY = unit("bulwark");
    static final Supplier<EntityType<CarrionBolt>> BOLT = TYPES.register("carrion_bolt", () ->
        EntityType.Builder.<CarrionBolt>of(CarrionBolt::new,MobCategory.MISC).sized(.5F,.5F)
            .clientTrackingRange(8).updateInterval(2).build(id("carrion_bolt").toString()));
    static final DeferredItem<DeferredSpawnEggItem> ARCHER_EGG = egg("crossbowman",SHOOTER,0x50643B,0xA56C46);
    static final DeferredItem<DeferredSpawnEggItem> GUARD_EGG = egg("shield_bearer",GUARD,0x385652,0x98A77A);
    static final DeferredItem<DeferredSpawnEggItem> REMNANT_EGG = egg("remnant",HUSK,0x61724B,0xC4B793);
    static final DeferredItem<DeferredSpawnEggItem> HEAVY_EGG = egg("bulwark",HEAVY,0x344039,0x932F28);
    static final DeferredItem<DeferredSpawnEggItem> BRUTE_EGG=egg("abomination",BRUTE,0x575C41,0x985044);
    static final DeferredItem<DeferredSpawnEggItem> AXE_EGG=egg("axeman",AXEMAN,0x443632,0x88A24C);
    static final Supplier<EntityType<Soldier>> PIKET=bone("bone_infantry",.6F,1.86F),
        LONGBOWMAN=bone("longbowman",.6F,2.06F), MUSKET=bone("matchlock_gunner",.6F,1.95F),
        KNIGHT=bone("bone_knight",.79F,2.1F), STEED=bone("war_steed",1.36F,1.68F);
    static final java.util.List<Supplier<EntityType<Soldier>>> HOST=java.util.List.of(PIKET,LONGBOWMAN,MUSKET,KNIGHT,STEED);
    static final java.util.List<DeferredItem<DeferredSpawnEggItem>> IVORY_EGGS=java.util.List.of(
        egg("bone_infantry",PIKET,0xb9ad91,0x523f36),egg("longbowman",LONGBOWMAN,0x465653,0xe3daba),
        egg("matchlock_gunner",MUSKET,0x653e36,0xc99b59),egg("bone_knight",KNIGHT,0x303339,0xc2ab7b),
        egg("war_steed",STEED,0xd5caa6,0x664633));
    private static Supplier<EntityType<Soldier>> bone(String name,float width,float height){
        return TYPES.register(name,()->EntityType.Builder.<Soldier>of(Ivory::new,MobCategory.MONSTER)
            .sized(width,height).eyeHeight(height-.24F).clientTrackingRange(10).build(id(name).toString()));
    }
    static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static final Supplier<CreativeModeTab> TAB = TABS.register("legion", () -> CreativeModeTab.builder()
        .title(Component.translatable("tab.santalera.legion")).icon(() -> new ItemStack(BOOK.get()))
        .displayItems((params,out) -> {
            for(var tool:java.util.List.of(BOOK,CALL,MOTION,HATE))out.accept(tool.get());
            for(var weapon:java.util.List.of(SABER,AXE,CLEAVER,BoneGear.DAGGER,BoneGear.SWORD))out.accept(weapon.get());
            out.accept(BOW.get());out.accept(BoneGear.LONGBOW.get());out.accept(BoneGear.GUN.get());
            out.accept(ARROW.get());out.accept(BoneGear.ROUND.get());
            out.accept(SHIELD.get());out.accept(WALL.get());
            Kit.PIECES.forEach(piece->out.accept(piece.get()));
            BoneGear.ARMOR.forEach(piece->out.accept(piece.get()));
            out.accept(ESSENCE.get());out.accept(BoneGear.ESSENCE.get());
            Patrol.samples(out);
            Ashlar.ALL.forEach(i->out.accept(i.get()));
            out.accept(REMNANT_EGG.get());out.accept(ARCHER_EGG.get());out.accept(GUARD_EGG.get());
            out.accept(AXE_EGG.get());out.accept(HEAVY_EGG.get());out.accept(BRUTE_EGG.get());
            IVORY_EGGS.forEach(egg->out.accept(egg.get()));
            FLAGS.forEach(flag->out.accept(flag.get()));
        }).build());

    private static DeferredItem<DeferredSpawnEggItem> egg(String name, Supplier<EntityType<Soldier>> type,int base,int fleck) {
        return ITEMS.register(name+"_spawn_egg", () -> new DeferredSpawnEggItem(type,base,fleck,new Item.Properties()));
    }

    private static Supplier<EntityType<Soldier>> unit(String name) {
        boolean large=name.equals("abomination");
        float h = large?3.25F:name.equals("shield_bearer") ? 1.72F : name.equals("crossbowman") ? 2.12F : 1.95F;
        return TYPES.register(name, () -> EntityType.Builder.of(Soldier::new, MobCategory.MONSTER)
            .sized(large?1.65F:.6F,h).eyeHeight(h-.21F).clientTrackingRange(8).build(id(name).toString()));
    }
    static final ModConfigSpec.DoubleValue BOW_RATE;
    static final ModConfigSpec.IntValue LIMIT;
    static final ModConfigSpec SPEC;
    static {
        var b = new ModConfigSpec.Builder();
        LIMIT = b.comment("Basic formations only. Elite armies always deploy their full roster.").defineInRange("waveSize", 16, 1, 16);
        BOW_RATE = b.defineInRange("crossbowDropChance", .05, 0, 1);
        SPEC = b.build();
    }
    public SantalEra(IEventBus bus, ModContainer container) {
        Outpost.register(bus);
        Ashlar.init();
        Standard.BLOCKS.register(bus);
        Standard.ENTITIES.register(bus);
        BoneGear.register();
        Kit.register(bus);
        Patrol.EFFECTS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        SOUNDS.register(bus);
        container.registerConfig(ModConfig.Type.SERVER, SPEC);
        bus.addListener(SantalEra::attributes);
        bus.addListener(Horn::register);
        bus.addListener(Tools::register);
        bus.addListener(SantalEra::placement);
        TABS.register(bus);
        var game = NeoForge.EVENT_BUS;
        game.addListener(Ledger::start);
        game.addListener(Ledger::login);
        game.addListener(Tools::click);
        game.addListener(Orders::before);
        game.addListener(Orders::after);
        game.addListener(Orders::retarget);
        game.addListener(Orders::damage);
        game.addListener(Sunward::tick);
        game.addListener(Watch::tick);
        game.addListener(Repair::anvil);
        game.addListener(Repair::place);
        game.addListener(Repair::take);
        game.addListener(Outpost::trimCanopy);
        game.addListener(Arms::incoming);
        game.addListener(Arms::raised);
        game.addListener(Formation::picked);
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST,Relics::kill);
        game.addListener(Arms::impact);
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST,Arms::essence);
        game.addListener(Arms::poison);
        game.addListener(Arms::immobilize);
        game.addListener(Waves::checkEntry);
        game.addListener(Waves::tick);
        game.addListener(Patrol::expired);
        game.addListener(Horn::preview);
        game.addListener(Waves::commands);
    }
    static void attributes(EntityAttributeCreationEvent e) {
        e.put(PIKET.get(),Soldier.stats(10,.23,0,3));
        e.put(LONGBOWMAN.get(),Soldier.stats(15,.23,0,4));
        e.put(MUSKET.get(),Soldier.stats(30,.21,2,10));
        e.put(KNIGHT.get(),Soldier.stats(30,.22,0,12));
        e.put(STEED.get(),Soldier.stats(50,.315,0,2));
        e.put(SHOOTER.get(), Soldier.stats(20, .23, 2, 2));
        e.put(GUARD.get(), Soldier.stats(30, .16, 0, 2));
        e.put(HUSK.get(), Soldier.stats(15, .23, 0, 2));
        e.put(HEAVY.get(), Soldier.stats(40, .26, 2, 8));
        e.put(BRUTE.get(), Soldier.stats(100,.175,0,10));
        e.put(AXEMAN.get(), Soldier.stats(30,.23,0,5));
    }
    static void placement(RegisterSpawnPlacementsEvent e) {
        for(var t:HOST)e.register(t.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type,l,reason,pos,rng)-> (type!=STEED.get() || rng.nextInt(100)==0 && l.getBlockState(pos.above(2)).isAir()
                    && l.getBlockState(pos.above(3)).isAir()) && Monster.checkMonsterSpawnRules(type,l,reason,pos,rng)
                && l.getBiome(pos).value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap().stream()
                    .anyMatch(s->s.type==EntityType.SKELETON),RegisterSpawnPlacementsEvent.Operation.REPLACE);
        for (var t : java.util.List.of(SHOOTER, GUARD, HUSK, BRUTE, AXEMAN, HEAVY)) {
            e.register(t.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, rng) -> (type!=HEAVY.get() || rng.nextInt(20)==0) && (type!=BRUTE.get() || rng.nextInt(100)==0) && Monster.checkMonsterSpawnRules(type,level,reason,pos,rng)
                    && level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.MONSTER)
                    .unwrap().stream().anyMatch(s -> s.type == EntityType.ZOMBIE),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
    }
}
