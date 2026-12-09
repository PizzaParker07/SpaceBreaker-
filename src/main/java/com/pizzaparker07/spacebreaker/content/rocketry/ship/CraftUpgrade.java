package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Brings garage crafts saved by older versions up to date as they load: the design hooks filled in
 * ({@link CraftSpec#upgrade}) and the seats put in the nose's cockpit ({@link CraftSpec#fitSeats}).
 */
@EventBusSubscriber(modid = Spacebreaker.MOD_ID)
public final class CraftUpgrade {
    private CraftUpgrade() {
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ShipEntity ship)) {
            return;
        }
        if (CraftSpec.upgrade(ship)) {
            Spacebreaker.LOGGER.info("Spacecraft {}: garage design filled in (paint, size, nozzles, seats)", ship.getUUID());
        }
        // (and its seats moved into its nose's cockpit, for a craft built before the cockpits)
        if (CraftSpec.fitSeats(ship)) {
            Spacebreaker.LOGGER.info("Spacecraft {}: seats moved into the cockpit", ship.getUUID());
        }
    }
}
