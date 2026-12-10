package com.pizzaparker07.spacebreaker.content.spaceflight;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.core.lang.Lang;
import com.pizzaparker07.spacebreaker.core.module.SbModule;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Free spaceflight: the spacecraft and the Earth–Moon travel scene. */
public final class SpaceflightModule implements SbModule {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Spacebreaker.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Spacebreaker.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<ShipEntity>> SPACECRAFT = ENTITIES.register("spacecraft",
            () -> EntityType.Builder.<ShipEntity>of(ShipEntity::new, MobCategory.MISC).sized(4F, 3F).clientTrackingRange(16)
                    .updateInterval(1).build("spacecraft"));
    public static final DeferredItem<SpacecraftItem> SPACECRAFT_ITEM = ITEMS.registerItem("spacecraft", SpacecraftItem::new,
            new Item.Properties().stacksTo(1));

    @Override
    public String id() {
        return "spaceflight";
    }

    @Override
    public void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(SpaceflightNet::register);
        com.pizzaparker07.spacebreaker.core.SbTabs.SPACEFLIGHT.add(SPACECRAFT_ITEM);
        SpaceScene.registerClock();
        // arriving in the scene: the client learns its clock
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer sp && sp.level() instanceof ServerLevel level && SpaceScene.isScene(level)) {
                SpaceflightNet.sendClock(sp, SpaceScene.Clock.of(level).anchor(level));
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer sp && sp.level() instanceof ServerLevel level && SpaceScene.isScene(level)) {
                SpaceflightNet.sendClock(sp, SpaceScene.Clock.of(level).anchor(level));
            }
        });
        // nobody steps out of a craft into the travel scene
        NeoForge.EVENT_BUS.addListener(EntityMountEvent.class, e -> {
            if (e.isDismounting() && e.getEntityBeingMounted() instanceof ShipEntity ship && !ship.mayDismount(e.getEntityMounting())) {
                e.setCanceled(true);
            }
        });
    }

    @Override
    public void addTranslations(Lang lang) {
        lang.item(SPACECRAFT_ITEM, "Spacecraft", "Uzay Aracı");
        lang.add("entity.spacebreaker.spacecraft", "Spacecraft", "Uzay Aracı");
        lang.add("dimension.spacebreaker.space_earth_moon", "Earth–Moon Space", "Dünya–Ay Uzayı");
        lang.add("tooltip.spacebreaker.spacecraft", "Two seats. Flies freely between Earth orbit and the Moon",
                "İki kişilik. Dünya yörüngesi ile Ay arasında serbestçe uçar");
        lang.add("tooltip.spacebreaker.spacecraft.figures", "Δv when full: %s m/s", "Dolu iken Δv: %s m/s");
        lang.add("tooltip.spacebreaker.spacecraft.keys", "W/S thrust along your view, A/D sideways, jump up. See the controls for assist, warp and docking",
                "W/S bakış yönünde itki, A/D yana, zıplama yukarı. Destek, zaman hızı ve yanaşma için kontrollere bak");
        lang.add("key.spacebreaker.ship_assist", "Spacecraft: Flight Assist", "Uzay Aracı: Uçuş Desteği");
        lang.add("key.spacebreaker.ship_warp_up", "Spacecraft: Faster Time", "Uzay Aracı: Zamanı Hızlandır");
        lang.add("key.spacebreaker.ship_warp_down", "Spacecraft: Slower Time", "Uzay Aracı: Zamanı Yavaşlat");
        lang.add("key.spacebreaker.ship_pocket", "Spacecraft: Join Station Orbit", "Uzay Aracı: İstasyon Yörüngesine Gir");
        lang.add("key.spacebreaker.ship_free_look", "Spacecraft: Look Around (hold)", "Uzay Aracı: Etrafa Bak (basılı tut)");
        lang.add("message.spacebreaker.ship.assist_on", "Flight assist on", "Uçuş desteği açık");
        lang.add("message.spacebreaker.ship.assist_off", "Flight assist off", "Uçuş desteği kapalı");
        lang.add("message.spacebreaker.ship.warp", "Time ×%s", "Zaman ×%s");
        lang.add("message.spacebreaker.ship.no_surface", "Nowhere to land here", "Burada inilecek yer yok");
        lang.add("message.spacebreaker.ship.no_orbit", "No travel scene from here yet", "Buradan henüz bir yolculuk sahnesine çıkılmıyor");
        lang.add("message.spacebreaker.ship.low_dv_landing", "Landing needs %s m/s; %s m/s left", "İniş için %s m/s gerekli; %s m/s kaldı");
        lang.add("message.spacebreaker.ship.low_dv_ascent", "Reaching orbit needs %s m/s; %s m/s left", "Yörüngeye çıkmak için %s m/s gerekli; %s m/s kaldı");
        lang.add("message.spacebreaker.ship.pocket_not_ready", "Match a near-circular low orbit first", "Önce neredeyse dairesel bir alçak yörüngeye otur");
        lang.add("message.spacebreaker.ship.warp_limited", "Too close for faster time: ×%s at most", "Daha hızlı zaman için fazla yakın: en çok ×%s");
        lang.add("message.spacebreaker.ship.undocked", "Undocked", "Kenetten ayrıldı");
        lang.add("message.spacebreaker.ship.hard_landing", "Hard landing at %s m/s", "%s m/s ile sert iniş");
        lang.add("hud.spacebreaker.ship.emergency_countdown", "Emergency return in %s s (keep holding sneak)",
                "Acil dönüş: %s sn (çömelmeyi basılı tut)");
        lang.add("message.spacebreaker.ship.emergency_return",
                "Emergency return: brought home with what was left in the tanks (%s m/s). Refuel before flying out again.",
                "Acil dönüş: tanklarda kalanla eve getirildin (%s m/s). Yeniden çıkmadan önce yakıt al.");
        lang.add("hud.spacebreaker.ship.pocket_edge", "Edge of the station's orbit: press %s to set out on a journey",
                "İstasyon yörüngesinin sınırı: yolculuğa çıkmak için %s tuşuna bas");
        lang.add("message.spacebreaker.ship.fuel_low", "Fuel at %s%%: %s m/s of Δv left", "Yakıt %%%s: %s m/s Δv kaldı");
        lang.add("message.spacebreaker.ship.fuel_low_return", "Fuel at %s%%: %s m/s of Δv left; getting back to the station takes about %s m/s",
                "Yakıt %%%s: %s m/s Δv kaldı; istasyona dönüş yaklaşık %s m/s ister");
        lang.add("message.spacebreaker.ship.hint_move", "Spacecraft: %s/%s thrust along your view, %s/%s sideways, %s up",
                "Uzay aracı: %s/%s bakış yönünde itki, %s/%s yana, %s yukarı");
        lang.add("message.spacebreaker.ship.hint_assist", "%s flight assist (landing help near the ground), %s/%s time warp",
                "%s uçuş desteği (yere yakınken iniş yardımı), %s/%s zaman hızı");
        lang.add("message.spacebreaker.ship.hint_orbit", "%s: set out at the station orbit's edge / back into it from space; hold %s 3 s in space: emergency return",
                "%s: istasyon yörüngesinin sınırında yolculuğa çık / uzaydan geri dön; uzayda %s 3 sn: acil dönüş");
        lang.add("hud.spacebreaker.ship.landing_assist", "LANDING ASSIST", "İNİŞ DESTEĞİ");
        lang.add("hud.spacebreaker.ship.pocket_ready", "Station orbit: press %s", "İstasyon yörüngesi: %s tuşuna bas");
        lang.add("hud.spacebreaker.ship.warp", "Time ×%s", "Zaman ×%s");
    }
}
