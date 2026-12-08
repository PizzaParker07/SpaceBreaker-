package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Brings garage crafts saved before the design hooks up to date as they load ({@link CraftSpec#upgrade}). */
@EventBusSubscriber(modid = Spacebreaker.MOD_ID)
public final class CraftUpgrade {
    private CraftUpgrade() {
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ShipEntity ship && CraftSpec.upgrade(ship)) {
            Spacebreaker.LOGGER.info("Spacecraft {}: garage design filled in (paint, size, nozzles, seats)", ship.getUUID());
        }
    }
}
