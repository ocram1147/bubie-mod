package com.bubie.entity.ai;

import com.bubie.entity.BubieEntity;
import com.bubie.entity.JobType;
import com.bubie.entity.Mode;
import com.bubie.entity.Status;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;

import java.util.EnumSet;

/** Short detours around the owner, independent of the station and of FollowOwnerGoal's start distance. */
public final class CompanionGoal extends Goal {
    private final BubieEntity robot;
    private Entity target;
    private LivingEntity owner;
    private int nextScan, steps, retryAt;
    private int skipped = -1;

    public CompanionGoal(BubieEntity robot) {
        this.robot = robot;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    public static boolean ready(BubieEntity robot) {
        return robot.getMode() == Mode.FOLLOW && !robot.runner().isDelivering()
                && robot.hasEnergy() && !robot.jobLocked() && robot.getHealth() > robot.getMaxHealth() * 0.25F;
    }

    private boolean nearby(LivingEntity player, int radius) {
        return player != null && player.isAlive() && !player.isSpectator() && player.level() == robot.level()
                && robot.distanceToSqr(player) <= radius * radius;
    }

    private boolean available(Entity e) {
        return e.isAlive() && (e.getId() != skipped || robot.tickCount >= retryAt);
    }

    private boolean threat(Mob mob, int radius) {
        if (!(mob instanceof Enemy) || mob instanceof Creeper || mob.isInvisible() || !available(mob)
                || mob.isAlliedTo(owner) || owner.isAlliedTo(mob) || robot.isAlliedTo(mob)
                || owner.distanceToSqr(mob) > radius * radius) return false;
        return mob.getTarget() == owner || mob.getTarget() == robot || recentAttacker(mob);
    }

    private boolean recentAttacker(Mob mob) {
        return owner.getLastHurtByMob() == mob && owner.tickCount - owner.getLastHurtByMobTimestamp() < 100;
    }

    private boolean collectible(ItemEntity item) {
        return available(item) && robot.orders().acceptDrop(item.getItem()) && !item.hasPickUpDelay() && owner.distanceToSqr(item) <= 36
                && (item.getTarget() == null || item.getTarget().equals(owner.getUUID()));
    }

    @Override
    public boolean canUse() {
        JobType job = robot.getJob();
        if ((job != JobType.GUARD && job != JobType.COLLECTOR) || robot.tickCount < nextScan || !ready(robot)) return false;
        nextScan = robot.tickCount + (job == JobType.GUARD ? 6 : 10);
        LivingEntity player = robot.getOwner();
        if (!nearby(player, job == JobType.GUARD ? 12 : 4)) return false;
        owner = player;
        target = null;
        double best = Double.MAX_VALUE;
        if (job == JobType.GUARD) {
            for (Mob m : robot.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(12))) {
                if (!threat(m, 12) || !robot.getSensing().hasLineOfSight(m)) continue;
                double score = owner.distanceToSqr(m) + (recentAttacker(m) ? 0 : m.getTarget() == owner ? 200 : 400);
                if (score < best) {
                    target = m;
                    best = score;
                }
            }
        } else if (robot.hasFreeSlot()) {
            for (ItemEntity item : robot.level().getEntitiesOfClass(ItemEntity.class, owner.getBoundingBox().inflate(6))) {
                double d = robot.distanceToSqr(item);
                if (d < best && collectible(item) && robot.hasLineOfSight(item)) {
                    best = d;
                    target = item;
                }
            }
        }
        if (target == null) owner = null;
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        if (!ready(robot) || owner == null || robot.getOwner() != owner || target == null
                || target.level() != robot.level() || !available(target)) return false;
        if (target instanceof Mob m) {
            return robot.getJob() == JobType.GUARD && nearby(owner, 16) && threat(m, 16)
                    && !recentAttackerChange(m);
        }
        return robot.getJob() == JobType.COLLECTOR && nearby(owner, 7) && robot.hasFreeSlot()
                && collectible((ItemEntity) target);
    }

    private boolean recentAttackerChange(Mob current) {
        return owner.getLastHurtByMob() instanceof Mob other && other != current && recentAttacker(other)
                && threat(other, 12) && robot.getSensing().hasLineOfSight(other);
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void start() {
        steps = 0;
        robot.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (target instanceof Mob mob) {
            robot.setStatus(Status.GUARDING);
            if (robot.runner().guardAttack(mob)) {
                steps = 0;
                return;
            }
        } else {
            robot.setStatus(Status.COLLECTING);
            ItemEntity drop = (ItemEntity) target;
            if (BubieEntity.withinGrab(robot, drop)) {
                if (robot.collect(drop)) robot.spendEnergy(1);
                skipTarget();
                return;
            }
        }
        if (steps++ % 10 == 0) robot.getNavigation().moveTo(target, 1.25);
        if (steps >= 80) skipTarget();
    }

    private void skipTarget() {
        skipped = target.getId();
        retryAt = robot.tickCount + 100;
    }

    @Override
    public void stop() {
        robot.getNavigation().stop();
        if (robot.getStatus() == Status.GUARDING || robot.getStatus() == Status.COLLECTING) robot.setStatus(Status.IDLE);
        target = null;
        owner = null;
    }
}
