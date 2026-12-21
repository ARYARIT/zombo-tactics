package com.example.zombietactics.client;

import com.example.zombietactics.SquadDebugPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ClientPayloadHandler {
    private ClientPayloadHandler() {}

    public static void handle(SquadDebugPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientDebugRenderer.accept(payload));
    }
}
