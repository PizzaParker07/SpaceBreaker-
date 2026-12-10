package com.pizzaparker07.spacebreaker.content.spaceflight;

import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.BodyAdapter;
import com.pizzaparker07.spacebreaker.core.astro.BodyLook;
import com.pizzaparker07.spacebreaker.core.astro.BodySystem;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipFlight;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import com.pizzaparker07.spacebreaker.core.astro.flight.SurfacePoint;
import com.pizzaparker07.spacebreaker.core.body.Bodies;
import com.pizzaparker07.spacebreaker.core.body.CelestialBody;
import com.pizzaparker07.spacebreaker.core.env.Environment;
import com.pizzaparker07.spacebreaker.core.env.PressurizedVehicle;
import com.pizzaparker07.spacebreaker.core.env.TetherAnchor;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A small crewed spacecraft that flies freely. It has three ways of moving, by where it is:
 * <ul>
 *     <li><b>scene</b>: in the Earth–Moon travel scene, on a real-scale orbit (state in metres relative to Earth, the
 *     pull of Earth and the Moon), drawn at the scene's compressed scale. Time warp, flight assist.</li>
 *     <li><b>surface</b>: on a world, flown with Minecraft physics at 1 block = 1 m under the world's gravity.</li>
 *     <li><b>pocket</b>: in a station's orbit pocket, zero-g, for docking and EVA.</li>
 * </ul>
 * The server flies the craft from the pilot's inputs; the pilot's client only shows it. Hand-overs between the three
 * cost the honest Δv ({@link ShipRules}).
 */
public class ShipEntity extends Entity implements PressurizedVehicle, TetherAnchor, software.bernie.geckolib.animatable.GeoEntity {
    public static final int SCENE = 0;
    public static final int SURFACE = 1;
    public static final int POCKET = 2;

    /** Default craft: a small lander-capable ship (kg, N, s). The shipyard sets its own figures with {@link #setSpec}. */
    public static final double DEFAULT_DRY = 5_000;
    public static final double DEFAULT_PROPELLANT = 32_000;
    public static final double DEFAULT_THRUST = 120_000;
    public static final double DEFAULT_ISP = 450;
    /** Attitude thrusters, share of the main engine. */
    public static final double RCS_SHARE = 0.1;
    /** Distance from the pocket's origin past which an undocked craft leaves for the travel scene, blocks. */
    public static final double POCKET_EXIT = 256;
    /** From here the HUD offers the way out (the pocket key), blocks from the pocket origin. */
    public static final double POCKET_EDGE = 200;
    /** From here a soft wall eases the craft back; it can never pass {@link #POCKET_EXIT} on its own, blocks. */
    public static final double POCKET_WALL = 225;
    /** Where a craft entering a pocket appears (and faces the origin from). */
    public static final Vec3 POCKET_ARRIVAL = new Vec3(0, 160, 120);
    /** Altitude of a station's orbit (the pocket's), m. */
    public static final double STATION_ALTITUDE = 400_000;
    /** Surface map scale for landing spots: blocks per degree of longitude. */
    public static final double BLOCKS_PER_DEGREE = 100;
    /** Hand-over height above a world's build limit when landing, blocks. */
    public static final int LANDING_HEIGHT = 40;
    /** Height above a world's build limit at which a climbing craft reaches orbit, blocks. */
    public static final int TAKEOFF_HEIGHT = 64;
    /** Fall speed under parachutes on a world with air, blocks per tick. */
    public static final double CHUTE_SPEED = 0.4;
    /** Seconds of simulated time beyond which one tick's step is cut short (a lag spike or a long unload). */
    public static final double MAX_TICK_SECONDS = 600;

    private static final double TICK = 0.05;
    private static final double G0 = 9.80665;

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BURNING = SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.BOOLEAN);
    /** The hull's part list from a shipyard design (part ids, comma separated); empty for the standard hull. */
    private static final EntityDataAccessor<String> LAYOUT = SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.STRING);
    /** The shipyard's design data (parts, variants, paint...), opaque to the craft; for the hull renderer. */
    private static final EntityDataAccessor<CompoundTag> DESIGN = SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.COMPOUND_TAG);
    /** Hull size {length, width, height} and engine nozzles, blocks, in the craft's frame. */
    private static final EntityDataAccessor<CompoundTag> HULL = SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.COMPOUND_TAG);
    /** Main engine throttle 0..1 (for the plumes and the engine glow). */
    private static final EntityDataAccessor<Float> THROTTLE = SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.FLOAT);
    /** Largest hull a shipyard can build, blocks (Berths.MAX_LENGTH, MAX_WIDTH, MAX_HEIGHT). */
    public static final float MAX_LENGTH = 29, MAX_WIDTH = 13, MAX_HEIGHT = 13;
    /** The standard hull's size, blocks. */
    public static final float STANDARD_LENGTH = 9, STANDARD_WIDTH = 4, STANDARD_HEIGHT = 3;
    /** Landing gear comes down this close to the ground on a surface, blocks. */
    public static final double GEAR_HEIGHT = 40;

    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache geoCache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    private double dry = DEFAULT_DRY;
    private double propellant = DEFAULT_PROPELLANT;
    private double fullPropellant = DEFAULT_PROPELLANT;
    private double thrust = DEFAULT_THRUST;
    private double isp = DEFAULT_ISP;
    private boolean assist = true;
    /** Scene state relative to the scene's central body (ecliptic, m and m/s); null until placed. */
    @Nullable
    private StateVector rel;
    private double lastTime = Double.NaN;
    private int warnCooldown;
    /** Set while the craft moves its own crew (a hand-over), so the dismount guard lets them go. */
    private boolean moving;

    /** Collision segments along a long hull, three ahead of the middle box and three behind it. */
    public static final int SEGMENTS_PER_END = 3;
    private final ShipPart[] parts = new ShipPart[SEGMENTS_PER_END * 2];

    public ShipEntity(EntityType<? extends ShipEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
        for (int i = 0; i < parts.length; i++) {
            parts[i] = new ShipPart(this);
        }
        // the segments' ids follow the craft's (they have no packets of their own)
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < parts.length; i++) {
            parts[i].setId(id + i + 1);
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        return parts;
    }

    /** The collision segments in use (none for a hull no longer than it is wide). */
    public List<ShipPart> activeParts() {
        List<ShipPart> out = new ArrayList<>();
        for (ShipPart p : parts) {
            if (p.active()) {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * Places and sizes the segments for the hull's length and heading: the middle box is width × width, and the rest of
     * the length is split into {@link #SEGMENTS_PER_END} square boxes at each end.
     */
    private void placeParts() {
        float w = getBbWidth(), h = getBbHeight();
        // only a designed hull with a size gets segments: the standard hull collides exactly as it always has
        float extra = entityData.get(HULL).contains("l") ? (hullLength() - w) / 2 : 0;
        float seg = extra > 0.05F ? extra / SEGMENTS_PER_END : 0;
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        for (int i = 0; i < parts.length; i++) {
            ShipPart p = parts[i];
            p.resize(seg, seg > 0 ? h : 0);
            int k = i % SEGMENTS_PER_END;
            double side = i < SEGMENTS_PER_END ? 1 : -1;
            double along = seg > 0 ? side * (w / 2 + (k + 0.5) * seg) : 0;
            p.xo = p.getX();
            p.yo = p.getY();
            p.zo = p.getZ();
            p.setPos(getX() + fx * along, getY(), getZ() + fz * along);
        }
    }

    /** The craft's own segments never block it. */
    @Override
    public boolean canCollideWith(Entity other) {
        return !(other instanceof ShipPart part && part.getParent() == this) && super.canCollideWith(other);
    }

    /**
     * Movement that the hull's ends would allow too: each segment in use is swept through the blocks like the craft's
     * own box, and the move is cut to what all of them can make (a long nose stops at a wall).
     */
    private Vec3 limitByParts(Vec3 v) {
        Vec3 out = v;
        for (ShipPart p : activeParts()) {
            Vec3 allowed = Entity.collideBoundingBox(this, v, p.getBoundingBox(), level(), List.of());
            out = new Vec3(Math.abs(allowed.x) < Math.abs(out.x) ? allowed.x : out.x,
                    Math.abs(allowed.y) < Math.abs(out.y) ? allowed.y : out.y,
                    Math.abs(allowed.z) < Math.abs(out.z) ? allowed.z : out.z);
        }
        return out;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(MODE, SURFACE).define(BURNING, false).define(LAYOUT, "").define(DESIGN, new CompoundTag())
                .define(HULL, new CompoundTag()).define(THROTTLE, 0F);
    }

    // ------------------------------------------------------------------ state

    public int mode() {
        return entityData.get(MODE);
    }

    private void setMode(int mode) {
        entityData.set(MODE, mode);
    }

    public boolean burning() {
        return entityData.get(BURNING);
    }

    public double mass() {
        return dry + propellant;
    }

    public double propellant() {
        return propellant;
    }

    /** What the tanks hold when full, kg (for refuelling). */
    public double propellantCapacity() {
        return fullPropellant;
    }

    public void setPropellant(double kg) {
        propellant = Mth.clamp(kg, 0, fullPropellant);
    }

    public double deltaV() {
        return ShipRules.deltaVLeft(dry, propellant, isp);
    }

    public double deltaVMax() {
        return ShipRules.deltaVLeft(dry, fullPropellant, isp);
    }

    public boolean assist() {
        return assist;
    }

    /** The craft's figures, from a shipyard design: dry mass (kg), full propellant (kg), thrust (N), Isp (s). Fills the tanks. */
    public void setSpec(double dryKg, double propellantKg, double thrustN, double ispS) {
        dry = Math.max(1, dryKg);
        fullPropellant = Math.max(0, propellantKg);
        propellant = fullPropellant;
        thrust = Math.max(0, thrustN);
        isp = Math.max(1, ispS);
    }

    /**
     * The hull built from a shipyard design: its parts in order from the nose (ids of the shipyard's parts). The client
     * hands them to a hull renderer if one is registered (client/spaceflight ShipRenderer.setHullRenderer); empty
     * means the standard hull.
     */
    public void setLayout(List<ResourceLocation> parts) {
        entityData.set(LAYOUT, String.join(",", parts.stream().map(ResourceLocation::toString).toList()));
    }

    public List<ResourceLocation> layout() {
        String s = entityData.get(LAYOUT);
        if (s.isEmpty()) {
            return List.of();
        }
        List<ResourceLocation> out = new ArrayList<>();
        for (String id : s.split(",")) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null) {
                out.add(rl);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ shipyard design hooks

    /** The shipyard's design data, synced to clients and saved; the craft does not read it. */
    public void setDesignTag(CompoundTag tag) {
        entityData.set(DESIGN, tag.copy());
    }

    public CompoundTag designTag() {
        return entityData.get(DESIGN);
    }

    /**
     * The hull's size, blocks (clamped to the shipyard's limits). Minecraft's hitboxes are square across, so the
     * craft's box is width × height; the length sets the drawing bounds and the third-person camera.
     */
    public void setHullSize(float length, float width, float height) {
        CompoundTag t = entityData.get(HULL).copy();
        t.putFloat("l", Mth.clamp(length, 1, MAX_LENGTH));
        t.putFloat("w", Mth.clamp(width, 1, MAX_WIDTH));
        t.putFloat("h", Mth.clamp(height, 1, MAX_HEIGHT));
        entityData.set(HULL, t);
        refreshDimensions();
        placeParts();
    }

    public float hullLength() {
        CompoundTag t = entityData.get(HULL);
        return t.contains("l") ? t.getFloat("l") : STANDARD_LENGTH;
    }

    public float hullWidth() {
        CompoundTag t = entityData.get(HULL);
        return t.contains("w") ? t.getFloat("w") : STANDARD_WIDTH;
    }

    public float hullHeight() {
        CompoundTag t = entityData.get(HULL);
        return t.contains("h") ? t.getFloat("h") : STANDARD_HEIGHT;
    }

    /** An engine bell's exit in the craft's frame (feet at the origin, nose +z), blocks; dir is where the plume goes. */
    public record Nozzle(Vec3 pos, Vec3 dir, float scale) {
        public Nozzle(Vec3 pos) {
            this(pos, new Vec3(0, 0, -1), 1F);
        }
    }

    /** The engine bells of a designed hull; the plumes come out of these. */
    public void setNozzles(List<Nozzle> nozzles) {
        CompoundTag t = entityData.get(HULL).copy();
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (Nozzle n : nozzles) {
            CompoundTag c = vec(n.pos());
            c.put("d", vec(n.dir()));
            c.putFloat("s", n.scale());
            list.add(c);
        }
        t.put("nozzles", list);
        entityData.set(HULL, t);
    }

    public List<Nozzle> nozzles() {
        net.minecraft.nbt.ListTag list = entityData.get(HULL).getList("nozzles", net.minecraft.nbt.Tag.TAG_COMPOUND);
        List<Nozzle> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            Vec3 d = c.contains("d") ? vec(c.getCompound("d")) : new Vec3(0, 0, -1);
            out.add(new Nozzle(vec(c), d.lengthSqr() < 1e-9 ? new Vec3(0, 0, -1) : d.normalize(), c.contains("s") ? c.getFloat("s") : 1F));
        }
        return out;
    }

    /** Crew seats of a designed hull (from its cockpit part), craft frame, blocks; the standard hull's two otherwise. */
    public void setSeats(List<Vec3> seats) {
        CompoundTag t = entityData.get(HULL).copy();
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        seats.forEach(v -> list.add(vec(v)));
        t.put("seats", list);
        entityData.set(HULL, t);
    }

    public List<Vec3> seats() {
        net.minecraft.nbt.ListTag list = entityData.get(HULL).getList("seats", net.minecraft.nbt.Tag.TAG_COMPOUND);
        if (list.isEmpty()) {
            return STANDARD_SEATS;
        }
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            out.add(vec(list.getCompound(i)));
        }
        return out;
    }

    /** Side by side in the standard hull's capsule, ahead of the craft's middle. */
    public static final List<Vec3> STANDARD_SEATS = List.of(new Vec3(0.4, 0.9, 2.4), new Vec3(-0.4, 0.9, 2.4));

    private static CompoundTag vec(Vec3 v) {
        CompoundTag c = new CompoundTag();
        c.putFloat("x", (float) v.x);
        c.putFloat("y", (float) v.y);
        c.putFloat("z", (float) v.z);
        return c;
    }

    private static Vec3 vec(CompoundTag c) {
        return new Vec3(c.getFloat("x"), c.getFloat("y"), c.getFloat("z"));
    }

    /** Main engine throttle, 0..1. */
    public float throttle() {
        return entityData.get(THROTTLE);
    }

    private float throttleO;
    private float throttleSmooth;

    /** The throttle eased on the client (engines spool up and down over a few ticks), for drawing. */
    public float throttle(float partialTick) {
        return Mth.lerp(partialTick, throttleO, throttleSmooth);
    }

    /** Standing on the ground of a world. */
    public boolean landed() {
        return mode() == SURFACE && onGround();
    }

    /** Landing gear down: on a surface and close to the ground (or on it). */
    public boolean gearDown() {
        if (mode() != SURFACE) {
            return false;
        }
        int ground = level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ());
        return onGround() || getY() - ground < GEAR_HEIGHT;
    }

    @Override
    public EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        CompoundTag t = entityData.get(HULL);
        return t.contains("w") ? EntityDimensions.scalable(hullWidth(), hullHeight()) : super.getDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HULL.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /** Scene state relative to the central body, or null outside the scene. */
    public @Nullable StateVector sceneState() {
        return mode() == SCENE ? rel : null;
    }

    /** Puts the craft on a given scene state (relative to the central body, ecliptic) and draws it there. */
    public void setSceneState(StateVector state) {
        rel = state;
        setMode(SCENE);
        lastTime = Double.NaN;
        Vec3 at = SpaceScene.craftBlocks(level(), state.position());
        setPos(at.x, at.y, at.z);
    }

    // ------------------------------------------------------------------ riding

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < seats().size();
    }

    /** The server flies the craft (from the pilot's inputs), so no client steers it. */
    @Override
    public @Nullable LivingEntity getControllingPassenger() {
        return null;
    }

    public @Nullable Player pilot() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /**
     * Where a crew member sits, so that their eyes are where the seat puts them in the hull as it is turned (yaw, and
     * in space pitch too): the camera of a first-person pilot turns with the cockpit.
     */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float partialTick) {
        double eye = eyeAboveSeat(passenger);
        return toWorld(seatOf(passenger).add(0, eye, 0), partialTick).subtract(0, eye, 0);
    }

    /** The seat a crew member has, craft frame (blocks, feet of the hull at the origin, nose +z). */
    public Vec3 seatOf(Entity passenger) {
        List<Vec3> seats = seats();
        return seats.get(Mth.clamp(getPassengers().indexOf(passenger), 0, seats.size() - 1));
    }

    /** How high a seated crew member's eyes are above their seat point, blocks. */
    public double eyeAboveSeat(Entity passenger) {
        return passenger.getEyeHeight() - passenger.getVehicleAttachmentPoint(this).y;
    }

    /** A crew member's eyes in the craft frame (blocks): for a cockpit drawn around them. */
    public Vec3 eyeOf(Entity passenger) {
        return seatOf(passenger).add(0, eyeAboveSeat(passenger), 0);
    }

    /** Whether the hull pitches with the pilot's view: in space, not on a surface (where it stands on its legs). */
    public boolean pitches() {
        return mode() != SURFACE;
    }

    /** Height in the craft frame about which the hull pitches, blocks (its middle). */
    public double pitchPivot() {
        return hullHeight() / 2.0;
    }

    /** Yaw and pitch of the hull at a partial tick, degrees. */
    public float hullYaw(float partialTick) {
        return Mth.rotLerp(partialTick, yRotO, getYRot());
    }

    public float hullPitch(float partialTick) {
        return pitches() ? Mth.lerp(partialTick, xRotO, getXRot()) : 0F;
    }

    /** A point of the craft frame turned as the hull is drawn, relative to the craft's position (blocks). */
    public Vec3 toWorld(Vec3 local, float partialTick) {
        return turn(local, hullYaw(partialTick), hullPitch(partialTick), pitchPivot());
    }

    /** Turns a craft-frame point by a hull's pitch (nose down for positive, about the pivot height) and yaw, degrees. */
    public static Vec3 turn(Vec3 local, float yaw, float pitch, double pivot) {
        Vec3 v = local;
        if (pitch != 0) {
            v = v.subtract(0, pivot, 0).xRot(-pitch * Mth.DEG_TO_RAD).add(0, pivot, 0);
        }
        return v.yRot(-yaw * Mth.DEG_TO_RAD);
    }

    /** Share of the gap to the pilot's view the hull swings through each tick: heavy, but never left behind. */
    public static final float HULL_FOLLOW = 0.4F;

    /** Turns the hull a step towards the pilot's view (the same on the server and on the pilot's own client). */
    private void followView(Player p) {
        if (freeLook()) {
            return;   // the pilot looks around; the hull holds its heading
        }
        setYRot(getYRot() + Mth.wrapDegrees(p.getYRot() - getYRot()) * HULL_FOLLOW);
        setXRot(Mth.clamp(getXRot() + (p.getXRot() - getXRot()) * HULL_FOLLOW, -90F, 90F));
    }

    /** Set by this client while its pilot holds the free-look key (the hull is then left as it is). */
    public static volatile boolean localFreeLook;
    private int freeLookAt = Integer.MIN_VALUE / 2;

    /** The pilot's client reports the free-look key held (sent every tick while it is). */
    public void holdFreeLook() {
        freeLookAt = tickCount;
    }

    /** While the pilot looks around freely the hull holds its heading and thrust goes along the hull, not the view. */
    public boolean freeLook() {
        return level().isClientSide ? pilotedHere() && localFreeLook : tickCount - freeLookAt <= 3;
    }

    /** Which way the nose points (unit, world frame). */
    public Vec3 noseDirection() {
        return Vec3.directionFromRotation(getXRot(), getYRot());
    }

    /** Flown by the player of this client: its turning is worked out here, not taken late from the server. */
    public boolean pilotedHere() {
        return level().isClientSide && pilot() instanceof Player p && p.isLocalPlayer();
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (pilotedHere()) {
            yRot = getYRot();
            xRot = getXRot();
        }
        super.lerpTo(x, y, z, yRot, xRot, steps);
    }

    /** How far around the hull a stepping-out crew member looks for a free spot, blocks. */
    public static final int DISMOUNT_SEARCH = 6;

    /**
     * Where a crew member steps out. On a surface: beside the hull (left, right), then behind and ahead of it, each a
     * little clear of the hull's sides; failing those, the nearest free spot within {@link #DISMOUNT_SEARCH} blocks;
     * only as a last resort on top of the hull. Never inside a block. Elsewhere (a station pocket, a berth) as before.
     */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (mode() != SURFACE) {
            return super.getDismountLocationForPassenger(passenger);
        }
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 left = new Vec3(forward.z, 0, -forward.x);
        double side = hullWidth() / 2 + passenger.getBbWidth() / 2 + 0.3;
        double end = hullLength() / 2 + passenger.getBbWidth() / 2 + 0.3;
        Vec3[] tries = {left.scale(side), left.scale(-side), forward.scale(-end), forward.scale(end)};
        // standing room first; only then a spot where they have to crouch or crawl
        for (boolean standing : new boolean[]{true, false}) {
            for (Vec3 off : tries) {
                Vec3 spot = standAt(passenger, position().add(off), 2, standing);
                if (spot != null) {
                    return spot;
                }
            }
            // the nearest free spot around the craft
            Vec3 best = null;
            double bestD = Double.MAX_VALUE;
            for (int dx = -DISMOUNT_SEARCH; dx <= DISMOUNT_SEARCH; dx++) {
                for (int dz = -DISMOUNT_SEARCH; dz <= DISMOUNT_SEARCH; dz++) {
                    Vec3 at = new Vec3(Math.floor(getX()) + dx + 0.5, getY(), Math.floor(getZ()) + dz + 0.5);
                    double d = at.distanceToSqr(position());
                    if (d < bestD) {
                        Vec3 spot = standAt(passenger, at, 3, standing);
                        if (spot != null) {
                            best = spot;
                            bestD = d;
                        }
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        // last resort: on top of the hull
        return new Vec3(getX(), getBoundingBox().maxY, getZ());
    }

    /** A free standing spot for the passenger at this column, searched up and down a few blocks; null if none. */
    private @Nullable Vec3 standAt(LivingEntity passenger, Vec3 at, int range, boolean standingOnly) {
        net.minecraft.core.BlockPos base = net.minecraft.core.BlockPos.containing(at.x, getY(), at.z);
        for (int i = 0; i <= range * 2; i++) {
            int dy = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2);
            net.minecraft.core.BlockPos p = base.above(dy);
            double floor = level().getBlockFloorHeight(p);
            if (!net.minecraft.world.entity.vehicle.DismountHelper.isBlockFloorValid(floor)) {
                continue;
            }
            Vec3 spot = new Vec3(at.x, p.getY() + floor, at.z);
            for (net.minecraft.world.entity.Pose pose : passenger.getDismountPoses()) {
                if (standingOnly && pose != net.minecraft.world.entity.Pose.STANDING) {
                    continue;
                }
                net.minecraft.world.phys.AABB box = passenger.getLocalBoundsForPose(pose).move(spot);
                if (net.minecraft.world.entity.vehicle.DismountHelper.canDismountTo(level(), passenger, box) && !box.intersects(getBoundingBox())) {
                    passenger.setPose(pose);
                    return spot;
                }
            }
        }
        return null;
    }

    /** Crew may not step out into the travel scene: it is only a picture of space, with nothing to stand on. */
    public boolean mayDismount(Entity passenger) {
        return moving || !passenger.isAlive() || isRemoved() || (mode() != SCENE && !crewHeld());
    }

    /** How long the crew stays seated after an emergency return, ticks (sneak may still be held from the countdown). */
    public static final int EMERGENCY_SETTLE = 40;
    private long holdCrewUntil = Long.MIN_VALUE;

    /** Keeps the crew seated for a while (a fresh press of sneak afterwards lets them out as usual). */
    public void holdCrew(int ticks) {
        holdCrewUntil = level().getGameTime() + ticks;
    }

    /** Whether the crew is still being kept seated after an emergency return. */
    public boolean crewHeld() {
        return level().getGameTime() < holdCrewUntil;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (canAddPassenger(player) && !player.isPassenger()) {
            if (!level().isClientSide) {
                player.startRiding(this);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return InteractionResult.PASS;
    }

    /** The solar wings and the plume reach well past the hitbox. */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        double reach = Math.max(5, hullLength() / 2 + 3);
        return getBoundingBox().inflate(reach, 3, reach);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || isInvulnerableTo(source)) {
            return false;
        }
        // only a player breaking it on purpose (sneaking, outside it) takes it apart
        if (source.getEntity() instanceof Player p && p.isShiftKeyDown() && !hasPassenger(p) && mode() != SCENE) {
            if (!p.getAbilities().instabuild) {
                spawnAtLocation(new ItemStack(SpaceflightModule.SPACECRAFT_ITEM.get()));
            }
            ejectPassengers();
            discard();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(SpaceflightModule.SPACECRAFT_ITEM.get());
    }

    /**
     * The craft brakes its own fall with its engine: Minecraft's fall distance (which counts every block dropped, however
     * slowly) must not reach the crew as fall damage. A hard touchdown is judged by speed instead ({@link #tickSurface}).
     */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        resetFallDistance();
    }

    @Override
    protected void onBelowWorld() {
        // the travel scene spans the whole dimension; the craft never falls out of it
        if (mode() != SCENE) {
            super.onBelowWorld();
        }
    }

    // ------------------------------------------------------------------ environment hooks

    @Override
    public boolean cabinPressurized() {
        return true;
    }

    @Override
    public double radiationFactor() {
        return 0.4;
    }

    @Override
    public boolean breathe(LivingEntity rider, double breathingTicks) {
        return rider.getVehicle() == this;
    }

    @Override
    public Vec3 tetherPoint(Player player) {
        return position().add(0, 1.5, 0);
    }

    @Override
    public boolean acceptsTether(Player player) {
        return mode() == POCKET;
    }

    @Override
    public Vec3 frameVelocity() {
        return new Vec3(getX() - xo, getY() - yo, getZ() - zo);
    }

    // ------------------------------------------------------------------ controls

    /** A pilot's command (from {@link SpaceflightNet.ControlPayload}). */
    public void handleControl(ServerPlayer player, int action) {
        if (pilot() != player) {
            return;
        }
        switch (action) {
            case SpaceflightNet.ControlPayload.TOGGLE_ASSIST -> {
                assist = !assist;
                player.displayClientMessage(Component.translatable(assist ? "message.spacebreaker.ship.assist_on" : "message.spacebreaker.ship.assist_off"), true);
            }
            case SpaceflightNet.ControlPayload.WARP_UP, SpaceflightNet.ControlPayload.WARP_DOWN -> {
                if (mode() == SCENE && level() instanceof ServerLevel scene) {
                    int now = SpaceScene.warp(scene);
                    int next = action == SpaceflightNet.ControlPayload.WARP_UP ? ShipRules.warpUp(now) : ShipRules.warpDown(now);
                    int limit = rel == null ? next : SpaceScene.flight(scene).map(f -> f.warpLimit(rel, SpaceScene.time(scene))).orElse(next);
                    if (next > limit) {
                        player.displayClientMessage(Component.translatable("message.spacebreaker.ship.warp_limited", limit), true);
                        return;
                    }
                    if (next != now) {
                        SpaceScene.setWarp(scene, next);
                    }
                    player.displayClientMessage(Component.translatable("message.spacebreaker.ship.warp", next), true);
                }
            }
            case SpaceflightNet.ControlPayload.EMERGENCY -> holdEmergency();
            case SpaceflightNet.ControlPayload.FREE_LOOK -> holdFreeLook();
            case SpaceflightNet.ControlPayload.POCKET -> {
                if (atPocketEdge() && level() instanceof ServerLevel here) {
                    leavePocket(here);
                } else {
                    tryPocket(player);
                }
            }
            default -> {
            }
        }
    }

    /** Thrust direction (unit-ish, Minecraft frame) from the pilot's keys: W/S along the view, A/D sideways, jump up. */
    private Vec3 input() {
        Player p = pilot();
        if (p == null) {
            return Vec3.ZERO;
        }
        Vec3 look = freeLook() ? noseDirection() : p.getLookAngle();
        Vec3 left = new Vec3(look.z, 0, -look.x);
        left = left.lengthSqr() < 1e-6 ? Vec3.ZERO : left.normalize();
        Vec3 v = look.scale(Mth.clamp(p.zza, -1F, 1F)).add(left.scale(Mth.clamp(p.xxa, -1F, 1F)));
        if (p.jumping) {
            v = v.add(0, 1, 0);
        }
        return v.lengthSqr() > 1 ? v.normalize() : v;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        if (isRemoved()) {
            return;
        }
        super.tick();
        placeParts();
        landingAssist = false;
        if (warnCooldown > 0) {
            warnCooldown--;
        }
        throttleO = throttleSmooth;
        throttleSmooth += (throttle() - throttleSmooth) * 0.35F;
        if (!(level() instanceof ServerLevel server)) {
            // the pilot's own client turns the hull as the server does, at once, so the cockpit never lags the view
            if (pilotedHere()) {
                followView(pilot());
            }
            return;
        }
        // the engine warms with the throttle it ran at and cools slowly, whatever happens this tick
        engineTemp = ShipRules.engineTemperature(engineTemp, throttle(), TICK);
        // the hull swings round to the pilot's view (the clients get it from the server), except while held at a berth
        Player p = pilot();
        if (p != null && !(mode() != SCENE && docked())) {
            followView(p);
        }
        if (tickEmergency(server)) {
            return;
        }
        tickFuelWarnings(server);
        int should = modeFor(server);
        if (should != mode()) {
            setMode(should);
            rel = null;
            lastTime = Double.NaN;
        }
        if (mode() != SCENE && docked()) {
            if (input().lengthSqr() == 0) {
                // held by the berth's clamps
                setDeltaMovement(Vec3.ZERO);
                entityData.set(BURNING, false);
                entityData.set(THROTTLE, 0F);
                sendState(server);
                return;
            }
            // the pilot fires the thrusters: the clamps let go
            com.pizzaparker07.spacebreaker.content.rocketry.station.Berths.undock(this);
            warn(Component.translatable("message.spacebreaker.ship.undocked"));
        }
        boolean burn;
        switch (mode()) {
            case SCENE -> burn = tickScene(server);
            case POCKET -> burn = tickPocket(server);
            default -> burn = tickSurface(server);
        }
        if (isRemoved()) {
            return;
        }
        entityData.set(BURNING, burn);
        entityData.set(THROTTLE, burn ? (float) Math.min(1, input().length()) : 0F);
        // every tick: the pilot's readout (and anything steering by it) must not lag a burn
        sendState(server);
    }

    /** How a craft moves in a level: on an orbit in the scene, zero-g in an orbit pocket, else under the world's gravity. */
    public static int modeFor(Level level) {
        return SpaceScene.isScene(level) ? SCENE : Bodies.isOrbit(level) ? POCKET : SURFACE;
    }

    /** Spends propellant for a burn of {@code force} N over {@code seconds}; returns the share of the burn the tanks allowed. */
    private double burn(double force, double seconds) {
        if (force <= 0 || seconds <= 0) {
            return 0;
        }
        double need = force / (isp * G0) * seconds;
        if (propellant <= 0) {
            return 0;
        }
        double share = Math.min(1, propellant / need);
        propellant = Math.max(0, propellant - need * share);
        return share;
    }

    /** Spends propellant for an impulsive Δv (m/s); false (and nothing spent) when the tanks cannot give it. */
    public boolean spend(double dv) {
        double kg = ShipRules.propellantFor(dv, isp, mass());
        if (kg > propellant + 1e-9) {
            return false;
        }
        propellant -= kg;
        return true;
    }

    private boolean tickScene(ServerLevel scene) {
        Optional<ShipFlight> flightOpt = SpaceScene.flight(scene);
        if (flightOpt.isEmpty()) {
            return false;
        }
        ShipFlight flight = flightOpt.get();
        double t = SpaceScene.time(scene);
        if (rel == null) {
            // placed by hand: a low circular orbit over the spot it was put down
            rel = lowOrbitOver(flight.central(), SpaceScene.toEcliptic(position()));
        }
        double t0 = Double.isNaN(lastTime) || lastTime > t ? t : lastTime;
        double dt = Math.min(t - t0, MAX_TICK_SECONDS);
        lastTime = t;
        int warp = SpaceScene.warp(scene);
        Vec3 dir = ShipRules.thrustAllowed(warp) ? input() : Vec3.ZERO;
        boolean burn = false;
        if (dt > 0) {
            double share = burn(thrust * dir.length(), dt);
            burn = share > 0;
            rel = flight.step(rel, SpaceScene.toEcliptic(dir).scale(thrust * share), mass(), t0, dt);
            if (assist && pilot() != null && dir.lengthSqr() == 0 && ShipRules.thrustAllowed(warp)) {
                ShipFlight.Assist a = flight.circularize(rel, t, RCS_SHARE * thrust / mass() * dt);
                if (a.deltaV() > 1e-6 && spend(a.deltaV())) {
                    rel = a.state();
                    burn = a.deltaV() > 1e-3;
                }
            }
        }
        int limit = flight.warpLimit(rel, t);
        if (warp > limit) {
            // the picture would outrun what the crew's clients can follow: hold the warp down
            SpaceScene.setWarp(scene, limit);
            warn(Component.translatable("message.spacebreaker.ship.warp_limited", limit));
        }
        Optional<ShipFlight.Contact> contact = flight.contact(rel, t);
        if (contact.isPresent() && land(scene, flight, contact.get(), t)) {
            return false;
        }
        Vec3 at = SpaceScene.place(flight.drawn(rel.position(), t));
        setPos(at.x, at.y, at.z);
        setDeltaMovement(Vec3.ZERO);
        return burn;
    }

    /** Lands on the body met, paying the Δv from where the craft is; without it (or a surface), swings back out. */
    private boolean land(ServerLevel scene, ShipFlight flight, ShipFlight.Contact contact, double t) {
        AstroBody b = contact.body();
        StateVector local = contact.local();
        ResourceLocation id = ResourceLocation.parse(b.id());
        Optional<CelestialBody> body = Bodies.registry(scene.registryAccess()).flatMap(r -> r.getOptional(id));
        ServerLevel target = body.flatMap(CelestialBody::dimension).map(scene.getServer()::getLevel).orElse(null);
        double dv = ShipRules.landingDeltaV(b, local.position().length(), local.velocity().length());
        if (target == null || !spend(dv)) {
            rel = ShipFlight.bounce(rel, contact);
            warn(target == null ? Component.translatable("message.spacebreaker.ship.no_surface")
                    : Component.translatable("message.spacebreaker.ship.low_dv_landing", Math.round(dv), Math.round(deltaV())));
            return false;
        }
        BodySystem sys = flight.sys();
        BodyLook look = BodyAdapter.look(sys, id, body.get(), sys.position(b, t).add(local.position()), t);
        SurfacePoint sp = SurfacePoint.of(local.position(), look, b.radius());
        long[] xz = sp.mapXZ(BLOCKS_PER_DEGREE);
        Vec3 pos = new Vec3(xz[0] + 0.5, target.getMaxBuildHeight() + LANDING_HEIGHT, xz[1] + 0.5);
        rel = null;
        handOff(target, pos, new Vec3(0, -1, 0), SURFACE);
        return true;
    }


    private boolean tickSurface(ServerLevel level) {
        double g = Environment.gravity(level);
        Vec3 dir = input();
        Vec3 v = getDeltaMovement();
        // landing assist: with flight assist on and the pilot not working the jump or sneak keys, near the ground the
        // engine holds the descent slow; with nothing left in the tanks it gives up (no make-believe safety)
        Player p = pilot();
        boolean override = p != null && (p.jumping || p.isShiftKeyDown());
        double accelMax = thrust / mass();
        double height = getY() - level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ());
        // only for a pilot aboard: an empty or parked craft never burns on its own
        boolean flown = p != null;
        double assistUp = flown && assist && !override && propellant > 0 && !onGround()
                ? ShipRules.landingAssistThrottle(height, v.y * 20, g, accelMax) : 0;
        landingAssist = flown && assist && !override && !onGround() && height <= ShipRules.ASSIST_HEIGHT && propellant > 0;
        Vec3 push = dir.add(0, assistUp, 0);
        if (push.lengthSqr() > 1) {
            push = push.normalize();
        }
        double share = burn(thrust * push.length(), TICK);
        // m/s² to blocks per tick per tick
        Vec3 thrustAccel = push.scale(share > 0 ? accelMax : 0);
        Vec3 a = thrustAccel.add(0, -g, 0).scale(TICK * TICK);
        v = v.add(a);
        boolean air = Environment.body(level).map(c -> !Environment.isVacuum(level)).orElse(true);
        if (air) {
            v = v.scale(0.98);
            // under parachutes: the fall settles at the chute speed, slower still while the engine pushes up
            double terminal = CHUTE_SPEED * Math.max(0, 1 - Math.max(0, thrustAccel.y) / g);
            if (v.y < -terminal) {
                v = new Vec3(v.x, -terminal, v.z);
            }
        }
        if (onGround() && v.y < 0) {
            v = new Vec3(v.x * 0.6, 0, v.z * 0.6);
        }
        boolean airborne = !onGround();
        v = limitByParts(v);
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        if (airborne && onGround()) {
            touchdown(-v.y * 20);
        }
        if (getY() > level.getMaxBuildHeight() + TAKEOFF_HEIGHT && getDeltaMovement().y > 0) {
            takeOff(level);
        }
        return share > 0;
    }

    /** The landing assist is holding the descent this tick (for the HUD). */
    private boolean landingAssist;

    public boolean landingAssistActive() {
        return landingAssist;
    }

    /** A touchdown faster than this hurts the crew, m/s (a landing leg's stroke takes up the rest). */
    public static final double SAFE_TOUCHDOWN = 10;

    private void touchdown(double speed) {
        if (speed <= SAFE_TOUCHDOWN) {
            return;
        }
        float damage = (float) ((speed - SAFE_TOUCHDOWN) * 1.5);
        for (Entity e : getPassengers()) {
            e.hurt(damageSources().fall(), damage);
        }
        warn(Component.translatable("message.spacebreaker.ship.hard_landing", Math.round(speed)));
    }

    /** Climbing past the top of the world: into a low orbit over this spot, in the travel scene. */
    private void takeOff(ServerLevel level) {
        Optional<BodySystem> sysOpt = SpaceScene.system(level);
        Optional<ResourceKey<CelestialBody>> key = Bodies.forLevel(level)
                .flatMap(c -> Bodies.registry(level.registryAccess()).flatMap(r -> r.getResourceKey(c)));
        ServerLevel scene = level.getServer().getLevel(SpaceScene.EARTH_MOON);
        String id = key.map(k -> k.location().toString()).orElse("");
        if (sysOpt.isEmpty() || scene == null || !SpaceScene.BODIES.contains(id)) {
            ceiling(level, Component.translatable("message.spacebreaker.ship.no_orbit"));
            return;
        }
        BodySystem sys = sysOpt.get();
        AstroBody b = sys.require(id);
        double dv = ShipRules.ascentDeltaV(b);
        if (!spend(dv)) {
            ceiling(level, Component.translatable("message.spacebreaker.ship.low_dv_ascent", Math.round(dv), Math.round(deltaV())));
            return;
        }
        double t = SpaceScene.time(scene);
        BodyLook look = BodyAdapter.look(sys, ResourceLocation.parse(id), Bodies.forLevel(level).get(), sys.position(b, t), t);
        SurfacePoint sp = new SurfacePoint(-getZ() / BLOCKS_PER_DEGREE, getX() / BLOCKS_PER_DEGREE, b.lowOrbitRadius() - b.radius());
        var up = sp.toEcliptic(look, b.radius()).normalize();
        StateVector orbit = ShipRules.circular(b, up, look.spinAxis().cross(up), b.lowOrbitRadius());
        StateVector c = SpaceScene.flight(level).orElseThrow().bodyState(b, t);
        StateVector state = new StateVector(orbit.position().add(c.position()), orbit.velocity().add(c.velocity()));
        toScene(scene, state);
    }

    private void ceiling(ServerLevel level, Component why) {
        Vec3 v = getDeltaMovement();
        setDeltaMovement(v.x, Math.min(v.y, 0), v.z);
        setPos(getX(), level.getMaxBuildHeight() + TAKEOFF_HEIGHT, getZ());
        warn(why);
    }

    /** Held at a shipyard or station berth (rocketry's Berths). */
    public boolean docked() {
        return com.pizzaparker07.spacebreaker.content.rocketry.station.Berths.isDocked(this);
    }

    /** In a station pocket the thrusters move the craft at least this briskly, m/s² (low-thrust designs too). */
    public static final double RCS_MIN_ACCEL = 4;
    /** Default specific impulse of the attitude thrusters, s (they draw on the main tank). */
    public static final double RCS_ISP = 220;
    private double rcsThrust = -1;
    private double rcsIsp = RCS_ISP;

    /** The attitude thrusters' own figures from a design (N, s); without them the defaults apply. */
    public void setRcs(double thrustN, double ispS) {
        rcsThrust = Math.max(0, thrustN);
        rcsIsp = Math.max(1, ispS);
    }

    /** The main engine's temperature, °C ({@link ShipRules#engineTemperature}): warms with the throttle, cools slowly. */
    private double engineTemp = ShipRules.ENGINE_IDLE_C;

    public double engineTemperature() {
        return engineTemp;
    }

    public void setEngineTemperature(double celsius) {
        engineTemp = celsius;
    }

    /** What the navigation display points at: a docking port (pocket) or the station orbit (scene). */
    public static final int TARGET_NONE = 0, TARGET_PORT = 1, TARGET_STATION_ORBIT = 2;

    /**
     * A navigation target: its kind, the direction to it in the world frame (unit), how far it is (m) and how fast
     * the craft closes on it (m/s, negative while drawing away).
     */
    public record NavTarget(int kind, Vec3 direction, double distance, double closing) {
        public static final NavTarget NONE = new NavTarget(TARGET_NONE, Vec3.ZERO, 0, 0);
    }

    /** The nearest docking port to a craft at {@code pos} (blocks = m) moving at {@code velocity} (m/s); NONE without ports. */
    public static NavTarget portTarget(java.util.Collection<com.pizzaparker07.spacebreaker.content.rocketry.station.DockingPorts.Port> ports,
                                       Vec3 pos, Vec3 velocity) {
        NavTarget best = NavTarget.NONE;
        double bestD = Double.MAX_VALUE;
        for (var port : ports) {
            Vec3 to = net.minecraft.world.phys.Vec3.atCenterOf(port.pos()).subtract(pos);
            double d = to.length();
            if (d < bestD) {
                bestD = d;
                double closing = d < 1e-9 ? 0 : to.dot(velocity) / d;
                best = new NavTarget(TARGET_PORT, d < 1e-9 ? Vec3.ZERO : to.scale(1 / d), d, closing);
            }
        }
        return best;
    }

    /** The spin axis of the scene's central body (its equator holds the station orbit), worked out once. */
    private com.pizzaparker07.spacebreaker.core.astro.Vec3 sceneSpin;

    /** Where the pilot's navigation display points now. */
    public NavTarget navTarget(ServerLevel level) {
        if (mode() == POCKET) {
            return portTarget(com.pizzaparker07.spacebreaker.content.rocketry.station.DockingPorts.get(level).all(), position(),
                    getDeltaMovement().scale(20));
        }
        if (mode() != SCENE || rel == null) {
            return NavTarget.NONE;
        }
        Optional<BodySystem> sysOpt = SpaceScene.system(level);
        var earthBody = Bodies.registry(level.registryAccess()).flatMap(r -> r.getOptional(ResourceLocation.parse(SpaceScene.CENTRAL)));
        if (sysOpt.isEmpty() || earthBody.isEmpty()) {
            return NavTarget.NONE;
        }
        AstroBody earth = sysOpt.get().require(SpaceScene.CENTRAL);
        if (sceneSpin == null) {
            double t = SpaceScene.time(level);
            sceneSpin = BodyAdapter.look(sysOpt.get(), ResourceLocation.parse(SpaceScene.CENTRAL), earthBody.get(),
                    sysOpt.get().position(earth, t), t).spinAxis();
        }
        // the station orbit: equatorial at the station altitude; its nearest point, moving as a station there would
        var ring = com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav.nearestOnRing(rel.position(), sceneSpin,
                earth.radius() + STATION_ALTITUDE);
        var to = ring.sub(rel.position());
        var relV = rel.velocity().sub(com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav.ringVelocity(ring, sceneSpin, earth.mu()));
        double d = to.length();
        Vec3 dir = d < 1e-6 ? Vec3.ZERO : SpaceScene.toWorld(to.scale(1 / d)).normalize();
        return new NavTarget(TARGET_STATION_ORBIT, dir, d, com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav.closing(to, relV));
    }

    /** Propellant left as a share of the tanks, 0 to 1. */
    public double fuelFraction() {
        double cap = propellantCapacity();
        return cap > 0 ? Mth.clamp(propellant / cap, 0, 1) : 0;
    }

    /** Thrust of the attitude thrusters, N: the design's, or enough for {@link #RCS_MIN_ACCEL} (at least 10 % of the engine). */
    public double rcsThrust() {
        return rcsThrust >= 0 ? rcsThrust : Math.max(RCS_SHARE * thrust, RCS_MIN_ACCEL * mass());
    }

    /** Acceleration the attitude thrusters give the craft as it is, m/s². */
    public double rcsAcceleration() {
        return rcsThrust() / mass();
    }

    /** Spends propellant for the attitude thrusters over a tick; returns the share of the burn the tanks allowed. */
    private double burnRcs(double force) {
        if (force <= 0 || propellant <= 0) {
            return 0;
        }
        double need = force / (rcsIsp * G0) * TICK;
        double share = Math.min(1, propellant / need);
        propellant = Math.max(0, propellant - need * share);
        return share;
    }

    private boolean tickPocket(ServerLevel level) {
        Vec3 dir = input();
        double accel = rcsAcceleration();
        double share = burnRcs(rcsThrust() * dir.length());
        Vec3 v = getDeltaMovement().add(dir.scale(share > 0 ? accel * share * TICK * TICK : 0));
        if (assist && dir.lengthSqr() == 0) {
            v = v.scale(0.9);
        }
        // leaving for the travel scene is a decision (the pocket key at the edge), never an accident: a soft wall
        v = pocketWall(getX(), getZ(), v);
        v = limitByParts(v);
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        return share > 0;
    }

    /**
     * The pocket's soft wall: past {@link #POCKET_WALL} blocks from the origin the outward part of the velocity is
     * taken away and a push back grows towards {@link #POCKET_EXIT}, so a craft drifts back in by itself.
     */
    public static Vec3 pocketWall(double x, double z, Vec3 v) {
        double r = Math.hypot(x, z);
        if (r <= POCKET_WALL || r < 1e-6) {
            return v;
        }
        Vec3 out = new Vec3(x / r, 0, z / r);
        double vr = v.dot(out);
        double depth = Math.min(1, (r - POCKET_WALL) / (POCKET_EXIT - POCKET_WALL));
        Vec3 kept = vr > 0 ? v.subtract(out.scale(vr)) : v;
        return kept.subtract(out.scale(0.02 + 0.08 * depth));
    }

    /** At the pocket's edge: the pocket key now leaves for the travel scene. */
    public boolean atPocketEdge() {
        return mode() == POCKET && Math.hypot(getX(), getZ()) >= POCKET_EDGE;
    }

    /** Far enough from the station: out into the travel scene, on the station's orbit. */
    private void leavePocket(ServerLevel level) {
        ServerLevel scene = level.getServer().getLevel(SpaceScene.EARTH_MOON);
        Optional<BodySystem> sysOpt = SpaceScene.system(level);
        String id = Bodies.forLevel(level).flatMap(c -> Bodies.registry(level.registryAccess()).flatMap(r -> r.getResourceKey(c)))
                .map(k -> k.location().toString()).orElse("");
        if (scene == null || sysOpt.isEmpty() || !SpaceScene.CENTRAL.equals(id)) {
            setDeltaMovement(getDeltaMovement().scale(-0.5));
            warn(Component.translatable("message.spacebreaker.ship.no_orbit"));
            return;
        }
        BodySystem sys = sysOpt.get();
        AstroBody earth = sys.require(id);
        double t = SpaceScene.time(scene);
        BodyLook look = BodyAdapter.look(sys, ResourceLocation.parse(id), Bodies.forLevel(level).get(), sys.position(earth, t), t);
        // the station's orbit is equatorial at 400 km; where along it follows the way the craft left
        double phase = Math.atan2(getZ(), getX());
        toScene(scene, ShipFlight.equatorialOrbit(earth, look.spinAxis(), look.primeMeridian(), STATION_ALTITUDE, phase));
    }

    /** Whether the pilot can drop into the station pocket now (the same test {@link #tryPocket} makes). */
    private boolean pocketReady(ServerLevel scene) {
        if (mode() != SCENE || rel == null) {
            return false;
        }
        Optional<BodySystem> sysOpt = SpaceScene.system(scene);
        boolean pocketExists = Bodies.registry(scene.registryAccess()).flatMap(r -> r.getOptional(ResourceLocation.parse(SpaceScene.CENTRAL)))
                .flatMap(CelestialBody::orbitDimension).map(scene.getServer()::getLevel).isPresent();
        return pocketExists && sysOpt.isPresent() && ShipRules.pocketReady(sysOpt.get().require(SpaceScene.CENTRAL), rel);
    }

    // ------------------------------------------------------------------ fuel warnings and the first-boarding hint

    /** Tank levels that warn the crew, as shares of a full tank, highest first. */
    public static final double[] FUEL_WARNINGS = {0.5, 0.25, 0.1};
    /** The lowest warning level already given (1 = none yet); refuelling above a level re-arms it. */
    private double fuelWarned = 1;

    /** The lowest tank level the crew has been warned of (1 when none). */
    public double fuelWarned() {
        return fuelWarned;
    }

    private void tickFuelWarnings(ServerLevel level) {
        double share = fullPropellant <= 0 ? 0 : propellant / fullPropellant;
        // refuelled: the warnings above the new level may come again
        while (fuelWarned < 1 && share > nextHigher(fuelWarned) - 1e-9) {
            fuelWarned = nextHigher(fuelWarned);
        }
        for (double w : FUEL_WARNINGS) {
            if (w < fuelWarned && share <= w) {
                fuelWarned = w;
                Component msg = w <= 0.25 + 1e-9 && w > 0.1 + 1e-9
                        ? Component.translatable("message.spacebreaker.ship.fuel_low_return", Math.round(w * 100),
                        Math.round(deltaV()), Math.round(returnDeltaV(level)))
                        : Component.translatable("message.spacebreaker.ship.fuel_low", Math.round(w * 100), Math.round(deltaV()));
                for (Entity e : getPassengers()) {
                    if (e instanceof Player p) {
                        p.displayClientMessage(msg.copy().withStyle(w <= 0.1 + 1e-9 ? ChatFormatting.RED : ChatFormatting.GOLD), true);
                        p.sendSystemMessage(msg.copy().withStyle(w <= 0.1 + 1e-9 ? ChatFormatting.RED : ChatFormatting.GOLD));
                    }
                }
            }
        }
    }

    private static double nextHigher(double level) {
        double up = 1;
        for (double w : FUEL_WARNINGS) {
            if (w > level + 1e-9) {
                up = Math.min(up, w);
            }
        }
        return up;
    }

    /**
     * A rough Δv to get back to the station's orbit from where the craft is (shown with the 25 % warning): in the
     * scene, matching a circular orbit here and a Hohmann transfer to the station's height; on a world's surface, the
     * climb to orbit (plus the way home from the Moon); in the pocket, nothing.
     */
    public double returnDeltaV(ServerLevel level) {
        Optional<BodySystem> sysOpt = SpaceScene.system(level);
        if (sysOpt.isEmpty()) {
            return 0;
        }
        BodySystem sys = sysOpt.get();
        if (mode() == SCENE && rel != null) {
            AstroBody earth = sys.require(SpaceScene.CENTRAL);
            double r = rel.position().length(), r2 = earth.radius() + STATION_ALTITUDE;
            var radial = rel.position().normalize();
            var v = rel.velocity();
            var horizontal = v.sub(radial.scale(v.dot(radial)));
            double vc = Math.sqrt(earth.mu() / r);
            double match = horizontal.length() < 1 ? v.length() + vc
                    : v.sub(horizontal.normalize().scale(vc)).length();
            double a = (r + r2) / 2;
            double hohmann = Math.abs(Math.sqrt(earth.mu() * (2 / r - 1 / a)) - vc)
                    + Math.abs(Math.sqrt(earth.mu() / r2) - Math.sqrt(earth.mu() * (2 / r2 - 1 / a)));
            return match + hohmann;
        }
        if (mode() == SURFACE) {
            String id = Bodies.forLevel(level).flatMap(c -> Bodies.registry(level.registryAccess()).flatMap(r -> r.getResourceKey(c)))
                    .map(k -> k.location().toString()).orElse("");
            Optional<AstroBody> b = sys.get(id);
            if (b.isEmpty()) {
                return 0;
            }
            double climb = ShipRules.ascentDeltaV(b.get());
            // from the Moon, the way back to Earth and down through its air too
            return SpaceScene.CENTRAL.equals(id) ? climb : climb + MOON_HOMEWARD;
        }
        return 0;
    }

    /** Rough Δv from low lunar orbit back to Earth's station orbit, m/s (trans-Earth injection and capture). */
    public static final double MOON_HOMEWARD = 1_400;

    /**
     * The first time a player boards a spacecraft: three lines on the controls, from the player's own key bindings
     * (they fade with the chat).
     */
    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (passenger instanceof ServerPlayer sp && !sp.getPersistentData().getBoolean(HINT_SHOWN)) {
            sp.getPersistentData().putBoolean(HINT_SHOWN, true);
            sp.sendSystemMessage(Component.translatable("message.spacebreaker.ship.hint_move",
                    Component.keybind("key.forward"), Component.keybind("key.back"), Component.keybind("key.left"),
                    Component.keybind("key.right"), Component.keybind("key.jump")).withStyle(ChatFormatting.AQUA));
            sp.sendSystemMessage(Component.translatable("message.spacebreaker.ship.hint_assist",
                    Component.keybind("key.spacebreaker.ship_assist"), Component.keybind("key.spacebreaker.ship_warp_down"),
                    Component.keybind("key.spacebreaker.ship_warp_up")).withStyle(ChatFormatting.AQUA));
            sp.sendSystemMessage(Component.translatable("message.spacebreaker.ship.hint_orbit",
                    Component.keybind("key.spacebreaker.ship_pocket"), Component.keybind("key.sneak")).withStyle(ChatFormatting.AQUA));
        }
    }

    /** Persistent player flag: the controls hint has been shown. */
    public static final String HINT_SHOWN = "spacebreaker.ship_hint_shown";

    // ------------------------------------------------------------------ emergency return

    /** Holding sneak this long in the travel scene (where stepping out is impossible) brings the craft home, ticks. */
    public static final int EMERGENCY_HOLD = 60;
    private int emergencyTicks;

    /** Ticks the pilot has held sneak towards an emergency return (0 when not). */
    public int emergencyTicks() {
        return emergencyTicks;
    }

    /**
     * The way out that never fails: in the travel scene the crew cannot step out, and with empty tanks or on a wild
     * orbit the pocket key does not work either. Holding sneak for {@link #EMERGENCY_HOLD} ticks counts down (the HUD
     * shows it), then {@link #emergencyReturn} brings craft and crew home.
     */
    /** The tick the pilot's client last said sneak was held (the server's own sneak flag is reset while riding). */
    private int emergencyHeldAt = Integer.MIN_VALUE / 2;

    /** Whether the pilot holds sneak now: their client says so every tick (a tick or two late is still held). */
    public boolean emergencyHeld() {
        Player p = pilot();
        return p != null && (p.isShiftKeyDown() || tickCount - emergencyHeldAt <= 3);
    }

    /** Counts a tick of the pilot holding sneak, as their client reports it (for tests and the client's packet). */
    public void holdEmergency() {
        emergencyHeldAt = tickCount;
    }

    private boolean tickEmergency(ServerLevel level) {
        Player p = pilot();
        if (mode() != SCENE || p == null || !emergencyHeld()) {
            emergencyTicks = 0;
            return false;
        }
        if (++emergencyTicks < EMERGENCY_HOLD) {
            return false;
        }
        emergencyTicks = 0;
        emergencyReturn(level);
        return true;
    }

    /**
     * Brings the craft and its crew home whatever its state: to the station pocket of the scene's central body (the
     * arrival point; the tanks stay as they are, the crew is told), or, where there is no pocket, the crew to their
     * respawn point and the craft beside the world spawn on the surface. Nobody stays shut in.
     */
    public void emergencyReturn(ServerLevel level) {
        var server = level.getServer();
        rel = null;
        ServerLevel pocket = Bodies.registry(level.registryAccess()).flatMap(r -> r.getOptional(ResourceLocation.parse(SpaceScene.CENTRAL)))
                .flatMap(CelestialBody::orbitDimension).map(server::getLevel).orElse(null);
        Component told = Component.translatable("message.spacebreaker.ship.emergency_return",
                Math.round(deltaV())).withStyle(ChatFormatting.GOLD);
        for (Entity e : getPassengers()) {
            if (e instanceof Player pl) {
                pl.sendSystemMessage(told);
            }
        }
        if (pocket != null) {
            // the pilot may still be holding sneak from the countdown: do not tip them out into the pocket
            ShipEntity home = handOff(pocket, POCKET_ARRIVAL, Vec3.ZERO, POCKET);
            if (home != null) {
                home.holdCrew(EMERGENCY_SETTLE);
            }
            return;
        }
        // no pocket to go to: the crew to their respawn point, the craft parked on the ground by the world spawn
        List<Entity> crew = new ArrayList<>(getPassengers());
        moving = true;
        crew.forEach(Entity::stopRiding);
        moving = false;
        for (Entity e : crew) {
            if (e instanceof ServerPlayer sp) {
                ServerLevel home = server.getLevel(sp.getRespawnDimension());
                net.minecraft.core.BlockPos at = sp.getRespawnPosition();
                if (home == null || at == null) {
                    home = server.overworld();
                    at = home.getSharedSpawnPos();
                }
                at = home.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
                sp.teleportTo(home, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, sp.getYRot(), sp.getXRot());
            } else {
                ServerLevel home = server.overworld();
                net.minecraft.core.BlockPos at = home.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        home.getSharedSpawnPos());
                e.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            }
        }
        ServerLevel ground = server.overworld();
        net.minecraft.core.BlockPos park = ground.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                ground.getSharedSpawnPos().offset(8, 0, 8));
        handOff(ground, new Vec3(park.getX() + 0.5, park.getY(), park.getZ() + 0.5), Vec3.ZERO, SURFACE);
    }

    private void tryPocket(ServerPlayer player) {
        if (mode() != SCENE || rel == null || !(level() instanceof ServerLevel scene)) {
            return;
        }
        Optional<BodySystem> sysOpt = SpaceScene.system(scene);
        if (sysOpt.isEmpty()) {
            return;
        }
        AstroBody earth = sysOpt.get().require(SpaceScene.CENTRAL);
        ServerLevel pocket = Bodies.registry(scene.registryAccess()).flatMap(r -> r.getOptional(ResourceLocation.parse(SpaceScene.CENTRAL)))
                .flatMap(CelestialBody::orbitDimension).map(scene.getServer()::getLevel).orElse(null);
        if (pocket == null || !ShipRules.pocketReady(earth, rel)) {
            player.displayClientMessage(Component.translatable("message.spacebreaker.ship.pocket_not_ready").withStyle(ChatFormatting.GOLD), true);
            return;
        }
        rel = null;
        handOff(pocket, POCKET_ARRIVAL, Vec3.ZERO, POCKET);
    }

    /** A low circular orbit over the given direction from the central body. */
    private static StateVector lowOrbitOver(AstroBody earth, com.pizzaparker07.spacebreaker.core.astro.Vec3 dir) {
        var up = dir.length() < 1e-9 ? new com.pizzaparker07.spacebreaker.core.astro.Vec3(1, 0, 0) : dir.normalize();
        var east = new com.pizzaparker07.spacebreaker.core.astro.Vec3(0, 0, 1).cross(up);
        if (east.length() < 1e-6) {
            east = new com.pizzaparker07.spacebreaker.core.astro.Vec3(0, 1, 0);
        }
        return ShipRules.circular(earth, up, east, earth.lowOrbitRadius());
    }

    private void toScene(ServerLevel scene, StateVector state) {
        Vec3 at = SpaceScene.craftBlocks(scene, state.position());
        ShipEntity moved = handOff(scene, at, Vec3.ZERO, SCENE);
        if (moved != null) {
            moved.setSceneState(state);
        }
    }

    // ------------------------------------------------------------------ hand-over

    /** Moves the craft with its crew to another dimension (or place), crew staying in their seats. */
    private @Nullable ShipEntity handOff(ServerLevel target, Vec3 pos, Vec3 speed, int newMode) {
        List<Entity> crew = new ArrayList<>(getPassengers());
        for (Entity e : crew) {
            if (e instanceof ServerPlayer sp && sp.connection.hasChannel(SpaceflightNet.HandOffPayload.TYPE)) {
                PacketDistributor.sendToPlayer(sp, new SpaceflightNet.HandOffPayload(getId()));
            }
        }
        setMode(newMode);
        lastTime = Double.NaN;
        if (target == level()) {
            moveTo(pos.x, pos.y, pos.z, getYRot(), getXRot());
            setDeltaMovement(speed);
            return this;
        }
        moving = true;
        crew.forEach(Entity::stopRiding);
        Entity there = changeDimension(new DimensionTransition(target, pos, speed, getYRot(), getXRot(), DimensionTransition.DO_NOTHING));
        moving = false;
        if (!(there instanceof ShipEntity ship)) {
            return null;
        }
        ship.moving = true;
        for (Entity e : crew) {
            Vec3 seat = ship.getPassengerRidingPosition(e).subtract(e.getVehicleAttachmentPoint(ship));
            Entity moved;
            if (e instanceof ServerPlayer sp) {
                sp.teleportTo(target, seat.x, seat.y, seat.z, sp.getYRot(), sp.getXRot());
                moved = sp;
            } else {
                moved = e.changeDimension(new DimensionTransition(target, seat, Vec3.ZERO, e.getYRot(), e.getXRot(), DimensionTransition.DO_NOTHING));
            }
            if (moved != null) {
                moved.startRiding(ship, true);
            }
            if (moved instanceof ServerPlayer sp && newMode == SCENE) {
                SpaceflightNet.sendClock(sp, SpaceScene.Clock.of(target).anchor(target));
            }
        }
        ship.moving = false;
        return ship;
    }

    private void warn(Component message) {
        if (warnCooldown > 0) {
            return;
        }
        warnCooldown = 40;
        for (Entity e : getPassengers()) {
            if (e instanceof Player p) {
                p.displayClientMessage(message.copy().withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    private void sendState(ServerLevel level) {
        // only to a client that speaks the mod's channel (not a fake player or a bare client)
        if (!(pilot() instanceof ServerPlayer sp) || !sp.connection.hasChannel(SpaceflightNet.StatePayload.TYPE)) {
            return;
        }
        var zero = com.pizzaparker07.spacebreaker.core.astro.Vec3.ZERO;
        var p = rel != null && mode() == SCENE ? rel.position() : zero;
        var v = rel != null && mode() == SCENE ? rel.velocity() : zero;
        if (mode() != SCENE) {
            // on a surface or in a pocket: the world position (blocks) and velocity (m/s), Minecraft's frame
            Vec3 dm = getDeltaMovement().scale(20);
            p = new com.pizzaparker07.spacebreaker.core.astro.Vec3(getX(), getY(), getZ());
            v = new com.pizzaparker07.spacebreaker.core.astro.Vec3(dm.x, dm.y, dm.z);
        }
        double speed;
        double altitude;
        String body = SpaceScene.CENTRAL;
        if (mode() == SCENE) {
            speed = v.length();
            altitude = p.length() - SpaceScene.SCALE.centralRadius();
        } else {
            speed = getDeltaMovement().length() * 20;
            // height above the ground under the craft
            altitude = getY() - level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ());
            body = Bodies.forLevel(level).flatMap(c -> Bodies.registry(level.registryAccess()).flatMap(r -> r.getResourceKey(c)))
                    .map(k -> k.location().toString()).orElse("");
        }
        NavTarget nav = navTarget(level);
        double t = mode() == SCENE ? SpaceScene.time(level) : BodyAdapter.simTime(level);
        int warp = mode() == SCENE ? SpaceScene.warp(level) : 1;
        PacketDistributor.sendToPlayer(sp, new SpaceflightNet.StatePayload(getId(), mode(), p.x(), p.y(), p.z(), v.x(), v.y(), v.z(), t,
                (float) deltaV(), (float) deltaVMax(), assist, warp, (float) speed, (float) altitude, body, pocketReady(level), landingAssist, emergencyTicks, atPocketEdge(),
                (float) fuelFraction(), throttle(), gearDown(), nav.kind(), (float) nav.direction().x, (float) nav.direction().y,
                (float) nav.direction().z, (float) nav.distance(), (float) nav.closing(), (float) engineTemp));
    }

    // ------------------------------------------------------------------ save

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setMode(tag.getInt("mode"));
        entityData.set(LAYOUT, tag.getString("layout"));
        entityData.set(DESIGN, tag.getCompound("design"));
        entityData.set(HULL, tag.getCompound("hull"));
        if (tag.contains("dry")) {
            dry = tag.getDouble("dry");
            fullPropellant = tag.getDouble("full");
            propellant = tag.getDouble("propellant");
            thrust = tag.getDouble("thrust");
            isp = tag.getDouble("isp");
        }
        assist = !tag.contains("assist") || tag.getBoolean("assist");
        fuelWarned = tag.contains("fuel_warned") ? tag.getDouble("fuel_warned") : 1;
        rcsThrust = tag.contains("rcs_thrust") ? tag.getDouble("rcs_thrust") : -1;
        rcsIsp = tag.contains("rcs_isp") ? tag.getDouble("rcs_isp") : RCS_ISP;
        engineTemp = tag.contains("engine_temp") ? tag.getDouble("engine_temp") : ShipRules.ENGINE_IDLE_C;
        if (tag.contains("px")) {
            rel = new StateVector(new com.pizzaparker07.spacebreaker.core.astro.Vec3(tag.getDouble("px"), tag.getDouble("py"), tag.getDouble("pz")),
                    new com.pizzaparker07.spacebreaker.core.astro.Vec3(tag.getDouble("vx"), tag.getDouble("vy"), tag.getDouble("vz")));
            lastTime = tag.getDouble("t");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("mode", mode());
        tag.putString("layout", entityData.get(LAYOUT));
        tag.put("design", entityData.get(DESIGN).copy());
        tag.put("hull", entityData.get(HULL).copy());
        tag.putDouble("dry", dry);
        tag.putDouble("full", fullPropellant);
        tag.putDouble("propellant", propellant);
        tag.putDouble("thrust", thrust);
        tag.putDouble("isp", isp);
        tag.putBoolean("assist", assist);
        tag.putDouble("fuel_warned", fuelWarned);
        tag.putDouble("rcs_thrust", rcsThrust);
        tag.putDouble("rcs_isp", rcsIsp);
        tag.putDouble("engine_temp", engineTemp);
        if (rel != null) {
            tag.putDouble("px", rel.position().x());
            tag.putDouble("py", rel.position().y());
            tag.putDouble("pz", rel.position().z());
            tag.putDouble("vx", rel.velocity().x());
            tag.putDouble("vy", rel.velocity().y());
            tag.putDouble("vz", rel.velocity().z());
            tag.putDouble("t", lastTime);
        }
    }
}
