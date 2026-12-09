package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.platform.InputConstants;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.RocketryModule;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** Client registrations of the rocketry module (mod bus). */
@EventBusSubscriber(modid = Spacebreaker.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RocketryClient {
    public static final String KEY_CATEGORY = "key.categories.spacebreaker.spaceflight";
    public static final KeyMapping LAUNCH = new KeyMapping("key.spacebreaker.launch", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, KEY_CATEGORY);
    public static final KeyMapping STAR_MAP = new KeyMapping("key.spacebreaker.star_map", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, KEY_CATEGORY);
    /** Shows or hides the full flight panel (by default only destination, time and fuel are shown). */
    public static final KeyMapping FLIGHT_DETAILS = new KeyMapping("key.spacebreaker.flight_details", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, KEY_CATEGORY);

    private RocketryClient() {
    }

    @SubscribeEvent
    static void reloads(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        // painted ship textures are made from the module textures: drop them when those reload
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm -> ShipPaintTextures.clear());
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RocketryModule.ROCKET_ENTITY.get(), RocketRenderer::new);
        event.registerEntityRenderer(RocketryModule.SPENT_STAGE.get(), SpentStageRenderer::new);
        event.registerEntityRenderer(RocketryModule.SATELLITE_ENTITY.get(), SatelliteRenderer::new);
        event.registerBlockEntityRenderer(RocketryModule.CREW_ARM_BE.get(), PadPartGeoRenderer::arm);
        event.registerBlockEntityRenderer(RocketryModule.FUEL_UMBILICAL_BE.get(), PadPartGeoRenderer::umbilical);
        event.registerBlockEntityRenderer(RocketryModule.WARNING_LIGHT_BE.get(), WarningLightRenderer::new);
        event.registerBlockEntityRenderer(RocketryModule.SHIPYARD_CONSOLE_BE.get(), ShipyardHologramRenderer::new);
        event.registerBlockEntityRenderer(RocketryModule.FLOODLIGHT_BE.get(), FloodlightBeamRenderer::new);
        event.registerBlockEntityRenderer(RocketryModule.TRENCH_BE.get(), PadFittingsRenderer::new);
        event.registerBlockEntityRenderer(RocketryModule.SERVICE_TOWER_BE.get(), TowerGeoRenderer::new);
        event.registerBlockEntityRenderer(RocketryModule.DOCKING_PORT_BE.get(), DockingFlangeRenderer::new);
    }

    @SubscribeEvent
    static void models(ModelEvent.RegisterAdditional event) {
        event.register(RocketRenderer.CANOPY);
    }

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent event) {
        event.register(RocketryModule.ASSEMBLER_MENU.get(), RocketAssemblerScreen::new);
        event.register(RocketryModule.LAUNCH_CONSOLE_MENU.get(), LaunchConsoleScreen::new);
        event.register(RocketryModule.STATION_CORE_MENU.get(), StationCoreScreen::new);
    }

    @SubscribeEvent
    static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        // crafts built at a shipyard: their modules as GeckoLib models (older layouts of whole sections as before)
        com.pizzaparker07.spacebreaker.client.spaceflight.ShipRenderer.setHullRenderer((ship, parts, pose, buffers, light, partialTick) -> {
            // a garage craft: its paint from the design tag, its landing gear up or down
            var paint = com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.paint(ship.designTag());
            ShipModuleRenderer.setGear(ShipGear.amount(ship, partialTick));
            // the player aboard, looking out in first person: the nose's cockpit and its screens instead of the nose
            org.joml.Vector3f shift = ShipCockpitView.begin(ship, parts, partialTick);
            pose.pushPose();
            pose.translate(shift.x, shift.y, shift.z);
            try {
                if (ShipAssembly.render(ship, parts, paint, pose, buffers, light, partialTick)) {
                    return;   // just built: still being put together
                }
                if (ShipModuleRenderer.render(parts, paint, pose, buffers, light, partialTick)) {
                    return;
                }
            } finally {
                pose.popPose();
                ShipModuleRenderer.setGear(1);
                ShipModuleRenderer.setInterior(null, null);
            }
            ShipHullRenderer.render(parts, pose, buffers, light);   // an older layout of whole sections
        });
        com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipyardConsoleBlock.openScreen = pos -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipyardConsoleBlockEntity be) {
                // the garage (a console saved before it opens its older design converted to modules)
                mc.setScreen(new GarageScreen(pos, be.garageDesign()));
            }
        };
        com.pizzaparker07.spacebreaker.content.rocketry.net.RocketToastPayload.onClient = RocketToast::show;
        com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipBuiltPayload.onClient = ShipAssembly::built;
        // high up in a rocket a shader pack's own sky (and clouds) give way to ours, so the climb ends in the orbit sky;
        // the hand-over is spread over a long part of the climb (and of the descent)
        com.pizzaparker07.spacebreaker.compat.client.ShaderSkyPass.spaceView = SpaceView::packSkyAmount;
        com.pizzaparker07.spacebreaker.content.rocketry.item.Fmt.localDots = () -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc != null && mc.getLanguageManager() != null && mc.getLanguageManager().getSelected().startsWith("tr");
        };
    }

    @SubscribeEvent
    static void particles(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(com.pizzaparker07.spacebreaker.content.rocketry.RocketryParticles.STEAM.get(), SteamParticle.Provider::new);
    }

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(LAUNCH);
        event.register(STAR_MAP);
        event.register(FLIGHT_DETAILS);
    }

    @SubscribeEvent
    static void gui(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, Spacebreaker.id("rocket_overlay"), RocketHud::renderOverlay);
        event.registerAbove(VanillaGuiLayers.HOTBAR, Spacebreaker.id("rocket_hud"), RocketHud::renderHud);
    }

    @SubscribeEvent
    static void skies(RegisterDimensionSpecialEffectsEvent event) {
        event.register(Spacebreaker.id("orbit"), new OrbitSkyEffects());
    }
}
