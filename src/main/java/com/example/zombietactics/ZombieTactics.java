package com.example.zombietactics;

import com.example.zombietactics.client.ClientPayloadHandler;
import com.example.zombietactics.variant.ModEntities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(ZombieTactics.MODID)
public class ZombieTactics {
    public static final String MODID = "zombietactics";
    public static final String TAG = "zt_tactical";
    public static final String BOMBER_TNT_TAG = "zt_bomber_tnt";
    public static final String ALLOWED_TAG = "zt_allowed";

    public ZombieTactics(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modBus.addListener((ModConfigEvent.Loading e) -> applyConfig(e));
        modBus.addListener((ModConfigEvent.Reloading e) -> applyConfig(e));
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> Config.apply());
        ModEntities.ENTITY_TYPES.register(modBus);
        ModEntities.ITEMS.register(modBus);
        com.example.zombietactics.sound.ModSounds.SOUNDS.register(modBus);
        modBus.addListener(ModEntities::registerAttributes);
        modBus.addListener(ModEntities::onTab);
        modBus.addListener(this::onPayloads);
    }

    private static void applyConfig(ModConfigEvent event) {
        if (event.getConfig().getSpec() == Config.SPEC) {
            Config.apply();
        }
    }

    private void onPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(SquadDebugPayload.TYPE, SquadDebugPayload.CODEC, ClientPayloadHandler::handle);
    }
}
