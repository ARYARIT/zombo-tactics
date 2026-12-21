package com.example.zombietactics.variant;

import com.example.zombietactics.Settings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.level.GameRules;

public final class ZombieGear {
    public static final String GEARED_TAG = "zt_geared";

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET};
    private static final Item[][] TIERS = {
            {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
            {Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS},
            {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
            {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
            {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS}};
    private static final double[] TIER_WEIGHT = {40.0D, 12.0D, 22.0D, 20.0D, 6.0D};

    private ZombieGear() {}

    public static void init(Zombie z) {
        if (z.level().isClientSide || z.getTags().contains(GEARED_TAG)) {
            return;
        }
        z.addTag(GEARED_TAG);
        rollArmor(z);
        com.example.zombietactics.SurvivalGoal.rollShears(z);
        if (z instanceof GearedZombie g) {
            g.stockUp(z.getRandom());
        }
    }

    private static int pickTier(RandomSource r) {
        double sum = 0.0D;
        for (double w : TIER_WEIGHT) {
            sum += w;
        }
        double x = r.nextDouble() * sum;
        for (int i = 0; i < TIER_WEIGHT.length; i++) {
            x -= TIER_WEIGHT[i];
            if (x <= 0.0D) {
                return i;
            }
        }
        return 0;
    }

    private static void rollArmor(Zombie z) {
        RandomSource r = z.getRandom();
        if (r.nextDouble() >= Settings.armorChance) {
            return;
        }
        int base = pickTier(r);
        for (int i = 0; i < ARMOR.length; i++) {
            if (!z.getItemBySlot(ARMOR[i]).isEmpty() || r.nextDouble() >= Settings.armorPieceChance) {
                continue;
            }
            int tier = r.nextDouble() < 0.7D ? base : pickTier(r);
            ItemStack piece = new ItemStack(TIERS[tier][i]);
            piece.setDamageValue((int) (piece.getMaxDamage() * (0.05D + r.nextDouble() * 0.55D)));
            z.setItemSlot(ARMOR[i], piece);
        }
    }

    public static double durabilityFactor(ItemStack s) {
        if (!s.isDamageableItem()) {
            return 1.0D;
        }
        double left = 1.0D - (double) s.getDamageValue() / Math.max(1, s.getMaxDamage());
        return left < 0.08D ? 0.3D : 0.55D + 0.45D * left;
    }

    public static EquipmentSlot armorSlot(ItemStack s) {
        Equipable eq = Equipable.get(s);
        if (eq == null) {
            return null;
        }
        EquipmentSlot slot = eq.getEquipmentSlot();
        return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS
                || slot == EquipmentSlot.FEET ? slot : null;
    }

    public static double armorValue(ItemStack s, EquipmentSlot slot) {
        if (s.isEmpty()) {
            return 0.0D;
        }
        double[] v = {0.0D};
        s.getAttributeModifiers().forEach(slot, (attribute, modifier) -> {
            if (attribute.is(Attributes.ARMOR)) {
                v[0] += modifier.amount();
            } else if (attribute.is(Attributes.ARMOR_TOUGHNESS)) {
                v[0] += modifier.amount() * 0.5D;
            }
        });
        return v[0] * durabilityFactor(s);
    }

    public static double meleeScore(ItemStack s) {
        if (s.isEmpty() || s.getItem() instanceof ProjectileWeaponItem) {
            return 0.0D;
        }
        return WeaponPool.damageOf(s) * durabilityFactor(s);
    }

    public static double bestMelee(Zombie z) {
        return Math.max(meleeScore(z.getMainHandItem()), meleeScore(z.getOffhandItem()));
    }

    public static boolean hasRealWeapon(Zombie z) {
        return bestMelee(z) >= 2.0D;
    }

    public static double want(Zombie z, ItemStack s) {
        if (s.isEmpty()) {
            return 0.0D;
        }
        EquipmentSlot slot = armorSlot(s);
        if (slot != null) {
            double now = armorValue(z.getItemBySlot(slot), slot);
            double add = armorValue(s, slot);
            return add > now + 0.5D ? 3.0D + Math.min(4.0D, add - now) * 0.4D : 0.0D;
        }
        if (z instanceof GearedZombie g) {
            double supply = g.supplyWant(s);
            if (supply > 0.0D) {
                return supply;
            }
            if (!g.usesWeapons()) {
                return 0.0D;
            }
        }
        if (z instanceof ArcherZombie a && s.getItem() instanceof BowItem) {
            return a.bowWant(s);
        }
        if (s.getItem() instanceof ProjectileWeaponItem) {
            return 0.0D;
        }
        double cand = meleeScore(s);
        if (cand < 2.5D) {
            return 0.0D;
        }
        double cur = bestMelee(z);
        if (cand <= cur + 0.4D) {
            return 0.0D;
        }
        return (cur < 2.0D ? 5.0D : 2.5D) + Math.min(3.0D, cand - cur) * 0.3D;
    }

    public static boolean needy(Zombie z) {
        if (z instanceof ArcherZombie a) {
            return !a.canShootAtAll() && !hasRealWeapon(z);
        }
        if (z instanceof BomberZombie b) {
            return !b.hasSupply();
        }
        if (z instanceof GearedZombie g && !g.usesWeapons()) {
            return false;
        }
        return !hasRealWeapon(z);
    }

    public static boolean canScavenge(Zombie z) {
        return Settings.scavenge && z.isAlive() && !z.isNoAi() && z.level() instanceof ServerLevel sl
                && sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private static final Map<Zombie, Map<Integer, Long>> UNREACHABLE = new WeakHashMap<>();

    public static void ignore(Zombie z, ItemEntity item) {
        UNREACHABLE.computeIfAbsent(z, k -> new HashMap<>()).put(item.getId(), z.level().getGameTime() + 600L);
    }

    private static boolean ignored(Zombie z, ItemEntity item) {
        Map<Integer, Long> map = UNREACHABLE.get(z);
        return map != null && map.getOrDefault(item.getId(), 0L) > z.level().getGameTime();
    }

    public static void clearIgnored() {
        UNREACHABLE.clear();
    }

    public static ItemEntity findWanted(Zombie z, double range) {
        if (!canScavenge(z)) {
            return null;
        }
        List<ItemEntity> list = z.level().getEntitiesOfClass(ItemEntity.class,
                z.getBoundingBox().inflate(range, Math.min(range, 6.0D), range),
                e -> e.isAlive() && !e.hasPickUpDelay() && !ignored(z, e) && want(z, e.getItem()) > 0.0D);
        ItemEntity best = null;
        double bestScore = -1.0E9D;
        for (ItemEntity e : list) {
            double score = want(z, e.getItem()) * 4.0D - z.distanceTo(e);
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    public static boolean absorb(Zombie z, ItemEntity entity) {
        if (!canScavenge(z) || !entity.isAlive()) {
            return false;
        }
        ItemStack stack = entity.getItem();
        if (stack.isEmpty() || want(z, stack) <= 0.0D) {
            return false;
        }
        EquipmentSlot slot = armorSlot(stack);
        if (slot != null) {
            ItemStack old = z.getItemBySlot(slot);
            z.setItemSlot(slot, stack.copyWithCount(1));
            z.setGuaranteedDrop(slot);
            takeFrom(z, entity, 1);
            throwAway(z, old);
            return true;
        }
        if (z instanceof GearedZombie g && g.supplyRoom(stack) > 0) {
            int n = Math.min(g.supplyRoom(stack), stack.getCount());
            int left = g.addToPack(stack.copyWithCount(n));
            if (n - left > 0) {
                takeFrom(z, entity, n - left);
                return true;
            }
            return false;
        }
        ItemStack one = stack.copyWithCount(1);
        ItemStack old;
        if (z instanceof ArcherZombie a) {
            old = a.acceptWeapon(one);
        } else {
            old = z.getMainHandItem();
            z.setItemSlot(EquipmentSlot.MAINHAND, one);
            z.setGuaranteedDrop(EquipmentSlot.MAINHAND);
        }
        takeFrom(z, entity, 1);
        throwAway(z, old);
        return true;
    }

    private static void takeFrom(Zombie z, ItemEntity e, int n) {
        z.setPersistenceRequired();
        z.take(e, n);
        e.getItem().shrink(n);
        if (e.getItem().isEmpty()) {
            e.discard();
        }
    }

    public static void throwAway(Zombie z, ItemStack old) {
        if (old.isEmpty()) {
            return;
        }
        ItemEntity drop = z.spawnAtLocation(old);
        if (drop != null) {
            drop.setPickUpDelay(100);
        }
    }

    public static void wearWeapon(Zombie z) {
        ItemStack w = z.getMainHandItem();
        if (!w.isEmpty() && w.isDamageableItem()) {
            w.hurtAndBreak(1, z, EquipmentSlot.MAINHAND);
        }
    }

    public static void wearArmor(Zombie z, DamageSource source, float damage) {
        if (damage <= 0.0F || source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            return;
        }
        int per = Math.max(1, (int) (damage / 4.0F));
        for (EquipmentSlot slot : ARMOR) {
            ItemStack s = z.getItemBySlot(slot);
            if (!s.isEmpty() && s.isDamageableItem()) {
                s.hurtAndBreak(per, z, slot);
            }
        }
    }
}
