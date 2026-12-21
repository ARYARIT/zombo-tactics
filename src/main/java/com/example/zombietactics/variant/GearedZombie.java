package com.example.zombietactics.variant;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public abstract class GearedZombie extends Zombie {
    private static final int PACK_SIZE = 6;
    private static final String PACK_KEY = "ztPack";

    private NonNullList<ItemStack> pack = NonNullList.withSize(PACK_SIZE, ItemStack.EMPTY);

    protected GearedZombie(EntityType<? extends Zombie> type, Level level) {
        super(type, level);
    }

    public void stockUp(RandomSource random) {}

    public boolean usesWeapons() {
        return true;
    }

    protected boolean isSupply(ItemStack stack) {
        return false;
    }

    protected int supplyCap() {
        return 0;
    }

    public int supplyCount() {
        int n = 0;
        for (ItemStack s : pack) {
            if (!s.isEmpty() && isSupply(s)) {
                n += s.getCount();
            }
        }
        return n;
    }

    public boolean hasSupply() {
        return supplyCount() > 0;
    }

    public int supplyRoom(ItemStack stack) {
        return isSupply(stack) ? Math.max(0, supplyCap() - supplyCount()) : 0;
    }

    public double supplyWant(ItemStack stack) {
        if (supplyRoom(stack) <= 0) {
            return 0.0D;
        }
        return supplyCount() == 0 ? 6.0D : 3.0D;
    }

    public int addToPack(ItemStack in) {
        ItemStack rest = in.copy();
        for (ItemStack slot : pack) {
            if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, rest)) {
                int n = Math.min(rest.getCount(), slot.getMaxStackSize() - slot.getCount());
                if (n > 0) {
                    slot.grow(n);
                    rest.shrink(n);
                }
                if (rest.isEmpty()) {
                    return 0;
                }
            }
        }
        for (int i = 0; i < pack.size(); i++) {
            if (pack.get(i).isEmpty()) {
                pack.set(i, rest.copy());
                return 0;
            }
        }
        return rest.getCount();
    }

    public ItemStack takeSupply() {
        for (ItemStack s : pack) {
            if (!s.isEmpty() && isSupply(s)) {
                return s.split(1);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        CompoundTag p = new CompoundTag();
        ContainerHelper.saveAllItems(p, pack, registryAccess());
        tag.put(PACK_KEY, p);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(PACK_KEY)) {
            pack = NonNullList.withSize(PACK_SIZE, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag.getCompound(PACK_KEY), pack, registryAccess());
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        for (int i = 0; i < pack.size(); i++) {
            ItemStack s = pack.get(i);
            if (s.isEmpty()) {
                continue;
            }
            int n = Math.max(1, (int) Math.round(s.getCount() * (0.4D + getRandom().nextDouble() * 0.3D)));
            spawnAtLocation(s.copyWithCount(Math.min(n, s.getCount())));
            pack.set(i, ItemStack.EMPTY);
        }
    }
}
