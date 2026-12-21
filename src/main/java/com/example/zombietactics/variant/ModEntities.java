package com.example.zombietactics.variant;

import com.example.zombietactics.Settings;
import com.example.zombietactics.ZombieTactics;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ZombieTactics.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ZombieTactics.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<TacticalZombie>> TACTICAL =
            ENTITY_TYPES.register("tactical_zombie", () -> EntityType.Builder.of(TacticalZombie::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).clientTrackingRange(8).build("tactical_zombie"));
    public static final DeferredHolder<EntityType<?>, EntityType<ArcherZombie>> ARCHER =
            ENTITY_TYPES.register("archer_zombie", () -> EntityType.Builder.of(ArcherZombie::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).clientTrackingRange(8).build("archer_zombie"));
    public static final DeferredHolder<EntityType<?>, EntityType<BomberZombie>> BOMBER =
            ENTITY_TYPES.register("bomber_zombie", () -> EntityType.Builder.of(BomberZombie::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).clientTrackingRange(8).build("bomber_zombie"));
    public static final DeferredHolder<EntityType<?>, EntityType<SuicideZombie>> SUICIDE =
            ENTITY_TYPES.register("suicide_zombie", () -> EntityType.Builder.of(SuicideZombie::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).clientTrackingRange(8).build("suicide_zombie"));
    public static final DeferredHolder<EntityType<?>, EntityType<ClimberZombie>> CLIMBER =
            ENTITY_TYPES.register("climber_zombie", () -> EntityType.Builder.of(ClimberZombie::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).clientTrackingRange(8).build("climber_zombie"));

    public static final DeferredItem<Item> TACTICAL_EGG = ITEMS.register("tactical_zombie_spawn_egg",
            () -> new DeferredSpawnEggItem(TACTICAL, 0x00AFA8, 0x799C45, new Item.Properties()));
    public static final DeferredItem<Item> ARCHER_EGG = ITEMS.register("archer_zombie_spawn_egg",
            () -> new DeferredSpawnEggItem(ARCHER, 0x5E7F4A, 0x8B5A2B, new Item.Properties()));
    public static final DeferredItem<Item> BOMBER_EGG = ITEMS.register("bomber_zombie_spawn_egg",
            () -> new DeferredSpawnEggItem(BOMBER, 0x5E7F4A, 0xC0392B, new Item.Properties()));
    public static final DeferredItem<Item> SUICIDE_EGG = ITEMS.register("suicide_zombie_spawn_egg",
            () -> new DeferredSpawnEggItem(SUICIDE, 0x5E7F4A, 0xE8C547, new Item.Properties()));
    public static final DeferredItem<Item> CLIMBER_EGG = ITEMS.register("climber_zombie_spawn_egg",
            () -> new DeferredSpawnEggItem(CLIMBER, 0x5E7F4A, 0x6C7A89, new Item.Properties()));

    private ModEntities() {}

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(TACTICAL.get(), Zombie.createAttributes().build());
        event.put(ARCHER.get(), Zombie.createAttributes().build());
        event.put(BOMBER.get(), Zombie.createAttributes().build());
        event.put(SUICIDE.get(), SuicideZombie.attributes().build());
        event.put(CLIMBER.get(), Zombie.createAttributes().build());
    }

    public static void onTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(TACTICAL_EGG.get());
            event.accept(ARCHER_EGG.get());
            event.accept(BOMBER_EGG.get());
            event.accept(SUICIDE_EGG.get());
            event.accept(CLIMBER_EGG.get());
        }
    }

    public static boolean isVariant(EntityType<?> type) {
        return type == TACTICAL.get() || type == ARCHER.get() || type == BOMBER.get() || type == SUICIDE.get()
                || type == CLIMBER.get();
    }

    public static void dawnCheck(Zombie z) {
        if (z.level().isClientSide || !Settings.variantsNightOnly || z.tickCount % 40 != 0
                || z.isPersistenceRequired() || z.getTarget() != null || TacticsUtil.isNight(z.level())) {
            return;
        }
        if (z.level().getNearestPlayer(z, 24.0D) == null) {
            z.discard();
        }
    }

    public static double W_ARCHER = 16.5;
    public static double W_CLIMBER = 11.0;
    public static double W_SUICIDE = 9.0;
    public static double W_BOMBER = 6.0;
    private static double specialSum() {
        return W_ARCHER + W_CLIMBER + W_SUICIDE + W_BOMBER;
    }

    public static EntityType<? extends Zombie> randomType(RandomSource random, boolean variantsAllowed, int day) {
        if (!variantsAllowed) {
            return EntityType.ZOMBIE;
        }
        double wa = W_ARCHER * com.example.zombietactics.learning.Evolution.unlockRamp(day,
                com.example.zombietactics.learning.Evolution.UNLOCK_ARCHER);
        double wc = W_CLIMBER * com.example.zombietactics.learning.Evolution.unlockRamp(day,
                com.example.zombietactics.learning.Evolution.UNLOCK_CLIMBER);
        double ws = W_SUICIDE * com.example.zombietactics.learning.Evolution.unlockRamp(day,
                com.example.zombietactics.learning.Evolution.UNLOCK_SUICIDE);
        double wb = W_BOMBER * com.example.zombietactics.learning.Evolution.unlockRamp(day,
                com.example.zombietactics.learning.Evolution.UNLOCK_BOMBER);
        double sum = wa + wc + ws + wb;
        if (sum <= 0.0 || random.nextDouble() >= Settings.variantChance * sum / specialSum()) {
            return EntityType.ZOMBIE;
        }
        double r = random.nextDouble() * sum;
        if ((r -= wa) < 0.0) {
            return ARCHER.get();
        }
        if ((r -= wc) < 0.0) {
            return CLIMBER.get();
        }
        if ((r -= ws) < 0.0) {
            return SUICIDE.get();
        }
        return BOMBER.get();
    }

    public static EntityType<? extends Zombie> randomType(RandomSource random, boolean variantsAllowed) {
        if (!variantsAllowed || specialSum() <= 0.0 || random.nextDouble() >= Settings.variantChance) {
            return EntityType.ZOMBIE;
        }
        double r = random.nextDouble() * specialSum();
        if ((r -= W_ARCHER) < 0.0) {
            return ARCHER.get();
        }
        if ((r -= W_CLIMBER) < 0.0) {
            return CLIMBER.get();
        }
        if ((r -= W_SUICIDE) < 0.0) {
            return SUICIDE.get();
        }
        return BOMBER.get();
    }
}
