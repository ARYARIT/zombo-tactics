package com.example.zombietactics;

import com.example.zombietactics.learning.Evolution;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public class SurvivalGoal extends Goal {
    public static final String SHEARS = "ztShears";
    private final Zombie zombie;
    private int cutting;
    private int boatCooldown;

    public SurvivalGoal(Zombie zombie) {
        this.zombie = zombie;
    }

    public static void rollShears(Zombie z) {
        if (z.level() instanceof ServerLevel sl && z.getRandom().nextDouble() < Evolution.traits(sl).shearsChance()) {
            z.getPersistentData().putInt(SHEARS, 8 + z.getRandom().nextInt(17));
        }
    }

    @Override
    public boolean canUse() {
        return zombie.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (!(zombie.level() instanceof ServerLevel level) || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return;
        }
        if (Settings.cutWebs) {
            cutWeb(level);
        }
        if (Settings.breakBoats) {
            breakBoat(level);
        }
    }

    private BlockPos findWeb(ServerLevel level) {
        AABB box = zombie.getBoundingBox().inflate(0.4).minmax(
                zombie.getBoundingBox().move(zombie.getForward().multiply(0.8, 0.0, 0.8)));
        for (BlockPos p : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            if (level.getBlockState(p).is(Blocks.COBWEB)) {
                return p.immutable();
            }
        }
        return null;
    }

    private void cutWeb(ServerLevel level) {
        if (zombie.tickCount % 2 != 0) {
            return;
        }
        BlockPos web = findWeb(level);
        CompoundTag data = zombie.getPersistentData();
        int shears = data.getInt(SHEARS);
        EquipmentSlot sword = zombie.getMainHandItem().is(ItemTags.SWORDS) ? EquipmentSlot.MAINHAND
                : zombie.getOffhandItem().is(ItemTags.SWORDS) ? EquipmentSlot.OFFHAND : null;
        if (web == null || shears <= 0 && sword == null) {
            cutting = 0;
            return;
        }
        if (cutting % 4 == 0) {
            zombie.swing(InteractionHand.MAIN_HAND);
        }
        if (++cutting < 8) {
            return;
        }
        cutting = 0;
        level.destroyBlock(web, false, zombie);
        if (shears > 0) {
            level.playSound(null, web, SoundEvents.SHEEP_SHEAR, zombie.getSoundSource(), 1.0F, 1.0F);
            data.putInt(SHEARS, shears - 1);
        } else {
            ItemStack s = zombie.getItemBySlot(sword);
            s.hurtAndBreak(2, zombie, sword);
        }
    }

    private void breakBoat(ServerLevel level) {
        if (boatCooldown > 0) {
            boatCooldown--;
            return;
        }
        boatCooldown = 5;
        if (zombie.isPassenger() || Evolution.maturity(Evolution.day(level)) < Evolution.traits(level).boatMaturity()) {
            return;
        }
        for (Boat boat : level.getEntitiesOfClass(Boat.class, zombie.getBoundingBox().inflate(1.2, 0.8, 1.2),
                b -> b.isAlive() && b.getPassengers().stream().anyMatch(e ->
                        e instanceof Player p && !p.isCreative() && !p.isSpectator() || TacticalEvents.isTactical(e)))) {
            zombie.swing(InteractionHand.MAIN_HAND);
            boat.hurt(zombie.damageSources().mobAttack(zombie),
                    (float) Math.max(3.0, zombie.getAttributeValue(Attributes.ATTACK_DAMAGE)));
            boatCooldown = 20;
            return;
        }
    }

    public static void dropShears(Zombie z) {
        int left = z.getPersistentData().getInt(SHEARS);
        if (left > 0) {
            ItemStack s = new ItemStack(Items.SHEARS);
            s.setDamageValue(Math.max(0, s.getMaxDamage() - left));
            z.spawnAtLocation(s);
            z.getPersistentData().remove(SHEARS);
        }
    }
}
