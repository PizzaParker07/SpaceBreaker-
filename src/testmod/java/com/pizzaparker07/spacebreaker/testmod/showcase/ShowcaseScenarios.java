package com.pizzaparker07.spacebreaker.testmod.showcase;

import java.util.Map;
import java.util.TreeMap;

/** All showcase scenarios by name (-Pscenario=<name>). Add one line per scenario. */
public final class ShowcaseScenarios {
    private static final Map<String, ShowcaseScenario> ALL = new TreeMap<>();

    static {
        ALL.put("style_sample", new StyleSampleScenario());
        ALL.put("suit", new SuitScenario());
        ALL.put("suit_moon", new SuitMoonScenario());
        ALL.put("suit_tiers", new SuitTiersScenario());
        ALL.put("suit_eva_moon", new SuitEvaScenario(com.pizzaparker07.spacebreaker.content.moon.MoonModule.MOON, "eva_moon",
                () -> com.pizzaparker07.spacebreaker.content.moon.MoonModule.LUNAR_REGOLITH.get().defaultBlockState()));
        ALL.put("suit_eva_mars", new SuitEvaScenario(com.pizzaparker07.spacebreaker.content.mars.MarsModule.MARS, "eva_mars",
                () -> com.pizzaparker07.spacebreaker.content.mars.MarsModule.MARTIAN_REGOLITH.get().defaultBlockState()));
        ALL.put("suit_eva_halley", new SuitEvaScenario(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                com.pizzaparker07.spacebreaker.Spacebreaker.id("halley")), "eva_halley", () -> com.pizzaparker07.spacebreaker.content.belt.Comets.HALLEY.soil.get().defaultBlockState(), true));
        ALL.put("suit_eva_67p", new SuitEvaScenario(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                com.pizzaparker07.spacebreaker.Spacebreaker.id("churyumov_gerasimenko")), "eva_67p", () -> com.pizzaparker07.spacebreaker.content.belt.Comets.CHURYUMOV.soil.get().defaultBlockState(), true));
        ALL.put("suit_capsule", new SuitCapsuleScenario());
        ALL.put("base_airlock", new BaseAirlockScenario());
        ALL.put("cockpit_hud", new CockpitScenario());
        ALL.put("suit_eva_titan", new SuitEvaScenario(com.pizzaparker07.spacebreaker.content.saturn.SaturnModule.TITAN, "eva_titan",
                net.minecraft.world.level.block.Blocks.PACKED_ICE::defaultBlockState));
        ALL.put("suit_eva_orbit", new SuitEvaScenario(com.pizzaparker07.spacebreaker.content.rocketry.nav.Location.Orbits.EARTH_ORBIT, "eva_orbit",
                net.minecraft.world.level.block.Blocks.IRON_BLOCK::defaultBlockState));
        ALL.put("blueprint", new BlueprintScenario());
        ALL.put("industry", new IndustryScenario());
        ALL.put("rover_moon", new RoverScenario(com.pizzaparker07.spacebreaker.content.moon.MoonModule.MOON, false));
        ALL.put("rover_mars", new RoverScenario(com.pizzaparker07.spacebreaker.content.mars.MarsModule.MARS, true));
        ALL.put("amphibious_earth", new AmphibiousScenario(net.minecraft.world.level.Level.OVERWORLD, false));
        ALL.put("amphibious_titan", new AmphibiousScenario(com.pizzaparker07.spacebreaker.content.saturn.SaturnModule.TITAN, true));
        ALL.put("solar_dust", new SolarDustScenario());
        ALL.put("machine_lineup", new MachineLineupScenario());
        ALL.put("flagship", new FlagshipScenario());
        ALL.put("inner_creatures", new InnerCreatureLineupScenario());
        ALL.put("item_duct", new ItemDuctScenario());
        ALL.put("moon", new MoonScenario());
        ALL.put("sky_planets", new SkyPlanetsScenario(false));
        ALL.put("sky_planets_mars", new SkyPlanetsScenario(true));
        ALL.put("coma_sky", new ComaSkyScenario());
        ALL.put("research", new ResearchScenario());
        ALL.put("mars", new MarsScenario());
        ALL.put("mars_dust", new MarsDustScenario());
        ALL.put("mars_frost", new MarsFrostScenario());
        ALL.put("mercury_sunrise", new MercurySunriseScenario());
        ALL.put("mars_clouds", new MarsCloudsScenario());
        ALL.put("mars_earth", new MarsEarthScenario());
        ALL.put("daycycle_mars", new InnerDayCycleScenario(com.pizzaparker07.spacebreaker.content.mars.MarsModule.MARS, "mars", Double.NaN));
        ALL.put("daycycle_venus", new InnerDayCycleScenario(com.pizzaparker07.spacebreaker.content.venus.VenusModule.VENUS, "venus_clouds", 222));
        ALL.put("daycycle_mercury", new InnerDayCycleScenario(com.pizzaparker07.spacebreaker.content.mercury.MercuryModule.MERCURY, "mercury", Double.NaN));
        ALL.put("phobos", new MarsMoonScenario(false));
        ALL.put("deimos", new MarsMoonScenario(true));
        ALL.put("venus", new VenusScenario());
        ALL.put("mercury", new MercuryScenario());
        ALL.put("inner_orbit", new InnerOrbitScenario());
        ALL.put("rocketry", new RocketryScenario());
        ALL.put("compat", new CompatScenario());
        ALL.put("perf", new PerfScenario());
        ALL.put("lod", new LodScenario());
        ALL.put("blocky_lod", new BlockyLodScenario());
        ALL.put("space_scene", new SpaceSceneScenario());
        ALL.put("spaceflight", new SpaceflightScenario());
        ALL.put("journey", new JourneyScenario());
        ALL.put("spacecraft_model", new SpacecraftModelScenario());
        ALL.put("ship_garage", new ShipGarageScenario());
        ALL.put("jei", new JeiScenario(true));
        ALL.put("emi", new JeiScenario(false));
        ALL.put("info", new InfoOverlayScenario());
        ALL.put("belt", new BeltScenario(false));
        ALL.put("vesta", new BeltScenario(true));
        ALL.put("jovian", new JovianScenario("europa"));
        ALL.put("io", new JovianScenario("io"));
        ALL.put("ganymede", new JovianScenario("ganymede"));
        ALL.put("callisto", new JovianScenario("callisto"));
        ALL.put("saturnian", new SaturnianScenario(false));
        ALL.put("enceladus", new SaturnianScenario(true));
        ALL.put("miranda", new MirandaScenario());
        ALL.put("ariel", new ArielScenario());
        ALL.put("titania", new TitaniaScenario());
        ALL.put("umbriel", new UmbrielScenario());
        ALL.put("oberon", new OberonScenario());
        ALL.put("nix", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.pluto.PlutoMoonlets.NIX, null, 0, 0));
        ALL.put("hydra", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.pluto.PlutoMoonlets.HYDRA, null, 0, 0));
        ALL.put("churyumov_gerasimenko", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.Comets.CHURYUMOV, null, 0, 0));
        ALL.put("encke", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.Comets.ENCKE, null, 0, 0));
        ALL.put("halley", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.Comets.HALLEY, null, 0, 0));
        ALL.put("tempel_1", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.Comets.TEMPEL, "smooth_plain", com.pizzaparker07.spacebreaker.content.belt.Comets.tempelPlain().x(), com.pizzaparker07.spacebreaker.content.belt.Comets.tempelPlain().latitude()));
        ALL.put("bennu", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.BENNU, null, 0, 0));
        ALL.put("ryugu", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.RYUGU, "equatorial_ridge", 0, 0));
        ALL.put("eros", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.EROS, "himeros", com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.himeros().x(), com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.himeros().latitude()));
        ALL.put("itokawa", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.ITOKAWA, "muses_sea", com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.musesSea().x(), com.pizzaparker07.spacebreaker.content.belt.NearEarthAsteroids.musesSea().latitude()));
        ALL.put("nereid", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.neptune.Nereid.NEREID, null, 0, 0));
        ALL.put("proteus", new TinyMoonScenario(com.pizzaparker07.spacebreaker.content.neptune.Proteus.PROTEUS, "pharos_basin",
                com.pizzaparker07.spacebreaker.content.neptune.Proteus.pharos().x(), com.pizzaparker07.spacebreaker.content.neptune.Proteus.pharos().latitude()));
        ALL.put("perf_outer", new OuterPerfScenario());
        ALL.put("outer_creatures", new OuterCreaturesScenario());
        ALL.put("moon_creatures", new MoonCreaturesScenario());
        ALL.put("moon_survey", new MoonSurveyScenario());
        ALL.put("outer_survey", new OuterSurveyScenario());
        ALL.put("inner_survey_mars", InnerSurveyScenario.mars());
        ALL.put("inner_survey_venus", InnerSurveyScenario.venus());
        ALL.put("inner_survey_mercury", InnerSurveyScenario.mercury());
        ALL.put("inner_survey_phobos", InnerSurveyScenario.phobos());
        ALL.put("inner_survey_deimos", InnerSurveyScenario.deimos());
        ALL.put("scan_outer", new OuterScanScenario());
        ALL.put("triton", new TritonScenario());
        ALL.put("pluto", new PlutoScenario(false));
        ALL.put("charon", new PlutoScenario(true));
        ALL.put("qa_playthrough", new QaPlaythroughScenario(new RocketryScenario()));
        ALL.put("qa_launch", new QaLaunchScenario(new RocketryScenario()));
        ALL.put("qa_hud_overlay", new QaHudOverlayScenario());
        ALL.put("qa_ui", new QaUiScenario());
        ALL.put("qa_low_gravity", new QaLowGravityScenario());
        ALL.put("qa_crew_hidden", new QaCrewHiddenScenario());
        ALL.put("qa_seamless", new QaSeamlessScenario(new RocketryScenario()));
        ALL.put("qa_seamless_dh", new QaSeamlessDhScenario(new QaSeamlessScenario(new RocketryScenario())));
        ALL.put("qa_station_play", new QaStationPlayScenario());
    }

    public static ShowcaseScenario get(String name) {
        ShowcaseScenario scenario = ALL.get(name);
        if (scenario == null) {
            throw new IllegalArgumentException("Unknown showcase scenario '" + name + "', known: " + ALL.keySet());
        }
        return scenario;
    }

    private ShowcaseScenarios() {
    }
}
