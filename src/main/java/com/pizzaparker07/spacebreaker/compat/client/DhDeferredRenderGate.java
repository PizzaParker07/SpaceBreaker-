package com.pizzaparker07.spacebreaker.compat.client;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeDeferredRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;

/**
 * The second half of {@link DhRenderGate}: Distant Horizons draws its translucent LOD terrain (water above all) in a
 * deferred pass of its own when a shader pack asks it to defer transparency (Iris does), announced by
 * {@link DhApiBeforeDeferredRenderEvent}, which DH fires by its own class: a listener bound for the plain
 * before-render event never hears it. Without this gate the opaque LODs vanished but the LOD water stayed, a pale
 * square sheet 4096 blocks across, over the planet ball high in a climb. Only loaded by {@link DhCompat} once DH's
 * classes are known to be there; it follows {@link DhRenderGate#closed}.
 */
public final class DhDeferredRenderGate extends DhApiBeforeDeferredRenderEvent {
    private static boolean installed;

    static void install() {
        if (!installed) {
            DhApi.events.bind(DhApiBeforeDeferredRenderEvent.class, new DhDeferredRenderGate());
            installed = true;
        }
    }

    @Override
    public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
        if (DhRenderGate.closed) {
            event.cancelEvent();
        }
    }
}
