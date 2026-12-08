package parzival.cataclysm.compat;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.overlay.vampire.ThresholdCurse;
import parzival.cataclysm.compat.speech.SpeechPack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Scott asking at a door, and its owner answering, out loud over Simple Voice Chat.
 *
 * <p>With the speech pack installed on the server ({@link SpeechPack}) the words are recognised: the audio
 * of the few players worth listening to — Scott at a door that bars him, and the owners he is waiting on —
 * is decoded here and handed to the speech worker, and "Can I come in?" knocks while "Yes, of course, come
 * in" opens the door. Everyone else's audio is not touched. Without the pack, Voice Chat can only say that
 * someone is speaking, so Scott talking at a door is a knock and the owner answers with a click or in chat.
 * See {@link ThresholdCurse}.</p>
 *
 * <p>Reached only through the {@code voicechat} entrypoint in {@code fabric.mod.json}, which only Voice Chat
 * reads — without it this class is never loaded. Everything here runs on Voice Chat's threads.</p>
 */
public final class ThresholdVoiceChatPlugin implements VoicechatPlugin {

    /** Speaker → their decoder. Opus decoding keeps state from one packet to the next. */
    private static final Map<UUID, OpusDecoder> DECODERS = new ConcurrentHashMap<>();
    @Nullable
    private static volatile VoicechatApi api;

    @Override
    public String getPluginId() {
        return Cataclysm.MOD_ID;
    }

    @Override
    public void initialize(VoicechatApi voicechat) {
        api = voicechat;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, ThresholdVoiceChatPlugin::onMicrophone);
        registration.registerEvent(VoicechatServerStartedEvent.class,
                event -> ThresholdCurse.setVoiceDistance(event.getVoicechat().getVoiceChatDistance()));
        registration.registerEvent(PlayerDisconnectedEvent.class, event -> forget(event.getPlayerUuid()));
        registration.registerEvent(VoicechatServerStoppedEvent.class, event -> {
            DECODERS.values().forEach(OpusDecoder::close);
            DECODERS.clear();
        });
    }

    /** One 20 ms packet of someone's voice. */
    private static void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null || sender.getPlayer() == null) return;
        UUID speaker = sender.getPlayer().getUuid();

        if (!ThresholdCurse.understandsSpeech()) {
            ThresholdCurse.onVoiceActivity(speaker);
            return;
        }
        if (!ThresholdCurse.isListeningTo(speaker)) {
            forget(speaker);
            return;
        }

        byte[] opus = event.getPacket().getOpusEncodedData();
        OpusDecoder decoder = DECODERS.get(speaker);
        if (opus.length == 0) {
            // Voice Chat's end of transmission: the speaker let go of the key or fell silent.
            if (decoder != null) decoder.resetState();
            SpeechPack.end(speaker);
            return;
        }
        if (decoder == null) {
            VoicechatApi voicechat = api;
            if (voicechat == null) return;
            decoder = voicechat.createDecoder();
            if (decoder == null) return;
            DECODERS.put(speaker, decoder);
        }
        SpeechPack.feed(speaker, decoder.decode(opus));
    }

    /** No longer worth listening to, or gone: free their decoder and recognizer. */
    private static void forget(UUID speaker) {
        OpusDecoder decoder = DECODERS.remove(speaker);
        if (decoder == null) return;
        decoder.close();
        SpeechPack.forget(speaker);
    }
}
