package parzival.cataclysm.character.build.domain.overlay.vampire.threshold;

import com.google.gson.JsonArray;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What counts as asking to come in, and as answering, typed in chat or said aloud, in English and Dutch.
 *
 * <p>Matching is on whole words after {@link #normalize}, so "Yes, of course — come in!" says "come in".
 * Typed chat is matched against every language at once. Speech is matched the same way, but each language
 * also has a <b>grammar</b> ({@link #grammarJson}): its recognizer is given that list of phrases plus
 * {@code [unk]} and so picks among them or hears nothing. It never transcribes anything else, which is what
 * makes a small model reliable at a door with the wind and a nether portal humming.</p>
 *
 * <p>Answers come in two strengths. A <b>clear</b> one — "come in", "stay out" — answers whoever is waiting,
 * wherever the host is. A <b>bare</b> "yes" or "no" could be said to anyone, so it counts only aloud, only
 * soon after the asking, only from within earshot of the door, and only as the whole of what was said; see
 * {@code ThresholdCurse}.</p>
 */
public final class ThresholdPhrases {

    public enum Answer {
        NONE(false, false),
        /** "Come in" — clear, and yes. */
        WELCOME(true, true),
        /** "Yes", "ja" — yes, if it was said to him. */
        YES(true, false),
        /** "Go away", "blijf buiten" — clear, and no. */
        REFUSAL(false, true),
        /** "No", "nee" — no, if it was said to him. */
        NO(false, false);

        public final boolean yes;
        public final boolean clear;

        Answer(boolean yes, boolean clear) {
            this.yes = yes;
            this.clear = clear;
        }
    }

    /** One language's phrases, as they are spoken — the recognizer is given these words, apostrophes and all. */
    private record Lingo(List<String> asks, List<String> refusals, List<String> welcomes, List<String> nos,
                         List<String> yeses) {

        String grammarJson() {
            JsonArray grammar = new JsonArray();
            List.of(asks, refusals, welcomes, nos, yeses).stream()
                    .flatMap(List::stream)
                    .distinct()
                    .forEach(grammar::add);
            grammar.add("[unk]");
            return grammar.toString();
        }
    }

    private static final Lingo ENGLISH = new Lingo(
            List.of("can i come in", "may i come in", "could i come in", "can i come inside",
                    "may i come inside", "can i enter", "may i enter", "can we come in", "may we come in",
                    "let me in", "please let me in", "can you let me in", "could you let me in",
                    "will you let me in", "invite me in", "knock knock"),
            List.of("go away", "stay out", "stay outside", "keep out", "get lost", "don't come in",
                    "do not come in", "you may not come in", "you can not come in", "you cannot come in",
                    "you can't come in", "get out", "get out of my house", "leave my house",
                    "you are not welcome", "you're not welcome"),
            List.of("come in", "come on in", "come inside", "please come in", "yes come in",
                    "of course come in", "yes of course come in", "sure come in", "you may come in",
                    "you can come in", "you may enter", "you can enter", "welcome in"),
            List.of("no", "nope", "no you may not", "no you can not", "no you can't", "not now", "sorry no",
                    "never"),
            List.of("yes", "yeah", "yep", "sure", "of course", "yes of course", "yes please", "yeah sure",
                    "okay", "alright", "yes you may", "yes you can", "go ahead", "please do"));

    private static final Lingo DUTCH = new Lingo(
            List.of("mag ik binnenkomen", "mag ik binnen komen", "mag ik naar binnen", "mag ik erin",
                    "mag ik er in", "mag ik even binnen", "mag ik alsjeblieft binnenkomen",
                    "kan ik binnenkomen", "laat me binnen", "laat mij binnen", "laat me erin",
                    "doe eens open", "doe open"),
            List.of("ga weg", "ga weg hier", "blijf buiten", "wegwezen", "niet binnen", "niet naar binnen",
                    "er niet in", "je mag niet binnen", "je mag niet binnenkomen", "kom niet binnen",
                    "je komt er niet in", "eruit", "ga eruit", "ga mijn huis uit", "je moet weg",
                    "niet meer welkom"),
            List.of("kom binnen", "kom maar binnen", "kom er in", "kom erin", "kom er maar in", "kom maar",
                    "kom verder", "ja kom binnen", "natuurlijk kom binnen", "je mag binnen",
                    "je mag binnenkomen", "je mag erin", "welkom"),
            List.of("nee", "nee hoor", "nee joh", "niet nu", "nooit", "helaas niet"),
            // "oké" with its accent is not in the model's vocabulary; "oke" is.
            List.of("ja", "ja hoor", "jazeker", "natuurlijk", "tuurlijk", "prima", "oke", "ga je gang"));

    private static final Map<String, Lingo> LANGUAGES = new LinkedHashMap<>();

    static {
        LANGUAGES.put("en", ENGLISH);
        LANGUAGES.put("nl", DUTCH);
    }

    private static final List<String> ASKS = normalized(Lingo::asks);
    private static final List<String> REFUSALS = normalized(Lingo::refusals);
    private static final List<String> WELCOMES = normalized(Lingo::welcomes);
    private static final List<String> NOS = normalized(Lingo::nos);
    private static final List<String> YESES = normalized(Lingo::yeses);

    private ThresholdPhrases() {
    }

    /** Asking to come in, in any language. */
    public static boolean asks(String text) {
        return saysAny(normalize(text), ASKS);
    }

    /**
     * How this answers a request. Refusals are looked for first, so "don't come in" and "kom maar niet
     * binnen" are not taken for the "come in" and "kom maar" inside them; and asking is no answer, or
     * "can I come in?" would say "come in".
     *
     * <p>A bare yes or no has to be <em>all</em> that was said. A recognizer can only answer in its grammar's
     * words, so a sentence it does not know comes out as scraps of them — "I know, right?" is heard as
     * "i no alright" — and a "no" somewhere in a sentence means nothing.</p>
     */
    public static Answer answer(String text) {
        String said = normalize(text);
        if (saysAny(said, ASKS)) return Answer.NONE;
        if (saysAny(said, REFUSALS)) return Answer.REFUSAL;
        if (saysAny(said, WELCOMES)) return Answer.WELCOME;
        if (NOS.contains(said)) return Answer.NO;
        if (YESES.contains(said)) return Answer.YES;
        return Answer.NONE;
    }

    /** One language's attempt at one utterance, and how sure it was of it (0..1). */
    public record Said(String text, double confidence) {
    }

    /** An answer worth acting on, and the words it was heard in. */
    public record Reply(Answer answer, String words) {
    }

    /**
     * How clearly a bare "yes" or "no" has to have been heard, and how clearly a phrase that says what it
     * means. Both guard against one language hearing its own words in another's: over two voices and twelve
     * phrases, every genuine answer came back at 1.00, while "I know, right?" came back as the Dutch "nooit"
     * at 0.90 and as "eruit" — get out — at 0.47. A bare word is the easiest to mishear, so it is held
     * highest; a whole phrase, hardest, so a foreign accent is not turned away for want of a tenth.
     */
    private static final double BARE_CONFIDENCE = 0.95D;
    private static final double CLEAR_CONFIDENCE = 0.75D;

    /** What was asked, if any language heard asking. They all mean the same thing by it. */
    @Nullable
    public static String askedIn(List<Said> heard) {
        for (Said said : heard) {
            if (asks(said.text())) return said.text();
        }
        return null;
    }

    /**
     * What to make of one utterance that every language had a go at. They are weighed against each other
     * rather than believed one at a time, because only one of them is the language it was spoken in and the
     * rest are hearing their own words in it: English "no, go away" comes back from the Dutch model as "oke".
     *
     * <ul>
     *   <li>A <b>clear</b> answer beats a bare "yes" or "no", whichever language either came in.</li>
     *   <li>Both have to have been heard clearly enough — see {@link #BARE_CONFIDENCE}.</li>
     *   <li>Two answers of the same strength that contradict each other cancel out.</li>
     * </ul>
     *
     * @return the answer to act on; null for none, and for a contradiction
     */
    @Nullable
    public static Reply weigh(List<Said> heard) {
        Said best = null;
        Answer bestAnswer = Answer.NONE;
        for (Said said : heard) {
            Answer answer = answer(said.text());
            if (answer == Answer.NONE) continue;
            if (said.confidence() < (answer.clear ? CLEAR_CONFIDENCE : BARE_CONFIDENCE)) continue;
            boolean better = bestAnswer == Answer.NONE
                    || (answer.clear && !bestAnswer.clear)
                    || (answer.clear == bestAnswer.clear && said.confidence() > best.confidence());
            if (better) {
                best = said;
                bestAnswer = answer;
            }
        }
        if (best == null) return null;

        for (Said said : heard) {
            if (said == best) continue;
            Answer answer = answer(said.text());
            if (answer == Answer.NONE || answer.clear != bestAnswer.clear) continue;
            if (answer.yes != bestAnswer.yes) return null;
        }
        return new Reply(bestAnswer, best.text());
    }

    /** The languages phrases are known in, as the speech pack names its models. */
    public static Set<String> languages() {
        return LANGUAGES.keySet();
    }

    /** One language's phrases plus {@code [unk]}, as the JSON list Vosk takes; null for a language not known. */
    @Nullable
    public static String grammarJson(String language) {
        Lingo lingo = LANGUAGES.get(language.toLowerCase(Locale.ROOT));
        return lingo == null ? null : lingo.grammarJson();
    }

    /** Lower case, letters and digits only, single-spaced and padded, so phrases match on whole words. */
    static String normalize(String raw) {
        String letters = raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return " " + letters + " ";
    }

    private static boolean saysAny(String said, List<String> phrases) {
        for (String phrase : phrases) {
            if (said.contains(phrase)) return true;
        }
        return false;
    }

    private static List<String> normalized(Function<Lingo, List<String>> part) {
        List<String> all = new ArrayList<>();
        for (Lingo lingo : LANGUAGES.values()) {
            for (String phrase : part.apply(lingo)) all.add(normalize(phrase));
        }
        return List.copyOf(all);
    }
}
