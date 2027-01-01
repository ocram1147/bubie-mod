package com.bubie.entity.ai;

import com.bubie.entity.BubieEntity;
import com.bubie.entity.JobType;
import com.bubie.entity.Mode;
import com.bubie.entity.Status;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.monster.Monster;

/** Non-guards and critically damaged guards retreat from monsters. */
public class BubieFleeGoal extends AvoidEntityGoal<Monster> {
    private final BubieEntity bubie;

    public BubieFleeGoal(BubieEntity bubie) {
        super(bubie, Monster.class, 6.0F, 1.1, 1.4);
        this.bubie = bubie;
    }

    @Override
    public boolean canUse() {
        // a working Guard stands its ground (it still runs when it is almost broken)
        boolean guarding = bubie.getJob() == JobType.GUARD
                && (bubie.getMode() == Mode.WORK && bubie.getHealth() > bubie.getMaxHealth() * 0.25F
                || CompanionGoal.ready(bubie) && bubie.getOwner() != null);
        // a Dummy is there to be hit: it does not run from monsters either
        return bubie.getMode() != Mode.STAY && !guarding && !bubie.isDummy() && super.canUse();
    }

    @Override
    public void start() {
        super.start();
        bubie.runner().pause();
        bubie.setStatus(Status.FLEEING);
    }

    @Override
    public void stop() {
        super.stop();
        bubie.setStatus(Status.IDLE);
    }
}
