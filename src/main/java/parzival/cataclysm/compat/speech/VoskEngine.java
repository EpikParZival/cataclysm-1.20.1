package parzival.cataclysm.compat.speech;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.IOException;
import java.nio.file.Path;

/**
 * The one class that touches Vosk, so nothing else loads a class the speech pack may not have brought.
 * Loaded only after {@link SpeechPack} has found the pack. Not thread-safe: the speech worker owns it.
 *
 * <p>Every listener is given the same grammar — a fixed list of phrases plus {@code [unk]} — and so
 * reports one of those phrases or nothing. It never transcribes what anyone says.</p>
 */
final class VoskEngine implements AutoCloseable {

    private final Model model;
    private final String grammar;

    private VoskEngine(Model model, String grammar) {
        this.model = model;
        this.grammar = grammar;
    }

    /**
     * Loads Vosk's native library, then the model. The first is what fails on a machine Vosk has no
     * build for, as an {@link UnsatisfiedLinkError} or a {@link NoClassDefFoundError}.
     */
    static VoskEngine open(Path modelDirectory, String grammar) throws IOException {
        LibVosk.setLogLevel(LogLevel.WARNINGS);
        return new VoskEngine(new Model(modelDirectory.toString()), grammar);
    }

    Listener listen() {
        Recognizer recognizer = new Recognizer(model, Decimator.OUT_RATE, grammar);
        // Per-word scores, so a phrase the model is unsure of can be told from one it is sure of.
        recognizer.setWords(true);
        return new Listener(recognizer);
    }

    @Override
    public void close() {
        model.close();
    }

    /** One speaker's recognizer. */
    static final class Listener implements AutoCloseable {

        private final Recognizer recognizer;

        private Listener(Recognizer recognizer) {
            this.recognizer = recognizer;
        }

        /** 16 kHz audio. Returns what was heard if an utterance ended inside it, otherwise null. */
        @Nullable
        Phrase accept(short[] audio) {
            if (audio.length == 0) return null;
            return recognizer.acceptWaveForm(audio, audio.length) ? heard(recognizer.getResult()) : null;
        }

        /** The speaker has stopped: whatever was heard since the last result, and a clean slate. */
        @Nullable
        Phrase finish() {
            Phrase heard = heard(recognizer.getFinalResult());
            recognizer.reset();
            return heard;
        }

        @Override
        public void close() {
            recognizer.close();
        }
    }

    /** What one recognizer made of one utterance, and how sure it was of the words it kept (0..1). */
    record Phrase(String text, double confidence) {
    }

    /**
     * {@code {"text": "[unk] can i come in", "result": [{"word": …, "conf": …}, …]}} → the words without the
     * {@code [unk]}s, and the <em>lowest</em> score among them — one badly guessed word is what turns a
     * phrase into a different one, so the weakest word is what the phrase is worth. Nothing heard → null.
     */
    @Nullable
    static Phrase heard(String json) {
        JsonElement parsed = JsonParser.parseString(json);
        if (!parsed.isJsonObject()) return null;
        JsonObject result = parsed.getAsJsonObject();
        if (!result.has("text")) return null;
        String text = result.get("text").getAsString().replace("[unk]", " ").trim().replaceAll("\\s+", " ");
        if (text.isEmpty()) return null;

        double confidence = 1.0D;
        if (result.has("result") && result.get("result").isJsonArray()) {
            for (JsonElement word : result.getAsJsonArray("result")) {
                if (!word.isJsonObject()) continue;
                JsonObject scored = word.getAsJsonObject();
                if (!scored.has("word") || "[unk]".equals(scored.get("word").getAsString())) continue;
                if (scored.has("conf")) confidence = Math.min(confidence, scored.get("conf").getAsDouble());
            }
        }
        return new Phrase(text, confidence);
    }
}
