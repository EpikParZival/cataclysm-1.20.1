package parzival.cataclysm.compat.speech;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Speech recognition, when the speech pack ({@code cataclysm-speech-*.jar}) is installed.
 *
 * <p>The pack has no code: it brings Vosk, as a nested library, and a Vosk model per language, as zips. This
 * class finds the pack by its mod id, unpacks the models once into {@code cataclysm-speech/} in the game
 * directory (Vosk reads a model from disk, not from inside a jar), and runs one worker thread that turns
 * 48 kHz audio into heard phrases. Nothing here is on the server thread, and nothing is on Voice Chat's
 * thread beyond putting audio on a queue.</p>
 *
 * <p><b>Every language listens at once</b>: each speaker gets one recognizer per model, all fed the same
 * audio, each hearing only its own grammar. Nobody has to say which language they are about to speak. What
 * each language made of one utterance is reported <em>together</em>, when the speaker pauses, because they
 * disagree: English "no, go away" is heard by the Dutch model as "oke". Whoever reads them has to weigh
 * them against each other, which is what the confidence in {@link Heard} is for.</p>
 *
 * <p>The models are loaded when someone first needs listening to and unloaded after
 * {@value #MODEL_IDLE_MINUTES} minutes with nobody to listen to, so their memory is only spent around the
 * times Scott is at a door. If Vosk cannot start — no build for this machine, a damaged pack — that is
 * logged once and {@link #usable()} turns false for the rest of the run; callers fall back to treating
 * speech as a knock.</p>
 */
public final class SpeechPack {

    public static final String MOD_ID = "cataclysm_speech";
    private static final String MODELS_KEY = "cataclysm:speech_models";
    private static final String UNPACKED_MARKER = ".unpacked";

    /** Voice Chat sends nothing while nobody speaks, so a gap this long ends what was being said. */
    private static final long UTTERANCE_GAP_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
    private static final long STREAM_IDLE_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final int MODEL_IDLE_MINUTES = 10;
    private static final long MODEL_IDLE_NANOS = TimeUnit.MINUTES.toNanos(MODEL_IDLE_MINUTES);
    /** Thirty seconds of 20 ms packets. Beyond that audio is dropped, not queued. */
    private static final int MAX_QUEUED = 1500;

    private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded(MOD_ID);

    private static volatile boolean broken;
    private static volatile Map<String, String> grammars = Map.of();
    private static volatile BiConsumer<UUID, List<Heard>> heardBy = (speaker, phrases) -> {
    };

    private static final LinkedBlockingQueue<Work> QUEUE = new LinkedBlockingQueue<>();
    @Nullable
    private static volatile Thread worker;
    /** Bumped to retire the running worker; each worker stops once it is no longer the current one. */
    private static volatile int generation;

    /** What one language made of one utterance, and how sure it was of its weakest word (0..1). */
    public record Heard(String language, String text, double confidence) {
    }

    /** Something for the worker: audio, the end of an utterance ({@code audio == null}), or setup. */
    private record Work(@Nullable UUID speaker, @Nullable short[] audio, boolean forget) {
    }

    private SpeechPack() {
    }

    /** Whether the speech pack is installed at all. */
    public static boolean present() {
        return PRESENT;
    }

    /** Installed, and has not failed to start. */
    public static boolean usable() {
        return PRESENT && !broken;
    }

    /**
     * The phrases to listen for, as a Vosk grammar per language, and who to tell what was heard. A model
     * whose language is not in this map is never loaded. Heard phrases arrive on the worker thread.
     */
    public static void configure(Map<String, String> grammarsByLanguage, BiConsumer<UUID, List<Heard>> onHeard) {
        grammars = Map.copyOf(grammarsByLanguage);
        heardBy = onHeard;
    }

    /** 20 ms of 48 kHz mono audio from this speaker. Any thread. */
    public static void feed(UUID speaker, short[] audio) {
        if (!usable() || QUEUE.size() >= MAX_QUEUED) return;
        start();
        QUEUE.offer(new Work(speaker, audio, false));
    }

    /** The speaker has stopped talking. Any thread. */
    public static void end(UUID speaker) {
        if (!usable()) return;
        start();
        QUEUE.offer(new Work(speaker, null, false));
    }

    /** The speaker has gone; drop their recognizers. Any thread. */
    public static void forget(UUID speaker) {
        if (worker != null) QUEUE.offer(new Work(speaker, null, true));
    }

    /** Someone may be about to speak: load the models now, so the first words are not waited on. */
    public static void prepare() {
        if (!usable()) return;
        start();
        QUEUE.offer(new Work(null, null, false));
    }

    /** The server is stopping: free the models and end the worker. */
    public static synchronized void shutdown() {
        if (worker == null) return;
        generation++;
        QUEUE.clear();
        worker = null;
    }

    private static synchronized void start() {
        if (worker != null) return;
        int mine = generation;
        worker = new Thread(() -> run(mine), "Cataclysm speech");
        worker.setDaemon(true);
        worker.setPriority(Thread.NORM_PRIORITY - 1);
        worker.start();
    }

    // -------------------------------------------------------------------------
    // The worker
    // -------------------------------------------------------------------------

    private static void run(int mine) {
        Listening listening = new Listening();
        try {
            while (generation == mine) {
                Work work = QUEUE.poll(100, TimeUnit.MILLISECONDS);
                long now = System.nanoTime();
                if (work != null) listening.handle(work, now);
                listening.sweep(now);
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError failure) {
            fail(failure);
        } finally {
            listening.close();
        }
    }

    private static void fail(Throwable failure) {
        broken = true;
        QUEUE.clear();
        Cataclysm.LOGGER.error("Speech: the recognizer stopped working, so speaking at a door will only knock "
                + "until the server restarts.", failure);
    }

    /** One speaker's audio on its way to their recognizers, one per language. */
    private static final class Stream {
        final UUID speaker;
        final Decimator decimator = new Decimator();
        final Map<String, VoskEngine.Listener> listeners = new LinkedHashMap<>();
        /** What each language has heard so far in the utterance being spoken. */
        final Map<String, Heard> saidSoFar = new LinkedHashMap<>();
        long lastAudio;
        boolean talking;

        Stream(UUID speaker) {
            this.speaker = speaker;
        }

        /** A recognizer finished a phrase: keep it, joined to whatever it has already heard this utterance. */
        void add(String language, VoskEngine.Phrase phrase) {
            saidSoFar.merge(language, new Heard(language, phrase.text(), phrase.confidence()),
                    (before, now) -> new Heard(language, before.text() + " " + now.text(),
                            Math.min(before.confidence(), now.confidence())));
        }

        void close() {
            listeners.values().forEach(VoskEngine.Listener::close);
            listeners.clear();
            saidSoFar.clear();
        }
    }

    /** The worker's state. Only ever touched by the worker thread. */
    private static final class Listening {

        /** Language → its loaded model; empty until the first speaker, and again after idling. */
        private final Map<String, VoskEngine> engines = new LinkedHashMap<>();
        private final Map<UUID, Stream> streams = new HashMap<>();
        private long lastUse = System.nanoTime();

        void handle(Work work, long now) {
            lastUse = now;
            if (work.speaker() == null) {
                engines();
                return;
            }
            if (work.forget()) {
                Stream gone = streams.remove(work.speaker());
                if (gone != null) gone.close();
                return;
            }

            Stream stream = streams.computeIfAbsent(work.speaker(), Stream::new);
            stream.lastAudio = now;
            if (work.audio() == null) {
                finish(stream);
                return;
            }

            Map<String, VoskEngine> loaded = engines();
            if (loaded.isEmpty()) return;
            if (stream.listeners.isEmpty()) {
                loaded.forEach((language, engine) -> stream.listeners.put(language, engine.listen()));
            }
            stream.talking = true;
            short[] audio = stream.decimator.process(work.audio());
            stream.listeners.forEach((language, listener) -> {
                VoskEngine.Phrase phrase = listener.accept(audio);
                if (phrase != null) stream.add(language, phrase);
            });
        }

        void sweep(long now) {
            for (Iterator<Stream> it = streams.values().iterator(); it.hasNext(); ) {
                Stream stream = it.next();
                if (stream.talking && now - stream.lastAudio > UTTERANCE_GAP_NANOS) finish(stream);
                if (now - stream.lastAudio > STREAM_IDLE_NANOS) {
                    stream.close();
                    it.remove();
                }
            }
            if (!engines.isEmpty() && streams.isEmpty() && now - lastUse > MODEL_IDLE_NANOS) {
                engines.values().forEach(VoskEngine::close);
                engines.clear();
                Cataclysm.LOGGER.info("Speech: models unloaded after {} minutes unused", MODEL_IDLE_MINUTES);
            }
        }

        /** The speaker has paused: every language has had the whole utterance, so hand them over together. */
        private void finish(Stream stream) {
            if (!stream.talking) return;
            stream.listeners.forEach((language, listener) -> {
                VoskEngine.Phrase phrase = listener.finish();
                if (phrase != null) stream.add(language, phrase);
            });
            stream.talking = false;
            stream.decimator.reset();
            if (stream.saidSoFar.isEmpty()) return;
            List<Heard> heard = List.copyOf(stream.saidSoFar.values());
            stream.saidSoFar.clear();
            heardBy.accept(stream.speaker, heard);
        }

        /** The models, loading them the first time they are wanted. Empty means they could not be loaded. */
        private Map<String, VoskEngine> engines() {
            if (!engines.isEmpty() || broken) return engines;
            Map<String, String> wanted = grammars;
            try {
                for (Map.Entry<String, Path> model : unpackModels(wanted.keySet()).entrySet()) {
                    long start = System.nanoTime();
                    engines.put(model.getKey(), VoskEngine.open(model.getValue(), wanted.get(model.getKey())));
                    Cataclysm.LOGGER.info("Speech: {} model loaded in {} ms", model.getKey(),
                            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
                }
            } catch (Exception | LinkageError failure) {
                broken = true;
                QUEUE.clear();
                engines.values().forEach(VoskEngine::close);
                engines.clear();
                Cataclysm.LOGGER.error("Speech: could not start the speech recognizer, so speaking at a door will "
                        + "only knock. Vosk has builds for Linux and Windows on x64 only.", failure);
            }
            return engines;
        }

        void close() {
            streams.values().forEach(Stream::close);
            streams.clear();
            engines.values().forEach(VoskEngine::close);
            engines.clear();
        }
    }

    // -------------------------------------------------------------------------
    // The models on disk
    // -------------------------------------------------------------------------

    /**
     * The pack's models for the languages asked for, unpacked into {@code <game dir>/cataclysm-speech/}.
     * A model is unpacked again only when the zip in the pack is a different size from the one last unpacked.
     */
    private static Map<String, Path> unpackModels(Iterable<String> languages) throws IOException {
        ModContainer pack = FabricLoader.getInstance().getModContainer(MOD_ID)
                .orElseThrow(() -> new IOException("the speech pack is not installed"));
        CustomValue listed = pack.getMetadata().getCustomValue(MODELS_KEY);
        if (listed == null || listed.getType() != CustomValue.CvType.OBJECT) {
            throw new IOException("the speech pack lists no models under " + MODELS_KEY);
        }
        CustomValue.CvObject models = listed.getAsObject();

        Path root = FabricLoader.getInstance().getGameDir().resolve("cataclysm-speech").toAbsolutePath().normalize();
        Map<String, Path> unpacked = new LinkedHashMap<>();
        for (String language : languages) {
            CustomValue named = models.get(language);
            if (named == null || named.getType() != CustomValue.CvType.STRING) {
                Cataclysm.LOGGER.warn("Speech: the pack has no {} model, so nothing is heard in {}", language, language);
                continue;
            }
            Path zip = pack.findPath(named.getAsString())
                    .orElseThrow(() -> new IOException(named.getAsString() + " is not in the speech pack"));
            unpacked.put(language, unpack(zip, root));
        }
        if (unpacked.isEmpty()) throw new IOException("the speech pack has no model for any language spoken here");
        return unpacked;
    }

    private static Path unpack(Path zip, Path root) throws IOException {
        Path model = root.resolve(zip.getFileName().toString().replaceFirst("\\.zip$", ""));
        Path marker = model.resolve(UNPACKED_MARKER);
        String stamp = Long.toString(Files.size(zip));
        if (Files.isRegularFile(marker) && Files.readString(marker).trim().equals(stamp)) return model;

        Cataclysm.LOGGER.info("Speech: unpacking {} into {}", zip.getFileName(), root);
        try (InputStream raw = Files.newInputStream(zip);
             ZipInputStream in = new ZipInputStream(new BufferedInputStream(raw))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                Path target = root.resolve(entry.getName()).normalize();
                if (!target.startsWith(root)) throw new IOException("unsafe path in the model zip: " + entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        if (!Files.isDirectory(model)) throw new IOException("the model zip has no " + model.getFileName() + " folder");
        Files.writeString(marker, stamp);
        return model;
    }
}
