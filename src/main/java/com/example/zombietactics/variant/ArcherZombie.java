package com.example.zombietactics.variant;

import com.example.zombietactics.Settings;
import com.example.zombietactics.ZombieTactics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;

public class ArcherZombie extends GearedZombie implements RangedAttackMob {
    private static final int ARROW_CAP = 64;

    private int swapCooldown;

    public ArcherZombie(EntityType<? extends ArcherZombie> type, Level level) {
        super(type, level);
        addTag(ZombieTactics.TAG);
    }

    @Override
    protected void addBehaviourGoals() {
        this.goalSelector.addGoal(2, new ArcherGoal(this));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    public void stockUp(RandomSource random) {
        if (getMainHandItem().isEmpty() && getOffhandItem().isEmpty()) {
            populateDefaultEquipmentSlots(random, level().getCurrentDifficultyAt(blockPosition()));
        }
        addToPack(new ItemStack(Items.ARROW, 16 + random.nextInt(25)));
        ItemStack bow = getMainHandItem();
        if (bow.getItem() instanceof BowItem && bow.isDamageableItem()) {
            bow.setDamageValue((int) (bow.getMaxDamage() * random.nextDouble() * 0.4D));
        }
    }

    @Override
    protected boolean isSupply(ItemStack stack) {
        if (stack.is(ItemTags.ARROWS)) {
            return true;
        }
        ItemStack bow = currentBow();
        return bow.getItem() instanceof ProjectileWeaponItem w && w.getAllSupportedProjectiles().test(stack);
    }

    @Override
    protected int supplyCap() {
        return ARROW_CAP;
    }

    public boolean hasAmmo() {
        return hasSupply();
    }

    private ItemStack currentBow() {
        if (getMainHandItem().getItem() instanceof BowItem) {
            return getMainHandItem();
        }
        return getOffhandItem().getItem() instanceof BowItem ? getOffhandItem() : ItemStack.EMPTY;
    }

    public boolean canShootAtAll() {
        return !currentBow().isEmpty() && hasAmmo();
    }

    public boolean hasMeleeWeapon() {
        return ZombieGear.hasRealWeapon(this);
    }

    public double bowWant(ItemStack candidate) {
        ItemStack cur = currentBow();
        if (cur.isEmpty()) {
            return 6.0D;
        }
        return ZombieGear.durabilityFactor(candidate) > ZombieGear.durabilityFactor(cur) + 0.25D ? 2.0D : 0.0D;
    }

    public ItemStack acceptWeapon(ItemStack stack) {
        ItemStack bow = ItemStack.EMPTY;
        ItemStack melee = ItemStack.EMPTY;
        for (ItemStack h : new ItemStack[] {getMainHandItem(), getOffhandItem()}) {
            if (h.isEmpty()) {
                continue;
            }
            if (h.getItem() instanceof BowItem) {
                bow = h;
            } else {
                melee = h;
            }
        }
        ItemStack old;
        if (stack.getItem() instanceof BowItem) {
            old = bow;
            bow = stack;
        } else {
            old = melee;
            melee = stack;
        }
        stopUsingItem();
        setItemSlot(EquipmentSlot.MAINHAND, bow.isEmpty() ? melee : bow);
        setItemSlot(EquipmentSlot.OFFHAND, bow.isEmpty() ? ItemStack.EMPTY : melee);
        setGuaranteedDrop(EquipmentSlot.MAINHAND);
        setGuaranteedDrop(EquipmentSlot.OFFHAND);
        return old;
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        ItemStack ranged = new ItemStack(Items.BOW);
        ItemStack side = ItemStack.EMPTY;
        ItemStack modded = WeaponPool.roll(random);
        if (!modded.isEmpty()) {
            if (modded.getItem() instanceof BowItem) {
                ranged = modded;
            } else if (!(modded.getItem() instanceof ProjectileWeaponItem)) {
                side = modded;
            }
        }
        if (side.isEmpty() && random.nextDouble() < Settings.archerSidearmChance) {
            side = WeaponPool.rollVanillaMelee(random);
        }
        setItemSlot(EquipmentSlot.MAINHAND, ranged);
        setItemSlot(EquipmentSlot.OFFHAND, side);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (swapCooldown > 0) {
            swapCooldown--;
        }
        ModEntities.dawnCheck(this);
    }

    public boolean hasBow() {
        return getMainHandItem().getItem() instanceof BowItem;
    }

    public void preferWeapon(boolean melee) {
        if (level().isClientSide || swapCooldown > 0) {
            return;
        }
        ItemStack main = getMainHandItem();
        ItemStack off = getOffhandItem();
        boolean swap;
        if (melee) {
            swap = !off.isEmpty() && !(off.getItem() instanceof BowItem)
                    && WeaponPool.damageOf(off) > WeaponPool.damageOf(main);
        } else {
            swap = !(main.getItem() instanceof BowItem) && off.getItem() instanceof BowItem;
        }
        if (swap) {
            stopUsingItem();
            ItemStack a = main.copy();
            ItemStack b = off.copy();
            setItemSlot(EquipmentSlot.MAINHAND, b);
            setItemSlot(EquipmentSlot.OFFHAND, a);
            swapCooldown = 12;
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        ItemStack ammo = takeSupply();
        if (ammo.isEmpty()) {
            return;
        }
        ItemStack weapon = getMainHandItem();
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, ammo, velocity, weapon);
        double dx = target.getX() - getX();
        double dy = target.getY(0.3333333333333333D) - arrow.getY();
        double dz = target.getZ() - getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + horizontal * 0.2D, dz, 1.6F, (float) (14 - level().getDifficulty().getId() * 4));
        playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
        level().addFreshEntity(arrow);
        if (weapon.isDamageableItem()) {
            weapon.hurtAndBreak(1, this, EquipmentSlot.MAINHAND);
        }
    }
}
