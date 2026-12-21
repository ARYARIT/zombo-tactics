package com.example.zombietactics.variant;

import com.example.zombietactics.Settings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;

public final class WeaponPool {
    private record Entry(Item item, double weight) {}

    private static List<Entry> entries;
    private static double total;

    private WeaponPool() {}

    private static double attackDamage(Item item) {
        return damageOf(item.getDefaultInstance());
    }

    public static double damageOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0.0;
        }
        double[] sum = {0.0};
        stack.getAttributeModifiers().forEach(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_DAMAGE)) {
                sum[0] += modifier.amount();
            }
        });
        return sum[0];
    }

    public static ItemStack rollVanillaMelee(RandomSource random) {
        double r = random.nextDouble();
        Item item;
        if (r < 0.25) {
            item = net.minecraft.world.item.Items.WOODEN_SWORD;
        } else if (r < 0.50) {
            item = net.minecraft.world.item.Items.STONE_SWORD;
        } else if (r < 0.65) {
            item = net.minecraft.world.item.Items.IRON_SWORD;
        } else if (r < 0.80) {
            item = net.minecraft.world.item.Items.STONE_AXE;
        } else if (r < 0.95) {
            item = net.minecraft.world.item.Items.IRON_AXE;
        } else {
            item = net.minecraft.world.item.Items.DIAMOND_SWORD;
        }
        return new ItemStack(item);
    }

    private static synchronized void build() {
        if (entries != null) {
            return;
        }
        List<Entry> list = new ArrayList<>();
        double sum = 0.0;
        for (Item item : BuiltInRegistries.ITEM) {
            if ("minecraft".equals(BuiltInRegistries.ITEM.getKey(item).getNamespace())) {
                continue;
            }
            double damage = attackDamage(item);
            boolean ranged = item instanceof ProjectileWeaponItem;
            boolean melee = item instanceof SwordItem || item instanceof AxeItem
                    || (!(item instanceof DiggerItem) && damage >= 4.0);
            if (!ranged && !melee) {
                continue;
            }
            double power = Math.max(1.0, ranged ? Math.max(6.0, damage + 1.0) : damage + 1.0);
            double weight = 1.0 / (power * power);
            list.add(new Entry(item, weight));
            sum += weight;
        }
        entries = list;
        total = sum;
    }

    public static ItemStack roll(RandomSource random) {
        if (random.nextDouble() >= Settings.modWeaponChance) {
            return ItemStack.EMPTY;
        }
        build();
        if (entries.isEmpty()) {
            return ItemStack.EMPTY;
        }
        double r = random.nextDouble() * total;
        for (Entry e : entries) {
            r -= e.weight();
            if (r <= 0.0) {
                return new ItemStack(e.item());
            }
        }
        return new ItemStack(entries.get(entries.size() - 1).item());
    }
}
