package com.example.zombietactics.voice;

import com.example.zombietactics.VoiceHearing;
import com.example.zombietactics.ZombieTactics;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@ForgeVoicechatPlugin
public class ZombieVoicePlugin implements VoicechatPlugin {
    private final Map<UUID, OpusDecoder> decoders = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return ZombieTactics.MODID;
    }

    @Override
    public void initialize(VoicechatApi api) {
        VoiceHearing.available = true;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
        registration.registerEvent(PlayerDisconnectedEvent.class, e -> close(e.getPlayerUuid()));
        registration.registerEvent(VoicechatServerStoppedEvent.class, e -> decoders.keySet().forEach(this::close));
    }

    private void close(UUID id) {
        OpusDecoder decoder = decoders.remove(id);
        if (decoder != null) {
            synchronized (decoder) {
                decoder.close();
            }
        }
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection connection = event.getSenderConnection();
        if (connection == null) {
            return;
        }
        UUID id = connection.getPlayer().getUuid();
        MicrophonePacket packet = event.getPacket();
        byte[] opus = packet.getOpusEncodedData();

        OpusDecoder decoder = decoders.computeIfAbsent(id, k -> event.getVoicechat().createDecoder());
        short[] pcm;
        synchronized (decoder) {
            if (decoder.isClosed()) {
                return;
            }
            if (opus == null || opus.length == 0) {
                decoder.resetState();
                return;
            }
            pcm = decoder.decode(opus);
        }
        VoiceHearing.report(id, pcm, packet.isWhispering());
    }
}
