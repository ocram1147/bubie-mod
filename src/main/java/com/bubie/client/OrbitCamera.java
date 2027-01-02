package com.bubie.client;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.WorkArea;
import com.bubie.job.WorldTargets;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import javax.annotation.Nullable;

/**
 * The "Show in world" camera: leaves the player's head in a smooth arc, orbits slowly around the Bubie's area, chest
 * and Station, and comes back. Like {@link BubieCam} it borrows the game's camera entity (a client-only Marker that is
 * never added to the world), so it costs the server nothing and works with Sodium and shaders. The pose is set every
 * frame from a continuous clock, so the motion is smooth at any frame rate.
 * <p>
 * Underground there is no room to orbit, so the view is a cutaway: it turns around the Bubie and the camera goes
 * through the rock, which the game does not draw from the inside, leaving the cave open like a doll's house.
 */
@EventBusSubscriber(modid = Bubie.MOD_ID, value = Dist.CLIENT)
public final class OrbitCamera {
    public enum Phase { OFF, OUT, ORBIT, IN }

    /** Field of view while in the view; the click ray is cast with the same value. */
    static final float FOV = 70.0F;
    private static final double OUT_SECONDS = 1.2, IN_SECONDS = 0.9;
    private static final float ORBIT_DEGREES_PER_SECOND = 6.0F, MIN_PITCH = 10.0F, MAX_PITCH = 80.0F, START_PITCH = 35.0F;
    /** Within this distance of the player's eyes the player's own body is hidden (the camera would be inside it). */
    private static final double HIDE_PLAYER_WITHIN = 1.1;
    /** With no sky light and this much above its head, the Bubie is in a cave and not just in a cellar. */
    private static final int CAVE_DEPTH = 8;
    /** The closest the wheel goes; how far a cutaway starts, and how far it may zoom out at least (it must not map the caves all around). */
    private static final float MIN_RADIUS = 4.0F;
    private static final double CUTAWAY_START = 12.0, CUTAWAY_MAX = 24.0;

    /** A Marker whose eye height is the player's, so the game's camera does not ease its height when it switches. */
    private static final class Eye extends Marker {
        private final float eyeHeight;

        Eye(Level level, float eyeHeight) {
            super(EntityType.MARKER, level);
            this.eyeHeight = eyeHeight;
            refreshDimensions();
        }

        @Override
        public EntityDimensions getDimensions(Pose pose) {
            return EntityDimensions.fixed(0.0F, 0.0F).withEyeHeight(eyeHeight);
        }
    }

    /** The clock its animations follow: real time, except while the trailer is being recorded (it follows the video). */
    static java.util.function.LongSupplier clock = System::nanoTime;

    private static Phase phase = Phase.OFF;
    @Nullable
    private static Eye eye;
    @Nullable
    private static BubieEntity bubie;
    private static Vec3 focus = Vec3.ZERO;
    private static float yaw, pitch, radius, maxRadius;
    private static boolean userMoved;
    /** Underground: the camera ignores walls, and {@code wasSmartCull} is the game's culling to give back. */
    private static boolean cutaway, wasSmartCull;
    /** A cutaway's distance this frame: it eases towards the room there is, so turning past a tunnel does not jump. */
    private static float shownRadius;
    private static long phaseStart, lastFrame;
    /** Where the camera is and looks this frame (the eye, not the Marker's feet). */
    private static Vec3 pos = Vec3.ZERO;
    private static float viewYaw, viewPitch;
    /** Where a phase started from (OUT: the player's eyes; IN: wherever the orbit was). */
    private static Vec3 fromPos = Vec3.ZERO;
    private static float fromYaw, fromPitch;
    private static boolean wasGuiHidden;
    @Nullable
    private static CameraType wasCameraType;
    private static float startHealth;
    @Nullable
    private static BlockPos hovered;
    private static int hoveredKind = -1;

    private OrbitCamera() {
    }

    public static boolean isActive() {
        return phase != Phase.OFF;
    }

    public static Phase phase() {
        return phase;
    }

    @Nullable
    public static BubieEntity bubie() {
        return bubie;
    }

    /** The block under the mouse, or null. */
    @Nullable
    public static BlockPos hovered() {
        return hovered;
    }

    /** {@link WorldTargets#CHEST}, {@link WorldTargets#HOME} or -1 for a block that is neither. */
    public static int hoveredKind() {
        return hoveredKind;
    }

    /** Whether the server would take a click now: the same 12 blocks as the menu's buttons. */
    public static boolean inReach() {
        Minecraft mc = Minecraft.getInstance();
        return bubie != null && mc.player != null && bubie.distanceToSqr(mc.player) <= 12 * 12;
    }

    // ---------------------------------------------------------------- start / leave / stop

    public static void start(BubieEntity target) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || isActive()) return;
        BubieCam.stop();
        bubie = target;

        AABB box = target.getBoundingBox().minmax(player.getBoundingBox());
        WorkArea area = target.getWorkArea();
        if (area != null) box = box.minmax(area.box());
        if (target.getChest() != null) box = box.minmax(new AABB(target.getChest()));
        if (target.getHome() != null) box = box.minmax(new AABB(target.getHome()));
        cutaway = underground(mc.level, target);
        // the middle of an area is often in another cave, or in the rock between two: stay with the Bubie
        focus = cutaway ? target.getEyePosition() : clearOfBlocks(mc.level, box.getCenter());

        double reach = mc.options.getEffectiveRenderDistance() * 16 * 0.6;
        maxRadius = (float) Math.max(10.0, reach);
        double diagonal = Math.sqrt(box.getXsize() * box.getXsize() + box.getYsize() * box.getYsize() + box.getZsize() * box.getZsize());
        if (cutaway) maxRadius = (float) Math.min(maxRadius, Math.max(CUTAWAY_MAX, diagonal * 1.2));
        radius = (float) Mth.clamp(cutaway ? Math.min(CUTAWAY_START, diagonal * 0.9) : diagonal * 0.9, 8.0, maxRadius);
        yaw = player.getYRot();
        pitch = START_PITCH;
        shownRadius = cutaway ? cutawayRoom(mc.level) : radius;
        userMoved = false;

        fromPos = player.getEyePosition();
        fromYaw = player.getYRot();
        fromPitch = player.getXRot();
        pos = fromPos;
        viewYaw = fromYaw;
        viewPitch = fromPitch;

        eye = new Eye(mc.level, player.getEyeHeight());
        place();
        wasGuiHidden = mc.options.hideGui;
        mc.options.hideGui = true;
        wasCameraType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(eye);
        wasSmartCull = mc.smartCull;
        if (cutaway) mc.smartCull = false; // from inside the rock nothing would be "visible"
        target.viewOutline = cutaway;
        startHealth = player.getHealth();
        target.previewUntil = Long.MAX_VALUE;
        hovered = null;
        hoveredKind = -1;
        phase = Phase.OUT;
        phaseStart = lastFrame = clock.getAsLong();
    }

    /** Esc: fly back to the player's eyes. Pressed again while flying back, it ends at once. */
    public static void leave() {
        if (phase == Phase.OUT || phase == Phase.ORBIT) {
            fromPos = pos;
            fromYaw = viewYaw;
            fromPitch = viewPitch;
            hovered = null;
            hoveredKind = -1;
            phase = Phase.IN;
            phaseStart = clock.getAsLong();
        } else {
            stop();
        }
    }

    /** Gives the player back their own eyes. Safe to call at any time. */
    public static void stop() {
        if (phase == Phase.OFF) return;
        phase = Phase.OFF;
        Minecraft mc = Minecraft.getInstance();
        mc.options.hideGui = wasGuiHidden;
        if (wasCameraType != null) mc.options.setCameraType(wasCameraType);
        wasCameraType = null;
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (cutaway) mc.smartCull = wasSmartCull;
        cutaway = false;
        if (bubie != null) bubie.viewOutline = false;
        if (bubie != null && mc.level != null) bubie.previewUntil = mc.level.getGameTime() + 60;
        bubie = null;
        eye = null;
        hovered = null;
        hoveredKind = -1;
    }

    // ---------------------------------------------------------------- input from the screen

    public static void rotate(double dx, double dy) {
        if (phase != Phase.ORBIT && phase != Phase.OUT) return;
        yaw += (float) dx * 0.4F;
        pitch = Mth.clamp(pitch + (float) dy * 0.3F, MIN_PITCH, MAX_PITCH);
        userMoved = true;
    }

    /** Stops the slow turn, so the ground stays put under the mouse (while an area is being drawn). */
    public static void hold() {
        userMoved = true;
    }

    public static void zoom(double scroll) {
        if (phase != Phase.ORBIT && phase != Phase.OUT) return;
        // against a wall the camera is closer than asked: the wheel goes on from where it is, so every notch shows
        double from = phase == Phase.ORBIT ? Math.min(radius, Math.max(MIN_RADIUS, pos.distanceTo(focus))) : radius;
        radius = (float) Mth.clamp(from * (1.0 - scroll * 0.1), MIN_RADIUS, maxRadius);
        userMoved = true;
    }

    /**
     * Casts a ray from the camera through the mouse ({@code mx, my} in a {@code w × h} screen) and remembers the block
     * it hits, and whether that block could be the chest or the home. The server checks the choice again.
     */
    public static void pick(double mx, double my, int w, int h) {
        hovered = null;
        hoveredKind = -1;
        Minecraft mc = Minecraft.getInstance();
        if (phase != Phase.ORBIT || mc.level == null || eye == null || w <= 0 || h <= 0) return;
        double ndcX = 2.0 * mx / w - 1.0, ndcY = 1.0 - 2.0 * my / h;
        double tan = Math.tan(Math.toRadians(FOV) / 2.0), aspect = w / (double) h;
        Vec3 forward = Vec3.directionFromRotation(viewPitch, viewYaw);
        Vec3 right = Vec3.directionFromRotation(0.0F, viewYaw + 90.0F);
        // forward × up is the screen's right; in Minecraft that is the direction of yaw + 90°
        Vec3 up = right.cross(forward).normalize();
        Vec3 dir = forward.add(right.scale(ndcX * tan * aspect)).add(up.scale(ndcY * tan)).normalize();
        Vec3 end = pos.add(dir.scale(Math.max(32.0, radius * 3.0)));
        Vec3 from = cutaway ? outOfRock(mc.level, pos, dir, pos.distanceTo(end)) : pos;
        if (from == null) return;
        BlockHitResult hit = mc.level.clip(new ClipContext(from, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, eye));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos at = hit.getBlockPos();
        hovered = at;
        if (mc.level.getBlockState(at).is(Bubie.STATION.get())) {
            hoveredKind = WorldTargets.HOME;
        } else if (mc.level.getCapability(Capabilities.ItemHandler.BLOCK, at, null) != null
                || mc.level.getBlockEntity(at) instanceof Container) {
            hoveredKind = WorldTargets.CHEST;
        }
    }

    // ---------------------------------------------------------------- every frame

    @SubscribeEvent
    static void onFrame(RenderFrameEvent.Pre event) {
        if (phase == Phase.OFF || eye == null) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            stop();
            return;
        }
        long now = clock.getAsLong();
        double dt = Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now;
        double elapsed = (now - phaseStart) / 1.0E9;
        if (cutaway) shownRadius += (float) ((cutawayRoom(mc.level) - shownRadius) * Math.min(1.0, dt * 8.0));

        switch (phase) {
            case OUT -> {
                double t = Math.min(1.0, elapsed / OUT_SECONDS);
                fly(fromPos, fromYaw, fromPitch, orbitPos(), yaw, pitch, t);
                if (t >= 1.0) phase = Phase.ORBIT;
            }
            case ORBIT -> {
                if (!userMoved) yaw += (float) (ORBIT_DEGREES_PER_SECOND * dt);
                pos = orbitPos();
                viewYaw = yaw;
                viewPitch = pitch;
            }
            case IN -> {
                float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
                double t = Math.min(1.0, elapsed / IN_SECONDS);
                fly(fromPos, fromYaw, fromPitch, player.getEyePosition(partial), player.getYRot(), player.getXRot(), t);
                if (t >= 1.0) {
                    stop();
                    return;
                }
            }
            default -> {
            }
        }
        place();
    }

    /** One step of a flight between two poses: eased, along an arc that rises in the middle. */
    private static void fly(Vec3 from, float fromY, float fromP, Vec3 to, float toY, float toP, double t) {
        double e = t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
        double lift = Math.sin(Math.PI * e) * Math.max(1.5, from.distanceTo(to) * 0.2);
        pos = from.lerp(to, e).add(0.0, lift, 0.0);
        viewYaw = fromY + Mth.wrapDegrees(toY - fromY) * (float) e;
        viewPitch = Mth.lerp((float) e, fromP, toP);
    }

    /** The orbit point for the current yaw, pitch and radius, pulled in front of any block between it and the focus. */
    private static Vec3 orbitPos() {
        Vec3 want = focus.subtract(Vec3.directionFromRotation(pitch, yaw).scale(cutaway ? shownRadius : radius));
        Minecraft mc = Minecraft.getInstance();
        if (cutaway || mc.level == null || eye == null) return want;
        BlockHitResult hit = mc.level.clip(new ClipContext(focus, want, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, eye));
        if (hit.getType() != HitResult.Type.BLOCK) return want;
        Vec3 back = hit.getLocation().subtract(focus);
        double length = back.length();
        return length < 1.0 ? focus : focus.add(back.scale((length - 0.5) / length));
    }

    /**
     * How far back a cutaway can go: through the rock, but not out into the next open space (another cave, the surface),
     * whose floor would cover the one on show.
     */
    private static float cutawayRoom(Level level) {
        Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-1.0);
        boolean rock = false;
        for (float d = 0.0F; d < radius; d += 0.25F) {
            BlockPos at = BlockPos.containing(focus.add(back.scale(d)));
            boolean solid = level.getBlockState(at).isSolidRender(level, at);
            if (rock && !solid && d > MIN_RADIUS) return Math.max(MIN_RADIUS, d - 0.5F);
            rock = solid;
        }
        return radius;
    }

    private static boolean underground(Level level, BubieEntity target) {
        BlockPos head = BlockPos.containing(target.getEyePosition());
        return level.getBrightness(LightLayer.SKY, head) == 0
                && level.getHeight(Heightmap.Types.MOTION_BLOCKING, head.getX(), head.getZ()) - head.getY() > CAVE_DEPTH;
    }

    /** Where a ray that starts inside the rock first comes out of it: what is on show in a cutaway. Null if it never does. */
    @Nullable
    private static Vec3 outOfRock(Level level, Vec3 from, Vec3 dir, double length) {
        for (double d = 0; d < length; d += 0.1) {
            Vec3 p = from.add(dir.scale(d));
            BlockPos at = BlockPos.containing(p);
            if (!level.getBlockState(at).isSolidRender(level, at)) return p;
        }
        return null;
    }

    /** Moves the focus up out of solid ground (the middle of a quarry's box is often underground). */
    private static Vec3 clearOfBlocks(Level level, Vec3 at) {
        Vec3 p = at;
        for (int i = 0; i < 48 && !level.getBlockState(BlockPos.containing(p)).getCollisionShape(level, BlockPos.containing(p)).isEmpty(); i++) {
            p = p.add(0.0, 1.0, 0.0);
        }
        return p;
    }

    /** Puts the Marker where the camera should be: no interpolation, the pose is already this frame's. */
    private static void place() {
        if (eye == null) return;
        double y = pos.y - eye.getEyeHeight();
        eye.setPos(pos.x, y, pos.z);
        eye.xo = eye.xOld = pos.x;
        eye.yo = eye.yOld = y;
        eye.zo = eye.zOld = pos.z;
        eye.setYRot(viewYaw);
        eye.setXRot(viewPitch);
        eye.yRotO = viewYaw;
        eye.xRotO = viewPitch;
    }

    // ---------------------------------------------------------------- game hooks

    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        if (phase != Phase.OFF) event.setFOV(FOV);
    }

    /** Hides the player's own body while the camera is still inside or right behind its head. */
    @SubscribeEvent
    static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (phase == Phase.OFF) return;
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() == mc.player && pos.distanceToSqr(mc.player.getEyePosition()) < HIDE_PLAYER_WITHIN * HIDE_PLAYER_WITHIN) {
            event.setCanceled(true);
        }
    }

    /**
     * Ends the view on damage, on a dimension change or when the Bubie is gone. A Bubie that walks more than 12 blocks
     * away keeps being shown; the screen then asks the player to come closer before a click counts.
     */
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (phase == Phase.OFF) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        BubieEntity b = bubie;
        if (player == null || mc.level == null || eye == null || eye.level() != mc.level || b == null || b.isRemoved()
                || b.level() != mc.level || player.getHealth() < startHealth) {
            stop();
            return;
        }
        startHealth = player.getHealth();
        b.previewUntil = Long.MAX_VALUE;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        stop();
    }
}
