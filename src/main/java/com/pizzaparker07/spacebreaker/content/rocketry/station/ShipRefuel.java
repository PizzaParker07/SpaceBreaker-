package com.pizzaparker07.spacebreaker.content.rocketry.station;

import com.pizzaparker07.spacebreaker.content.rocketry.part.Propellant;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipyardConsoleBlockEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * A station's fuel depot filling the spacecraft docked in a shipyard berth: as it fills rockets at its ports, at the
 * same pace (up to {@link FuelDepotBlockEntity#PUMP_MB} of each liquid per run) and for the same power, methane and
 * liquid oxygen in the engines' mixture, or liquid hydrogen alone for a nuclear engine. A craft with a creative
 * player aboard or beside it is filled at once, free, as building it is. When the depot cannot fill it (dry, or no
 * power) the pilot is told, and the shipyard console shows it.
 */
final class ShipRefuel {
    /** How often the pilot is reminded that the depot cannot fill the craft, ticks. */
    private static final int REMIND = 100;

    private ShipRefuel() {
    }

    /** Serves every craft docked at one of the depot's ports; true if any propellant moved. */
    static boolean serve(Level level, BlockPos depotPos, FuelDepotBlockEntity depot, boolean powered) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        boolean moved = false;
        AABB around = new AABB(depotPos).inflate(FuelDepotBlockEntity.RANGE + 24);
        for (ShipEntity ship : server.getEntitiesOfClass(ShipEntity.class, around)) {
            BlockPos port = Berths.dockedPort(ship).orElse(null);
            if (port == null || !depot.ports().contains(port)) {
                continue;
            }
            double full = CraftSpec.capacity(ship), missing = full - ship.propellant();
            boolean dry = false;
            if (missing >= 1) {
                if (creativeBy(server, ship)) {
                    ship.setPropellant(full);
                    missing = 0;
                    moved = true;
                } else if (powered) {
                    double kg = pump(depot, CraftSpec.propellantOf(ship), missing);
                    if (kg > 0) {
                        ship.setPropellant(ship.propellant() + kg);
                        missing -= kg;
                        moved = true;
                    } else {
                        dry = true;
                    }
                }
                if (missing >= 1 && server.getGameTime() % REMIND < FuelDepotBlockEntity.PUMP_INTERVAL && ship.pilot() instanceof ServerPlayer pilot) {
                    Propellant kind = CraftSpec.propellantOf(ship);
                    String key = !powered ? "message.spacebreaker.depot_unpowered"
                            : dry ? (kind.needsOxygen() ? "message.spacebreaker.depot_empty" : "message.spacebreaker.depot_empty_hydrogen") : null;
                    if (key != null) {
                        pilot.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GOLD), true);
                    }
                }
            }
            console(server, port).ifPresent(be -> be.setBerthStatus(full > 0 ? (float) (ship.propellant() / full) : 1F,
                    ship.propellant() < full - 1 && (!powered || !canPump(depot, CraftSpec.propellantOf(ship)))));
        }
        return moved;
    }

    /** Whether a creative player rides the craft or stands within a few blocks of it. */
    private static boolean creativeBy(ServerLevel level, ShipEntity ship) {
        for (var p : ship.getPassengers()) {
            if (p instanceof Player player && player.getAbilities().instabuild) {
                return true;
            }
        }
        return level.getEntitiesOfClass(Player.class, ship.getBoundingBox().inflate(12), p -> p.getAbilities().instabuild).size() > 0;
    }

    /** Whether the depot holds anything this craft burns. */
    private static boolean canPump(FuelDepotBlockEntity depot, Propellant kind) {
        FluidTank fuel = depot.tank(kind == Propellant.NUCLEAR ? 3 : 2);
        return fuel.getFluidAmount() > 0 && (!kind.needsOxygen() || depot.tank(1).getFluidAmount() > 0);
    }

    /**
     * Moves up to one run's worth from the depot, in the engines' mixture, at most {@code missingKg}; returns the kg
     * moved (0 when the depot is dry of either liquid).
     */
    static double pump(FuelDepotBlockEntity depot, Propellant kind, double missingKg) {
        FluidTank fuel = depot.tank(kind == Propellant.NUCLEAR ? 3 : 2), lox = depot.tank(1);
        double f = kind.fuelFraction();
        double kg = missingKg;
        kg = Math.min(kg, Math.min(FuelDepotBlockEntity.PUMP_MB, fuel.getFluidAmount()) * kind.fuelDensity() / f);
        if (kind.needsOxygen()) {
            kg = Math.min(kg, Math.min(FuelDepotBlockEntity.PUMP_MB, lox.getFluidAmount()) * Propellant.LOX_DENSITY / (1 - f));
        }
        if (kg < 0.5) {
            return 0;
        }
        // the liquids it takes, rounded up so nothing is had for free
        int fuelMb = Math.min(fuel.getFluidAmount(), (int) Math.ceil(kg * f / kind.fuelDensity()));
        fuel.drain(fuelMb, IFluidHandler.FluidAction.EXECUTE);
        if (kind.needsOxygen()) {
            int loxMb = Math.min(lox.getFluidAmount(), (int) Math.ceil(kg * (1 - f) / Propellant.LOX_DENSITY));
            lox.drain(loxMb, IFluidHandler.FluidAction.EXECUTE);
        }
        return kg;
    }

    /** The shipyard console of the berth whose port this is (beside the mouth, see the shipyard's layout). */
    private static java.util.Optional<ShipyardConsoleBlockEntity> console(ServerLevel level, BlockPos port) {
        Direction f = Berths.find(level, port).filter(b -> b.portPos().equals(port)).map(Berths.Berth::portFacing).orElse(null);
        if (f == null) {
            return java.util.Optional.empty();
        }
        BlockPos at = port.relative(f).relative(f.getClockWise(), -2).below();
        return level.getBlockEntity(at) instanceof ShipyardConsoleBlockEntity be ? java.util.Optional.of(be) : java.util.Optional.empty();
    }
}
