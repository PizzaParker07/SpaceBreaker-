package com.pizzaparker07.spacebreaker.compat.client;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;

/**
 * Holds Distant Horizons' fog pass back by cancelling its before-fog event, like {@link DhRenderGate} for its LOD
 * pass: no DH setting is touched, so nothing can be saved to the player's config. Only loaded by {@link DhCompat}
 * once DH's classes are known to be there.
 */
public final class DhFogGate extends DhApiBeforeFogRenderEvent {
    static volatile boolean closed;
    /** 0..1: how far LOD terrain is faded into {@link #fadeColor} through DH's far fog (0 = DH's own fog). */
    static volatile float fade;
    static volatile int fadeColor;
    private static boolean installed;

    /** Registers the gate with DH once; it stays registered and only acts while {@link #closed}. */
    static void install() {
        if (!installed) {
            DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new DhFogGate());
            installed = true;
        }
    }

    @Override
    public void beforeRender(DhApiCancelableEventParam<DhApiBeforeFogRenderEvent.EventParam> event) {
        if (closed) {
            event.cancelEvent();
            return;
        }
        float f = fade;
        if (f <= 0F) {
            return;
        }
        // pull DH's far fog in towards the camera and thicken it to opaque, in the given colour: LOD terrain fades out
        // as a whole instead of vanishing in one frame (only this frame's copy of the fog settings is changed)
        var fog = event.value.getFogRenderParam();
        var orig = event.value.getOriginalFogRenderParam();
        float start = orig.getFarFogStartPercent(), end = orig.getFarFogEndPercent();
        fog.setFarFogStartPercent(start * (1F - f));
        fog.setFarFogEndPercent(Math.max(0.001F, end * (1F - f)));
        fog.setFarFogMinThickness(orig.getFarFogMinThickness() + (1F - orig.getFarFogMinThickness()) * f);
        fog.setFarFogMaxThickness(orig.getFarFogMaxThickness() + (1F - orig.getFarFogMaxThickness()) * f);
        java.awt.Color o = orig.getFogColor();
        int c = fadeColor;
        fog.setFogColor(new java.awt.Color(
                lerp(o.getRed(), (c >> 16) & 255, f), lerp(o.getGreen(), (c >> 8) & 255, f), lerp(o.getBlue(), c & 255, f)));
    }

    private static int lerp(int a, int b, float t) {
        return Math.max(0, Math.min(255, Math.round(a + (b - a) * t)));
    }
}
