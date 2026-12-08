package com.pizzaparker07.spacebreaker.content.spaceflight;

import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.BodyAdapter;
import com.pizzaparker07.spacebreaker.core.astro.BodyLook;
import com.pizzaparker07.spacebreaker.core.astro.BodySystem;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.flight.EntryGate;
import com.pizzaparker07.spacebreaker.core.astro.flight.FlightState;
import com.pizzaparker07.spacebreaker.core.astro.flight.Gravity;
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
public class ShipEntity extends Entity implements PressurizedVehicle, TetherAnchor {
    public static final int SCENE = 0;
    public static final int SURFACE = 1;
    public static final int POCKET = 2;

    /** Default craft: a small lander-capable ship (kg, N, s). The shipyard sets its own figures with {@link #setSpec}. */
    public static final double DEFAULT_DRY = 5_000;
    public static final double DEFAULT_PROPELLANT = 30_000;
    public static final double DEFAULT_THRUST = 120_000;
    public static final double DEFAULT_ISP = 450;
    /** Attitude thrusters, share of the main engine. */
    public static final double RCS_SHARE = 0.1;
    /** Distance from the pocket's origin past which an undocked craft leaves for the travel scene, blocks. */
    public static final double POCKET_EXIT = 256;
    /** Where a craft entering a pocket appears (and faces the origin from). */
    public static final Vec3 POCKET_ARRIVAL = new Vec3(0, 160, 200);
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

    public ShipEntity(EntityType<? extends ShipEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(MODE, SURFACE).define(BURNING, false);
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

    /** Scene state relative to the central body, or null outside the scene. */
    public @Nullable StateVector sceneState() {
        return mode() == SCENE ? rel : null;
    }

    /** Puts the craft on a given scene state (relative to the central body, ecliptic) and draws it there. */
    public void setSceneState(StateVector state) {
        rel = state;
        setMode(SCENE);
        lastTime = Double.NaN;
        Vec3 at = SpaceScene.toBlocks(state.position());
        setPos(at.x, at.y, at.z);
    }

    // ------------------------------------------------------------------ riding

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < 2;
    }

    /** The server flies the craft (from the pilot's inputs), so no client steers it. */
    @Override
    public @Nullable LivingEntity getControllingPassenger() {
        return null;
    }

    public @Nullable Player pilot() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float partialTick) {
        int i = getPassengers().indexOf(passenger);
        return new Vec3(i <= 0 ? 0.5 : -0.5, 1.0, 1.2).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    /** Crew may not step out into the travel scene: it is only a picture of space, with nothing to stand on. */
    public boolean mayDismount(Entity passenger) {
        return moving || mode() != SCENE || !passenger.isAlive() || isRemoved();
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
                    if (next != now) {
                        SpaceScene.setWarp(scene, next);
                    }
                    player.displayClientMessage(Component.translatable("message.spacebreaker.ship.warp", next), true);
                }
            }
            case SpaceflightNet.ControlPayload.POCKET -> tryPocket(player);
            default -> {
            }
        }
    }

    private Vec3 pilotLook() {
        Player p = pilot();
        return p == null ? Vec3.ZERO : p.getLookAngle();
    }

    /** Thrust direction (unit-ish, Minecraft frame) from the pilot's keys: W/S along the view, A/D sideways, jump up. */
    private Vec3 input() {
        Player p = pilot();
        if (p == null) {
            return Vec3.ZERO;
        }
        Vec3 look = p.getLookAngle();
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
        if (warnCooldown > 0) {
            warnCooldown--;
        }
        Player p = pilot();
        if (p != null) {
            setYRot(p.getYRot());
            setXRot(p.getXRot());
        }
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        int should = modeFor(server);
        if (should != mode()) {
            setMode(should);
            rel = null;
            lastTime = Double.NaN;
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
        if (tickCount % 5 == 0) {
            sendState(server);
        }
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
        Optional<BodySystem> sysOpt = SpaceScene.system(scene);
        if (sysOpt.isEmpty()) {
            return false;
        }
        BodySystem sys = sysOpt.get();
        AstroBody earth = sys.require(SpaceScene.CENTRAL);
        List<AstroBody> bodies = SpaceScene.BODIES.stream().map(sys::require).toList();
        double t = SpaceScene.time(scene);
        if (rel == null) {
            // placed by hand: a low circular orbit over the spot it was put down
            rel = lowOrbitOver(sys, earth, SpaceScene.toEcliptic(position()), t);
        }
        double t0 = Double.isNaN(lastTime) || lastTime > t ? t : lastTime;
        double dt = Math.min(t - t0, MAX_TICK_SECONDS);
        lastTime = t;
        int warp = SpaceScene.warp(scene);
        Vec3 dir = ShipRules.thrustAllowed(warp) ? input() : Vec3.ZERO;
        double force = thrust * dir.length();
        boolean burn = false;
        if (dt > 0) {
            double share = force > 0 ? burn(force, dt) : 0;
            burn = share > 0;
            com.pizzaparker07.spacebreaker.core.astro.Vec3 f = SpaceScene.toEcliptic(dir).scale(thrust * share);
            double r = rel.position().length();
            int n = Math.min(4000, ShipRules.substeps(dt, r, earth.mu()));
            FlightState s = new FlightState(rel.position(), rel.velocity(), mass())
                    .advance((pos, time) -> Gravity.acceleration(sys, earth, bodies, pos, time), f, 0, t0, dt, n);
            rel = new StateVector(s.position(), s.velocity());
            if (assist && !burn && ShipRules.thrustAllowed(warp) && dir.lengthSqr() == 0) {
                burn = circularize(sys, earth, t, dt);
            }
        }
        if (checkLanding(scene, sys, earth, t)) {
            return false;
        }
        Vec3 at = SpaceScene.toBlocks(rel.position());
        setPos(at.x, at.y, at.z);
        setDeltaMovement(Vec3.ZERO);
        return burn;
    }

    /** The body whose pull dominates at the craft (the Moon inside its sphere of influence, else Earth). */
    private AstroBody dominant(BodySystem sys, AstroBody earth, double t) {
        for (String id : SpaceScene.BODIES) {
            AstroBody b = sys.require(id);
            if (b == earth) {
                continue;
            }
            Vec3Ecl d = bodyRel(sys, earth, b, t);
            if (rel.position().sub(d.p).length() < com.pizzaparker07.spacebreaker.core.astro.flight.OrbitPredictor.soi(sys, b)) {
                return b;
            }
        }
        return earth;
    }

    private record Vec3Ecl(com.pizzaparker07.spacebreaker.core.astro.Vec3 p, com.pizzaparker07.spacebreaker.core.astro.Vec3 v) {
    }

    private static Vec3Ecl bodyRel(BodySystem sys, AstroBody earth, AstroBody b, double t) {
        if (b == earth) {
            return new Vec3Ecl(com.pizzaparker07.spacebreaker.core.astro.Vec3.ZERO, com.pizzaparker07.spacebreaker.core.astro.Vec3.ZERO);
        }
        return new Vec3Ecl(sys.position(b, t).sub(sys.position(earth, t)), sys.velocity(b, t).sub(sys.velocity(earth, t)));
    }

    /** Flight assist: the attitude thrusters ease the orbit round about the dominant body. */
    private boolean circularize(BodySystem sys, AstroBody earth, double t, double dt) {
        AstroBody b = dominant(sys, earth, t);
        Vec3Ecl c = bodyRel(sys, earth, b, t);
        var p = rel.position().sub(c.p);
        var v = rel.velocity().sub(c.v);
        double r = p.length();
        var radial = p.normalize();
        var horizontal = v.sub(radial.scale(v.dot(radial)));
        if (horizontal.length() < 1 || r < b.radius()) {
            return false;
        }
        var target = horizontal.normalize().scale(Math.sqrt(b.mu() / r));
        double maxDv = RCS_SHARE * thrust / mass() * dt;
        var nv = FlightState.assist(v, target, maxDv);
        double used = nv.sub(v).length();
        if (used < 1e-6 || !spend(used)) {
            return false;
        }
        rel = new StateVector(rel.position(), nv.add(c.v));
        return used > 1e-3;
    }

    /** Hands over to a world's surface when the craft reaches it (in the picture or for real). */
    private boolean checkLanding(ServerLevel scene, BodySystem sys, AstroBody earth, double t) {
        Vec3 craft = SpaceScene.toBlocks(rel.position());
        for (String id : SpaceScene.BODIES) {
            AstroBody b = sys.require(id);
            Vec3Ecl c = bodyRel(sys, earth, b, t);
            var p = rel.position().sub(c.p);
            var v = rel.velocity().sub(c.v);
            double alt = p.length() - b.radius();
            double drawn = b == earth ? SpaceScene.SCALE.radiusBlocks()
                    : SpaceScene.SCALE.displayRadius(b.radius(), Math.max(c.p.length(), earth.radius()),
                    com.pizzaparker07.spacebreaker.content.worldgen.SpaceSceneLayout.minRadius(id));
            boolean touching = craft.distanceTo(SpaceScene.toBlocks(c.p)) < drawn * 1.02 && p.dot(v) < 0;
            if (touching || alt < EntryGate.entryAltitude(b) && p.dot(v) < 0) {
                return land(scene, sys, b, new StateVector(p, v), t);
            }
        }
        return false;
    }

    private boolean land(ServerLevel scene, BodySystem sys, AstroBody b, StateVector local, double t) {
        ResourceLocation id = ResourceLocation.parse(b.id());
        Optional<CelestialBody> body = Bodies.registry(scene.registryAccess()).flatMap(r -> r.getOptional(id));
        ServerLevel target = body.flatMap(CelestialBody::dimension).map(scene.getServer()::getLevel).orElse(null);
        double dv = ShipRules.landingDeltaV(b, local.position().length(), local.velocity().length());
        if (target == null || !spend(dv)) {
            // not enough left to land (or nowhere to land): the craft swings back out
            var radial = local.position().normalize();
            var v = local.velocity();
            var out = v.sub(radial.scale(2 * v.dot(radial)));
            rel = new StateVector(rel.position(), rel.velocity().add(out.sub(v)));
            warn(target == null ? Component.translatable("message.spacebreaker.ship.no_surface")
                    : Component.translatable("message.spacebreaker.ship.low_dv_landing", Math.round(dv), Math.round(deltaV())));
            return false;
        }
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
        double share = burn(thrust * dir.length(), TICK);
        Vec3 v = getDeltaMovement();
        // m/s² to blocks per tick per tick
        Vec3 a = dir.scale(share > 0 ? thrust / mass() : 0).add(0, -g, 0).scale(TICK * TICK);
        v = v.add(a);
        boolean air = Environment.body(level).map(c -> !Environment.isVacuum(level)).orElse(true);
        if (air) {
            v = v.scale(0.98);
            if (v.y < -CHUTE_SPEED && share == 0) {
                v = new Vec3(v.x, -CHUTE_SPEED, v.z);
            }
        }
        if (onGround() && v.y < 0) {
            v = new Vec3(v.x * 0.6, 0, v.z * 0.6);
        }
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        if (getY() > level.getMaxBuildHeight() + TAKEOFF_HEIGHT && getDeltaMovement().y > 0) {
            takeOff(level);
        }
        return share > 0;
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
        AstroBody earth = sys.require(SpaceScene.CENTRAL);
        BodyLook look = BodyAdapter.look(sys, ResourceLocation.parse(id), Bodies.forLevel(level).get(), sys.position(b, t), t);
        SurfacePoint sp = new SurfacePoint(-getZ() / BLOCKS_PER_DEGREE, getX() / BLOCKS_PER_DEGREE, b.lowOrbitRadius() - b.radius());
        var up = sp.toEcliptic(look, b.radius()).normalize();
        StateVector orbit = ShipRules.circular(b, up, look.spinAxis().cross(up), b.lowOrbitRadius());
        Vec3Ecl c = bodyRel(sys, earth, b, t);
        StateVector state = new StateVector(orbit.position().add(c.p), orbit.velocity().add(c.v));
        toScene(scene, state);
    }

    private void ceiling(ServerLevel level, Component why) {
        Vec3 v = getDeltaMovement();
        setDeltaMovement(v.x, Math.min(v.y, 0), v.z);
        setPos(getX(), level.getMaxBuildHeight() + TAKEOFF_HEIGHT, getZ());
        warn(why);
    }

    private boolean tickPocket(ServerLevel level) {
        Vec3 dir = input();
        double share = burn(RCS_SHARE * thrust * dir.length(), TICK);
        Vec3 v = getDeltaMovement().add(dir.scale(share > 0 ? RCS_SHARE * thrust / mass() * TICK * TICK : 0));
        if (assist && dir.lengthSqr() == 0) {
            v = v.scale(0.9);
        }
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        if (Math.hypot(getX(), getZ()) > POCKET_EXIT) {
            leavePocket(level);
        }
        return share > 0;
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
        var up = look.toEcliptic(new com.pizzaparker07.spacebreaker.core.astro.Vec3(Math.cos(phase), Math.sin(phase), 0)).normalize();
        toScene(scene, ShipRules.circular(earth, up, look.spinAxis().cross(up), earth.radius() + 400_000));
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
    private static StateVector lowOrbitOver(BodySystem sys, AstroBody earth, com.pizzaparker07.spacebreaker.core.astro.Vec3 dir, double t) {
        var up = dir.length() < 1e-9 ? new com.pizzaparker07.spacebreaker.core.astro.Vec3(1, 0, 0) : dir.normalize();
        var east = new com.pizzaparker07.spacebreaker.core.astro.Vec3(0, 0, 1).cross(up);
        if (east.length() < 1e-6) {
            east = new com.pizzaparker07.spacebreaker.core.astro.Vec3(0, 1, 0);
        }
        return ShipRules.circular(earth, up, east, earth.lowOrbitRadius());
    }

    private void toScene(ServerLevel scene, StateVector state) {
        Vec3 at = SpaceScene.toBlocks(state.position());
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
            if (e instanceof ServerPlayer sp) {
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
        if (!(pilot() instanceof ServerPlayer sp)) {
            return;
        }
        var zero = com.pizzaparker07.spacebreaker.core.astro.Vec3.ZERO;
        var p = rel != null && mode() == SCENE ? rel.position() : zero;
        var v = rel != null && mode() == SCENE ? rel.velocity() : zero;
        double speed;
        double altitude;
        String body = SpaceScene.CENTRAL;
        if (mode() == SCENE) {
            speed = v.length();
            altitude = p.length() - SpaceScene.SCALE.centralRadius();
        } else {
            speed = getDeltaMovement().length() * 20;
            altitude = getY() - level.getMinBuildHeight();
            body = Bodies.forLevel(level).flatMap(c -> Bodies.registry(level.registryAccess()).flatMap(r -> r.getResourceKey(c)))
                    .map(k -> k.location().toString()).orElse("");
        }
        double t = mode() == SCENE ? SpaceScene.time(level) : BodyAdapter.simTime(level);
        int warp = mode() == SCENE ? SpaceScene.warp(level) : 1;
        PacketDistributor.sendToPlayer(sp, new SpaceflightNet.StatePayload(getId(), mode(), p.x(), p.y(), p.z(), v.x(), v.y(), v.z(), t,
                (float) deltaV(), (float) deltaVMax(), assist, warp, (float) speed, (float) altitude, body));
    }

    // ------------------------------------------------------------------ save

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setMode(tag.getInt("mode"));
        if (tag.contains("dry")) {
            dry = tag.getDouble("dry");
            fullPropellant = tag.getDouble("full");
            propellant = tag.getDouble("propellant");
            thrust = tag.getDouble("thrust");
            isp = tag.getDouble("isp");
        }
        assist = !tag.contains("assist") || tag.getBoolean("assist");
        if (tag.contains("px")) {
            rel = new StateVector(new com.pizzaparker07.spacebreaker.core.astro.Vec3(tag.getDouble("px"), tag.getDouble("py"), tag.getDouble("pz")),
                    new com.pizzaparker07.spacebreaker.core.astro.Vec3(tag.getDouble("vx"), tag.getDouble("vy"), tag.getDouble("vz")));
            lastTime = tag.getDouble("t");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("mode", mode());
        tag.putDouble("dry", dry);
        tag.putDouble("full", fullPropellant);
        tag.putDouble("propellant", propellant);
        tag.putDouble("thrust", thrust);
        tag.putDouble("isp", isp);
        tag.putBoolean("assist", assist);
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
