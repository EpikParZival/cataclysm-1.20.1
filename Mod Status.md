# Cataclysm Mod — Status & System Overview

Fabric 1.20.1 · Yarn mappings `1.20.1+build.10` · Fabric Loader 0.20.1 · Fabric API 0.92.13 · Loom 1.17.21 on Gradle
9.5.1 (a Java 21 daemon) · Spell Engine 1.10.10 · Spell Power 1.6.1 · **dependencies brought up to date 2026-12-08**
(see "Dependencies" under Working on this mod; the build itself on 2026-10-21, "The environment" under the twelfth
round)

This file is the project's memory, and it is trusted — which is exactly why a stale line in it is worse
than a missing one. Twice now a note that had quietly gone out of date sent a whole round of work in the
wrong direction. When something here stops being true, change the line; don't append a correction below
it and leave the original standing.

## Contents

1. **Status at a glance** — what is built, what is open, what needs tidying
2. **Working on this mod** — deploying, testing with two clients, dependencies, rules learned the expensive way
3. **Characters** — spell books, the roster, Scorched Earth, Pillager King, Scott, the powers kill switch
4. **Cataclysm Block · Loyalty · Hurling · Egg Hunt · Bloodspark Rod**
5. **Morph System** — forms and traits (1–3), the shapeshifting power (4), the transformation (5), borrowed appearances (6)
6. **Dreamscapes** — scenes from the story, one dimension each, the stash in the player file, no powers in a dream
7. **Villager farming · other mixins and fixes · mixin count**
8. **Changelog** — the July 2026 god-powers and hurling session

---

## Status at a glance

| System | State |
|---|---|
| Character spell books and abilities | Built. **The registry is in its testing block — see Open** |
| Hotbar powers (Shapeshift for Parzival and Kjenta, Kjenta's Chaos Morph, Grand's Scorched Earth) | Built |
| Character build system (`character/build`: domains and their perks, powers, skills, traits; each character's build) | Structure only, 2026-11-13, on branch `build-system`: every character's powers, perks, skills and traits moved in (`character/type` keeps the character classes and Rafiu9's Illager; every item is in `item/`), no gameplay changed, nothing read a build then. Builds, and a dev server starts with every common mixin; the client not yet launched. 2026-12-06, on `fabric+1.20.1_dev`: lineage, standing and essence added, Grand's War God domain made War and his god strength taken off (a hero); compile-checked, nothing reads them yet. 2026-12-07: power styles (`style/PowerStyle`): a domain gives a style in its own class, general traits (how things form, sigils, sounds) that every power reads and draws its own way, so a power catches its user's style with nothing written for it; the outermost domain with one, else plain; colours stay the character's; told to every client; taken off the domains again on 2026-12-08 (fourth round, "Remove any domain styles for now"), all but the Mischief God's transformation (Parzival's `mischief` look), a transformation being a trait of its own since, a whole look by name, everybody else's the `default` look, to be tuned. 2026-12-08: a character can have a style of their own in their build, on top of their domains' (`.style`) or in place of it (`.styleInstead`); nobody has one yet; compile-checked, not played. 2026-12-08: Rafiu9's Illager RTS moved in as one power (`power/illagerrts/`, `IllagerRtsPower`), the Illager's build a Human base (for now) and that power; compile-checked, deployed, not played |
| Sorcery: held and thrown bolt, charge, beam and duel, parry, bubble; XP as mana (Parzival, Kjenta) | Played 2026-10-18 and 19 ("looks phenomenal"); third round played ("a masterpiece"); fourth played ("incredible"); fifth played ("looks amazing"); sixth 2026-10-20 (the clash with weight, a heavy view, Osu!-style circles, up to five in it and the fifth sets it off, its own score; the parry at once on the press and answered; the bubble mended with Z; fireworks; deaths; the hand at any field of view; the arm glow under shader packs; one hotbar container per power; three test commands), played ("incredibly peak"); seventh 2026-10-20 (pushing in a clash down to a touch, Z held no longer breaks it, the circles as Sorcery's own sigils, the parry answered with one press of X or Z, slimes not splitting, the hand in freecam and crawling, the bolt held in the hand, the bubble overcharged, a step on the air), played ("super awesome"); eighth 2026-10-21 (the clash a real tug of war with a HUD arrow and heavier shake, a chain of combos with kicks, a launcher, a smash down, shatters and juggles, the step paid for, sparring dummies), played ("really good so far"); ninth 2026-10-21 (curving bolts, spin shots after three bolts, the chain kept through a clash, the big hits paused and punched, a whole jump's step with square footprints, the arm flaring on every cast, the bolt further in, clearer tug chevrons, the chain's own sounds, a clash's beam coming in at whoever lets go or loses with time to shield for half), played; tenth 2026-10-21 (no shield: the winner's own beam goes on into whoever lets go or loses; the chain's panel beside the hotbar; left-click strikes the sigils and does nothing else in a clash; no UNSTABLE; a clash of five tears up the ground and leaves a crater), played; eleventh 2026-10-21 (a spin shot every third bolt that lands; the chain's panel clear of Arsenal's back slot; waits on the new moves and a list of every wait beside the spell slot; a clash of five ten seconds long in layers, ending in a crater and a glowing crystal formation, its debris tumbling spinning blocks; the spinning block's entity and renderer gone over), played; twelfth 2026-10-21 (a drawn crystal growing in the light in hard hits instead of the ground torn up, pulsing, imploding and bursting into a rain of magic; the spin shot every second bolt and on the stun blast too; the blowout; the firework; the bolt punch; shorter waits for a longer chain, a longer one after a miss; air hits harder; the stun blast curved; the clash's floor and the tug never pointing down; the rings quicker and the score with them; the bubble and the light kept out of the ground), played (all of it worked, after the environment update); thirteenth 2026-10-21 (weapons' own spells on their slot's number, no slot for a steak; a sorcerer's weapon glowing with the arm and their spells in their colours, with a flourish; the first-person arm glow and hand on a real install; the parry ring and held bolt unclipped; the bubble back in the ground, struck from outside, opponents kept out; no bolt during its wait; charging on middle mouse; the mending beams from the hands to the shell; the crystal's finale: growing on, overlays closing in, everyone drawn in, an implosion and magic raining from high up, with its own music), played ("looks really good, especially the crystal"); fourteenth 2026-10-21 (the crystal standing thirty seconds and gone, its finale shelved; a wait after the bubble and its ground line on the ground; the bolt fizzling in its wait, charged by the wheel or middle mouse, a longer wait for a miss only in a combo; the mending beams from the hands, both arms up in first person; Sorcery's combos on every slot, stronger and with sigils; the item glow the arm's own streams over it; Parzival's transformation green and lime; the duel shorter, counted in by ear, snapping when bent too far, the view counting for more), played ("everything seems to work fine"); fifteenth 2026-10-22 (character themes, the transformation in the character's two colours, the spins, lunge, plunge and juggle, a tough duel, the sigil rarer), not confirmed played; twentieth 2026-12-06 (the beam of one's own on X and Z held together or a long chain's finisher, 100 levels to start and drained down to nothing; clashes made of beams, a beam parried into one, nobody outside a clash able to touch those in it; Z only the stun blast; powers weaker the lower your levels), compile-checked, not played; 2026-12-07 a clash let go of with the winner's beam dragged off you strikes past you; the beam needs someone living to strike, stays locked on them and pins whoever it is on (no knockback, a nudge back), goes out on any kill (in the pillar) or when they are gone or out of reach; Sorcery plain to build on, its sigils (hits, finishers, the clash's runes) a style's trait, off; 2026-12-08 the beam reaches 50 blocks (of 40), and every sound of a hit, a stun, a kill, a beam, a landing or a bolt's burst is in the style of whose power it is, wherever it is heard; compile-checked, not played; 2026-12-08 a beam charged at someone charging theirs at you is full when theirs is, so the two go out and clash at once, and one charged at someone whose beam is already on you goes out at once; the Illusioner Captain and the Duskbinder's ward answer the beam (the stun blast no longer); compile-checked, deployed, not played; 2026-12-12 the stun holds them still where it caught them, in the air too, the beam on Z alone, and Sorcery without lightning (a style's trait now, off); compiled, probe-checked, not played; 2026-12-13 fliers a stun catches plummet and crash (elytra and flight too, with Do a Barrel Roll), the parry's stun answer slides them far again, lightning's sounds gone too, Telekinesis's hold calm; compiled, probe-checked, not played |
| Combos for everyone (`parzival.cataclysm.combat.Combo`): strike, backstab, kickback, uppercut, sword and shield parry and the counter; only charged hits count; Sorcery's chain built on it | Built 2026-10-21 (thirteenth round), played (shields "work", combos "very hard to keep... spammy"); reworked in the fourteenth, played; the spins, lunge, plunge and juggle in the fifteenth, not confirmed played; combos made of combos (finishers: SKYFALL, PINBALL, METEOR and seven more) in the seventeenth, **not yet played** |
| Telekinesis (Parzival and Kjenta, second hotbar slot): lift and hold anything living or a block, throw, hurl, slam, the push, the barrier; on the chain. **Kinetic damage** for everyone: walls hurt whoever is sent into them, dent, or give way and stay crooked | Built 2026-10-22 (sixteenth round), played (the slot right; more asked for); seventeenth 2026-10-23 (let go as it moves, in pixels, the blocks' physics and shading, thick walls dent, debris instead of drops, wider ragged dents, the struggle, experience by the bar, gods never killed by walls, Sorcery with it: infuse, detonate, suspend, home run), played on the dev client 2026-11-06 ("feels powerful"; not sure of its look yet; crashed, fixed; the box round what is held gone; lifting blocks set aside for Sable), the fixes not yet played; nineteenth 2026-11-06 (no line between them: what is held glows as the arm does and is wrapped in fog, the rest felt on your own screen), **not yet played** |
| Scorched Earth (Grand) | Built |
| Arch-Illager / Illager RTS (Rafiu9) | Local RTS, Seek raids and mounted ravager integrated with upstream 7df9b5f; see the Illager RTS section. 2026-12-08: moved into the build system as one power (`character/build/power/illagerrts`); the captains answer Sorcery's beam, not the stun blast; every sound custom; the effects in Sorcery's look; then beams only, every character by its book, the captains' big moments in Sorcery's strokes (looked at in a test client); third round: name, face and look follow the book too, the Illager's book works like the rest, the floor cut on the outer line, flat shapes, the Duskbinder's strokes and the roar's glass in pixels; built, deployed, not played |
| Cataclysm Block · Loyalty return · Hurling · Egg Hunt | Built |
| Bloodspark Rod (Mackenzie) | Built |
| Scott — the Grand Vampire (Nyctophilia, Undead Aura, Threshold Curse, blood rework, Photoderm Capsules) | Built 2026-09-18. Threshold curse and asking out loud in English are played and working; the Dutch half of the speech pack (2026-09-20) has never been spoken to — see Open |
| Morph — forms, traits, picker, variants (increments 1–4) | Built and play-tested |
| Morph — the transformation (increment 5) | Built and play-tested: crossfade, rim band, sway, seam light, pose-following rims, first-person flare, held timing |
| Morph — borrowed appearances (increment 6) | Built and play-tested: armour, trinkets and artifacts genuinely borrowed; back slot and off-hand appearance-only; Essential skins; kit handover |
| Villager farming fixes | Built |
| Dreamscapes (`dreamscape/`): the framework, and #2 Berlin street with its two moons | Built 2026-10-29 and verified headless on the dev server (the build, the stash round trip, the reset, death, leaving); the sky seen in a dev client, plain and under Complementary Reimagined, with and without Astrocraft; no random ticks or weather in dream worlds; **not yet played** |

### Open — needs a decision or work

- **The twentieth round's choices to confirm** (2026-12-06, made while building; see the round): parrying a beam
  into a clash needs no levels (the parrier is only weaker in it for having fewer); a clash, once made, still costs
  `clashCostPerSecond` in points rather than the beam's drain of levels; the firework now comes when Z (or X) is let
  go of, a tap's worth later, so that holding both can become the beam; the beam's numbers (100 levels, 5 a second,
  5 damage every half second) are a first guess.

- **The 2026-12-12 round's choices to confirm** (made while building; see that round): with the beam within reach a
  tapped Z's stun blast goes when Z comes up, not on the press (a tap's worth later; "yes its okay"); Z held with
  nobody to strike throws the stun blast, with a word; ETF's emissive-trims warning has no fix (see Dependencies;
  "well leave the trims for now"). The parry's stun answer slides them far again, and lightning's sounds are gone
  too, since 2026-12-13.

- **The 2026-12-13 round, still open**: the fliers, the crash's hurt with no fall damage, the elytra folding till a
  jump, the substitute sounds, the spin and a plummeted mob held where it landed were all confirmed by the user that
  day. Open: the Telekinesis right-click barrier, which the user answered with "make telekensis" (cut off; a real
  wall, it seems: asked what it should stop and how it should look before building it); and the riposte's Z answer,
  reported giving no knockback, though the probe saw it slide a zombie 16 blocks through the real parry (asked which
  mob, and how).

- **Levels as strength reach only Sorcery so far** (2026-12-06): `PowerStrength` is read by Sorcery alone.
  Telekinesis, Scorched Earth and the other powers are to follow.

- **Grand still has `GodAbility`'s set in play** (2026-12-06): his build says hero, War, no god strength, his
  toughness being the divine essence in Mhór's old body; until essence gives a body its toughness itself, the
  hidden Resistance, Strength, half magic damage and kinetic death protection stay his through `GodAbility`.

- **Telekinesis's blocks wait for Sable** (2026-11-06): lifting blocks "still feels very wonky"; the user is
  backporting Sable and means to build block telekinesis on it once that is done. Until then `liftBlocks` is off
  in `telekinesis.json` (`LiftedBlockEntity` and its physics stay, and still carry the blocks a wall broken
  through throws; "keep the wall debris for now", 2026-11-06). Its look, which the user was not sure of, was
  made felt more than seen in the nineteenth round.

- **In progress: mob forms are being reworked to *be* the mob** (from 2026-09-25). The aim is biology rather
  than costume — burn in the sun as a zombie, suffocate on land as a fish, lay eggs as a chicken, with no
  button to press. Built so far, not yet play-tested:
  - **The box is the mob's, copied** (`PlayerEntityMorphMixin`), not a player's box scaled to it. Exact, it
    is what `F3+B` draws, and it is what the server tests against — so a suspicious chicken has a chicken's
    outline. Pehkui was tried for the box first and taken back off it: same numbers by a longer route, and
    one fact split across two systems.
  - **One eye height, the mob's own** — `living.getStandingEyeHeight()`, through
    `MorphTraits.eyeHeightFor`, for the camera *and* the raycasts *and* the server's reach check. Three
    systems had an opinion before: vanilla's, Pehkui's, and `MorphEyes` measuring the model's drawn head.
    The measurement was the highest box centre under the head part — and a head is not only eyes, so a
    fox's ears and a frog's crown put the camera above the animal looking down at its own back. `MorphEyes`
    now only answers whether a form has a head at all.
  - **Pehkui keeps what a box cannot express** (`MorphScaling`, hooked into `MorphManager.applyToHolder`,
    the one place a form lands on a player): the third-person camera distance, the view bobbing and the
    step height, none of which read the hitbox and all of which are a player's until told otherwise —
    which is most of why a small form felt goofy. Interpolated over four ticks so the camera follows the
    swap instead of snapping. **Never the model types**: the body on screen is the form's own entity drawn
    at its natural size, so scaling those as well would square it.
  - **A headless form's body is eased round, not pinned.** A ghast, a slime and anything else with no head
    part were turned by setting the body to the look direction every frame, so the whole body tracked the
    mouse. It now follows vanilla's rule: the body holds until the head is further round than a neck can
    account for (75°), then is dragged the excess, and closes small gaps gently. Held per wearer, so
    changing form does not spin the body back to where it was facing when the proxy was built.
  - **Pehkui is now a hard dependency** (`build.gradle`, `fabric.mod.json`). Already installed on the dev
    server, the live server and the live client, so nothing needs adding.
  - **The activated-trait key is unregistered** — client binding and server receiver both commented out
    rather than deleted, so a client on an older build cannot fire one at a server that has moved on.
  - **The biology is real now, and read off the mob** (`MorphTraits`). `FAKE_DAYLIGHT_BURN` and
    `EGG_ILLUSION` are gone; in their place: `DAYLIGHT_BURN` (vanilla's rule, helmet and all — a worn
    helmet cooks instead of its wearer), `DROWNS_IN_AIR` (a water-breathing `WaterCreatureEntity` dries out
    on land), `HURT_BY_WATER` (`living.hurtByWater()` — endermen, blazes, snow golems, striders),
    `NO_FALL_DAMAGE` (the `fall_damage_immune` tag, so modded mobs join by being in it) and `LAYS_EGGS`
    (a chicken, on vanilla's own five-to-ten-minute clock, no button). **Undead stopped being enough for
    burning** once it was real: a husk and a zombified piglin stand in the sun all day, so a zombie is
    asked its own `burnsInDaylight` (`cataclysm.accesswidener`) and skeletons and phantoms burn as families.
    Water harm is the one liberty taken with "exactly the mob": an enderman takes a point every tick and
    teleports out within one, which a player cannot, so it lands every ten.
  - **Stale Pehkui scales are put back** (`MorphScaling.RETIRED`). Pehkui keeps a scale in the entity's own
    data, so the hitbox and eye scales the first attempt wrote outlived it — multiplying the exact box the
    form now copies, which read as being zoomed into your own model and as a hitbox that settled a moment
    after a change and then drifted. Reset on every apply, so logging in carrying one is enough to clear it.
  - **Pehkui is the only thing that scales anything** (2026-09-25). The third-person distance was being
    scaled twice — once by `CameraMorphMixin` and again by Pehkui — so an endermite got a quarter of a
    distance already cut to a sixth: a camera a sixth of a block behind its head, inside its own model.
    That is what "really zoomed in" was, in F5. The curve moved into `MorphScaling.distanceScale` (the
    exponent flattens both ends, the floor keeps a small form's camera outside its own body) and
    `CameraMorphMixin` is deleted, having had nothing left to do.
  - **Everything `apply` sets, `reset` puts back** — the third-person distance was set and reset nowhere,
    so unmorphing kept the form's camera: a hand's width behind your head after something small, halfway to
    the horizon after the ender dragon. The motion scale is in both now as well.
  - **Every form's body is the player's own body yaw, and the special case is gone.** Vanilla already gives
    a player exactly what a mob has: `LivingEntity.turnHead` keeps the body within 75° of the head and only
    swings it when you walk or look past that. A headless form used to have its body *pointed at the look
    direction* so it faced where its wearer looked — and that is what the stiffness was. Two attempts to
    soften it (easing per frame, then per tick) were both treating the symptom: the body should not follow
    the head at all, it should be dragged by it. A slime now stares ahead and turns when it travels, which
    is what a slime does.
  - **F3+B shows the player's box again, and the blue line is invisible where it should be.** A mob form
    cancels the player's render and draws the form's entity in its place — and vanilla draws the hitbox
    *inside that method*, so the box and the look line on screen belonged to the stand-in: a box nothing
    collides with, and a line drawn from the proxy's clamped pitch, which is why it could be seen at all.
    The proxy's was suppressed and the player's drawn instead. **No code does this any more:** the
    invoker it used had no callers when it was found on 2026-10-17 and was deleted. Since the box became
    the mob's own (copied onto the player), the stand-in's box and the player's are the same box; the
    look line has not been rechecked.
  - **The pinned lens is faded, not switched** (`MorphTraits.lensMultiplier`, 2026-09-27). The pin
    followed the applied form exactly, so it turned on and off in a single tick — and two things change
    on that tick which do not reach the client together: the form, and the movement-speed modifier the
    form's pace is granted through. For a frame or two the lens was computed from one form's speed
    while the pin thought it was the other's. That is the twitch, and it showed most on the way back
    out, where the form's pace is the larger of the two.

    **The two directions are not symmetrical.** Fading *in* can start immediately: the multiplier is
    still honestly the player's own, and by the time the form's pace arrives the fade is nearly at 1
    where the pace no longer matters. Fading *out* cannot — until the form's speed modifier is gone the
    player's "own" multiplier is still the mob's, so blending toward it early blends toward exactly the
    number being escaped. The pin is held for the whole settle and released across what is left
    (`MorphTransition.releasing`), by which point the attribute is the player's again. A mob-to-mob
    change stays pinned throughout.
  - **The lens is pinned rather than the pace moved** (`AbstractClientPlayerMorphMixin`, on `AbstractClientPlayerEntity`).
    Vanilla widens the field of view with the movement-speed attribute, which is how a form's pace is
    granted — the "FOV distortion". Pehkui's `MOTION` avoids the attribute and did for one build, but the
    server validates movement against a speed the client had stopped using and walking jittered. So pace
    stays an attribute and the view is held at 1 while in a mob form, sprinting included.
  - **A mob form's hand is the mob's own** (`HeldItemRendererMorphMixin`, `FirstPersonFormHand`): first person
    draws no held item, because a fox has no hand for one to hang off, and the empty hand is drawn as the
    mob's own arm, paw, fin or wing (see *The first-person hand is the form's own* and the entries after
    it, near the end of this file). Drawing only — the item still swings, mines and hits, and everyone
    else still sees it through `HeldItemFeatureRendererMorphMixin`.
  - **A failed head measurement is no longer cached.** `MorphEyes` answered "no head" when asked before a
    form's proxy or renderer existed, and kept it for the session — so that form turned whole for ever
    after, body pinned to the look direction. That is the "moves like a Roblox character".
  - **A declared speed above 0.5 is not a speed** (`MorphTraits.UNRELIABLE_SPEED`, 2026-09-27). This
    is the part the ceiling had been hiding. A frog says 1.0, an axolotl 1.0, a dolphin 1.2, a villager
    0.5 — none of which describes how the animal moves, because their goals ask for a fraction of it
    and never the whole. Clamping them put every one of those at the **top** of the range: the axolotl,
    which flops about on land, came out the fastest thing in the game. They are treated as undeclared
    now and judged by their build, like the mobs that never set one — an axolotl is half a player, a
    frog a little more, a villager about a person. The dolphin genuinely is fast and is named outright
    for it, alongside the horse and the wolf.
  - **The pace anchor, fourth and settled** (`MorphTraits.MOB_SPEED_AT_PLAYER_PACE`, 2026-09-27). It has
    been wrong twice. **0.32** — roughly the fastest a land mob gets — put almost every mob *below* a
    walking player, because almost every mob declares between 0.2 and 0.3. **0.23**, the zombie's own,
    put almost every mob *above* one, which is how it play-tested: not one mob in particular, most of
    them.

    **0.30** moved the crowd but left a zombie at three quarters of a person, which is still a brisk
    shamble for something that shambles; **0.35** was a speck short on the same mob. **0.38, with
    nothing derived allowed past a walking player**, is where it settled — a zombie at three fifths. The reasoning is the shape of the distribution rather than any one mob: a
    player walks, most animals amble, so the anchor sits *above* the range the common mobs occupy
    rather than inside it. A zombie is two thirds, a cow four sevenths, a spider a little under a
    person, a panda a half. The three forms that should outrun a person — horse, wolf, dolphin — are
    named outright rather than derived.
  - **The form's strength and heart count are the mob's** (`MorphTraits.updateStrength` /
    `updateHealth`, 2026-09-26). Both are attribute modifiers, so they compose with potions, Health Boost
    and trinkets instead of fighting them for one number, and both are temporary, so neither is written to
    the player's file. Strength is *relative* to the player's base, which means a held weapon still adds
    what a weapon adds — a zombie morph with an iron sword hits for the zombie's three plus the sword's
    six, which is exactly what a zombie holding an iron sword does. A form that declares no attack damage
    at all — a cow, a chicken, a squid — gets the player's own fist rather than nothing, because a shape
    you cannot defend yourself in is a trap rather than a disguise.

    **Health keeps the fraction, not the number.** A full-health player becomes a full-health chicken and
    is themselves again at full health afterwards; a half-dead one stays half dead both ways. Carrying the
    hearts across instead would delete most of them on the way into a small form and never give them back.
    Nothing in vanilla brings health down when a maximum falls — there is no hook for it — so the rescale
    is the only thing that does. It is also unwound on **logout** (`onLogout`), because the modifier is not
    saved but the health it scaled is: a warden morph on half health would otherwise be written down with
    two hundred and fifty hearts and read back with a maximum of twenty.
  - **Favourites, with a tab of their own** (`MorphFavourites`, `FormCatalog.favourites`,
    `FormPickerScreen`, 2026-09-28). Right-click any form in the picker for a one-item menu that stars
    or unstars it; the starred ones get the first tab, in the order they were starred.

    **Client-side, and deliberately.** A favourite decides nothing — it does not grant a form, it does
    not bypass a check, and the server still refuses whatever it refused before. It is a shortcut
    through a menu, and a menu is the client's, so it works on every server without one of them having
    to agree and it costs no packet. The consequence, stated plainly: favourites follow the
    installation rather than the account, so somebody playing on two machines stars twice.

    **Variants are starred as themselves.** Right-clicking inside the variant popup stars that variant,
    and the tab shows a snowy wolf as a snowy wolf — a variant has no row of its own anywhere else, so
    the entry is built from the base mob's row and the variant's own preview. **Players are starred by
    name**, not as a form: the client is never allowed to decide which profile a name belongs to, so a
    starred player keeps the same name-and-uuid pair the picker already sends.

    **It opens where it was left** (2026-09-28). Static, because the screen is built fresh every time
    it is opened and there is no instance to remember anything. Held for the session rather than
    written to disk — the file beside it is for favourites, and a tab is not worth widening that into a
    settings store. On the first open of a session it lands on the favourites if there are any, since
    somebody who has starred a form has already said which ones they reach for, and falls back to the
    mobs because an empty tab is a poor first impression of a menu.

    **No variant popup on the favourites tab, and no autofocus anywhere** (2026-09-28). A starred
    form is already the exact one that was starred, so offering its siblings on hover is offering to
    change the thing you just chose — a starred snowy wolf sprouting a menu of other wolves reads as
    the star not having taken. The search box also no longer takes the keyboard on open. The reasoning
    for autofocus was that somebody who pressed a key to get here wants to name a mob next, which is
    true of a search and wrong of everything else the menu does: with the box holding the keyboard
    every key is a letter, so the grid cannot be walked and the tab cannot be cycled.

    **A menu rather than a plain right-click toggle**, which would have been fewer moving parts. A
    right-click that silently changes state gives you nothing to read; the menu names the action in the
    tense it will happen in — "Favorite" or "Unfavorite" — so a misclick is something you see coming.
    The favourites tab has **no search box**, as asked, and the box is hidden rather than emptied:
    whatever you typed on the Mobs tab is still what you want when you come back to it, and the
    favourites tab simply does not consult it.
  - **A paw cannot mine or build either** (`MorphTraits.mayDisturb`, `PlayerEntityMorphMixin`,
    `BlockItemMorphPlacementMixin`, 2026-09-28). The same `HANDS` rule the weapons use, extended to the
    world: a wolf cannot take a pickaxe to stone and cannot place a block. **Foliage is exempt** through
    `cataclysm:morph_paws_may_break` — leaves, flowers, saplings, crops and the loose green things —
    because an animal that cannot push through grass or eat a wheat crop is a strange place to draw the
    line, and where exactly it sits is taste rather than fact, so it is a tag.

    Three hooks, and each is doing a different job. The **breaking speed** is zeroed rather than the
    break cancelled: a block that refuses to come away after a full crack animation reads as a bug,
    while one that never cracks reads as a wolf trying to dig through stone. The **placement** is
    refused at `BlockItem.useOnBlock` rather than at the use-block event, because the event cannot tell
    placing from interacting and refusing every right-click while holding a block would also refuse
    opening the chest you were holding it over. And `PlayerBlockBreakEvents.BEFORE` is the server having
    the last word for a client that asks anyway.

    The allay is unaffected, as asked — it is already in the armed families because it carries things,
    so it needed no exception of its own.
  - **A form with no hands cannot use a weapon** (`Trait.HANDS`, `PlayerEntityMorphMixin`,
    2026-09-26). Two roads, because a weapon reaches the damage by two: the attribute carries what the item
    adds, and `EnchantmentHelper.getAttackDamage` reads the stack again for Sharpness and Smite. Cancelling
    one and not the other leaves a chicken hitting for its own strength plus five points of Smite. The
    right-click half — bows, crossbows, tridents — is a `UseItemCallback` that refuses. **Wrapped, not
    redirected**: both sites are the kind of thing a combat mod also reaches for, and two redirects on one
    instruction is a crash at load.

    Which forms have hands is the families vanilla itself arms, not a judgement about the model: zombies,
    skeletons, piglins, illagers, the witch, merchants, vexes, giants, endermen, allays, and `RangedAttackMob`
    as the catch-all for modded archers. That last one also lets in the llama and the snow golem, which spit
    and throw rather than hold — being wrong in that direction costs a llama morph nothing, while being
    wrong the other way would leave a modded archer unable to use its own bow. An iron golem has arms and no
    hands, so it punches for its own fifteen and a sword adds nothing, which is more than a sword would give
    it anyway.
  - **The ground fade was eating a big form's whole lower body**
    (`MorphSeamLight.MAX_GROUND_CLEARANCE`, 2026-09-27). The downward rim's light is faded near the
    floor, so an additive sheet does not land on the entity's own shadow — and the clearance it faded
    across was taken from the plate's reach and the rays' length, both of which **scale with the body
    wearing them**. On a ghast or a giant that worked out to several blocks, so the fade began while
    the rim was still high up the legs: the light went out for most of the descent and the body below
    vanished with nothing to explain it. Capped at three quarters of a block, because the thing it
    prevents is fixed — a form ten times a player's size does not have a floor ten times further away.
  - **The sweep was stopping short of the model** (`MorphTransition.extraReachFor`, 2026-09-27) —
    and this, not the curve or the ceilings or the ground fade, is what the abrupt ending was. The
    allowance for what a hitbox does not measure was a flat block: right for a player, whose model sits
    inside its box with a helmet's worth of slack, and nowhere near enough for a ghast, whose tentacles
    hang a couple of blocks **below** the box entirely. The rims finished their travel a block under the
    body, everything past that was never swept, and when the transformation ended the legs vanished in
    one frame with no rim anywhere near them.

    It is why two rounds of fixing failed to touch it: the rims were arriving exactly where they had
    been told to, and where they had been told to was short of the model. A box is a poor description
    of a model, and the error is proportional to the model — the one thing a fixed number cannot
    follow.

    **Measured from a player upward, not from zero.** The first version charged the allowance against
    the whole body — half the height, capped at two and a half — and was still short: the ghast's legs
    were *almost* reached. A player's flat block is the floor and stays exactly that for anything
    player-sized or smaller, so no ordinary transformation is lengthened by any of this; only the
    height a form has **beyond** a player's earns more, at three quarters of it, capped at four blocks.
    A ghast now sweeps 2.65 blocks past its box where it used to manage one. Erring long is close to
    free — an overshooting sweep spends its last ticks crossing empty air, where there is no geometry
    to band and the curve is at its slowest anyway — while erring short cuts a body in one frame.
  - **Very large forms end on a fade, and that is where it is being left** (2026-09-28, play-tested
    and accepted). A ghast's last stretch now dims out rather than being cut in one frame, which reads
    as an ending instead of a glitch — but the rim itself is not present for it. Five rounds went into
    this and each found a real fault worth keeping (below); none of them produced a lit rim all the way
    to the tip of a tentacle.

    **If it is ever picked up again**, the remaining suspect is the band walk rather than any bound: the
    bounds now agree with the sweep, the sweep clears the model, the curve does not rush the end and the
    light outlasts the work. What is left is whether the walk that emits the band finds geometry that
    far from the body's middle at all. Worth an hour with the profiler's vertex counts before another
    hour of arithmetic — **and worth remembering that every one of the five fixes below was downstream
    of the next one, so a partial improvement is not evidence of the right cause.**
  - **The band had its own bounds, and they were the flat block all over again**
    (`MorphTransitionRenderer.bodyMargin`, 2026-09-27). **This is what the ghast bug actually was**, and
    it took four attempts to find because every one of them was downstream of it. `reaches` and `holds`
    decide whether a rim is still on the body at all, and both measured `BODY_MARGIN` — a fixed one
    block outside the hitbox. The sweep's allowance was made proportional; this was not. So on a ghast
    the band stopped being drawn one block under the box while the clip carried on consuming for
    another two: the legs were eaten in silence with the rim parked above them.

    Widening the sweep, easing the curve, lengthening the rim's life and capping the ground fade all
    failed to touch it, because the line that decides *whether there is anything down there to light*
    had already said no. Both tests take `MorphTransition.overhang()` now — the larger of the two
    forms' allowances — so whatever the sweep is allowed to reach, the band is allowed to follow. A
    player and a cat are unchanged at one block; a ghast gets 2.65 and a giant four.
  - **The rim's tail is counted in ticks, not in progress** (`MorphTransition.rimEnvelope`,
    2026-09-27). The last piece of the same problem, and the one the user named exactly: "the life of
    the rim is too short". The envelope faded across the last fifteen per cent of the duration at both
    ends, which is fine while a transformation is a second long and wrong as soon as one is three. A
    ghast's old body is consumed at about nine tenths of the way through, so on a fifty-nine-tick
    change the rim began dimming five ticks *before* the last of the body was eaten — the end of the
    ghast went out under a light that was already half gone. Coming the other way the same fade took
    the light off the reveal before it had finished arriving. A fixed five-tick tail is the same
    quarter of a second whatever the change costs, so the rim is lit for as long as there is body left
    to eat. The fade **in** stays a fraction: nothing depends on when it finishes, and a long change
    deserves a longer opening.
  - **A big form no longer finishes in one silent rush** (`MorphTransition.spanBlocksAt`, 2026-09-27).
    The reveal used to start at exactly the speed the consume phase ended on and make up the rest
    quadratically, so the rims would not jolt at the changeover. It paid for that at the far end:
    everything not covered by then was covered in the last few ticks, after the rim's envelope had
    already faded — a ghast or a giant arrived, or left, in one silent rush. Smoothstep is zero-rate at
    **both** ends, so the seam gets a beat of stillness instead of a jolt and the finish arrives at a
    crawl instead of a pop, with the fast part in the middle where there is a bright rim to explain it.
    Both ceilings went up with it (consume 45→55, reveal 30→45): a giant is some ten blocks of reveal,
    and thirty ticks of that is a blur whatever curve it runs on.
  - **The mechanics change partway through; the drawing keeps its own pace**
    (`MorphTransition.FORM_CHANGES_AT`, 2026-09-27, second attempt). `swapTick` is a **drawing**
    number — it is how long the consume rim is given to cross the old body, and `spanBlocks` paces
    itself across it. Tying the change of form to it meant that for any small target the change landed
    about nine tenths of the way through: a player takes some forty ticks to be eaten and a cat needs
    only the four-tick reveal floor, so you spent almost the whole transformation still mechanically
    the old thing.

    **The first fix moved `swapTick` itself and was wrong**, because the rims are paced across it —
    the whole transformation visibly sped up, which nobody had asked for. The two are separated now:
    the rims keep their pace and `isPastMidpoint` reads a `formTick` at 45% of the duration. Half
    drawn and already the new thing is what a transformation is.
  - **The box eases with the camera, because they describe one body** (`MorphTransition.blendedDimensions`,
    2026-09-27, second attempt). The first attempt eased the **eye height alone**, and that number is
    the camera *and* the raycast origin *and* the server's reach check — so the view eased while the
    box changed on a single tick and the camera sat a metre above a cat's head for most of a change.
    Two numbers that describe one body cannot move at different speeds. Both ease now, off the same
    progress, so a half-changed player has a half-sized box, half-height eyes and a reach to match.

    The box is only rebuilt when something asks for it, and nothing does once per tick for a player
    standing still, so `calculateDimensions()` is called from both transition ticks. Vanilla does not
    push *players* out of blocks when their box grows — it exempts them explicitly — so the worst case
    is a moment of suffocation in a space too tight for the form being taken, which `MorphManager.fits`
    already refuses to start.

    **The body settles in the first 60% of the time** (`MorphTransition.settling`). Spreading the size
    change across the whole transformation made the last part of it a slow crawl to a height that was
    nearly right already, and the camera kept creeping after the change had to all appearances
    finished. The rims are left to finish on their own.

    **The camera's distance moves with it too** (2026-09-27). Pehkui's third-person scale was being
    set when the form applied — partway through, over four ticks of its own — while the box and the eye
    height eased from the very start. Two cameras' worth of movement at two different times is what was
    left of the judder, and it showed most on small forms, where the zoom is largest. It is started
    from `beginTransition` now, over exactly the window the body settles in, so the whole view moves
    once. The call at apply-time is left in place and costs nothing: the target is already where it
    was asked to go, and `MorphScaling.set` skips a target that has not changed.

    **And it is sampled per frame for the camera** (`MorphCameraHeightMixin`). Progress is counted in
    ticks, so the view climbed a cat's worth of height in twenty discrete steps a second and juddered —
    the position beside it does not, because vanilla interpolates that between ticks. The same function
    is asked the same question with a tick delta, narrowed to the one call that feeds the camera, so
    nothing that wants a settled number (the reach check, projectile origins) is told about half a
    frame.
  - **Losing your wings simply drops you** (2026-09-27). Two wrong answers were tried first: five
    seconds of Slow Falling, which is neither flying nor falling, and then setting a hovering form down
    on the floor, which turned out to teleport people out of the sky. There is nothing there now.
  - ~~**A taller form grows down from the head**~~ — **removed 2026-09-27, after three attempts.**
    The idea was that a bat turning back into a player should hang from its head rather than sprout
    from its feet. Kept here so it is not tried a fourth time without answering all three failures:
    1. A **server teleport at the swap** was visible as a correction — the body grew upward for half a
       second and then snapped down against the floor.
    2. **Spreading the move across the change** turned the snap into a slow, visible sink.
    3. **Doing it all on the first tick** could only take the room that was free *then*, so a partial
       drop left the rest owing and it tried again every tick for the length of the change. That is
       what the twitching was — and it fired for every form that grew, not only the small flying ones
       it was meant for.

    Whatever replaces it has to answer all three: complete before anything is drawn, attempted once,
    and scoped to the case actually asked for — a flying form of about two blocks or less, which
    should **stay at the eye level it was hovering at** rather than reach for the floor. It is a
    nicety rather than a fix, which is why it is out rather than pending. The sweep needs nothing
    either way: the rims open at the **waist of the form being left**, so they already read head-to-toe
    once a body is where it belongs.

  - **An enderman will not stand still for water, rain or an arrow** (`Trait.TELEPORTS`,
    `MorphTraits.teleportRandomly`, 2026-09-27; it moved there from the deleted `MorphIllusions` on
    2026-10-03). Vanilla's own scatter — sixty-four blocks across,
    thirty-two up and down — fired alongside the water damage, and now for **standing water as well as
    rain**: an earlier build spared the wearer while swimming, on the grounds that being flung across
    the map every half second is a lot to do to somebody who chose to get in, but an enderman that can
    tread water is not an enderman and the teleport is the reason it never has to.

    **Arrows miss it.** Vanilla's enderman teleports and returns before any damage is applied, so a
    projectile does nothing to one — only projectiles, which is why fighting one up close is the answer
    to fighting one at all. Done in `ALLOW_DAMAGE`, where the source is already in hand.

    **And it lands on the ground.** The first version checked only that the spot was empty, and a spot
    twenty blocks up is extremely empty, so an enderman caught in the rain got dropped out of the sky.
    Vanilla falls from the chosen point to the first block that blocks movement and refuses water;
    `groundUnder` does the same, plus a fit check vanilla does not need because its box never changes.
    It tries a handful of spots rather than vanilla's one, because a mob that fails to teleport stands
    in the rain for a tick and a player would stand in it for half a second.

    **Empty is not the same as dry** (corrected 2026-09-27). Vanilla checks the block it lands *on* for
    water, which passes happily for a lakebed and drops the enderman in the lake — where the water hurts
    it and it teleports again, and again. The space it will occupy is what is checked now, and for any
    liquid rather than only water, since lava matters for exactly the same reason.
  - **An armour stand's base plate turns with it** (`ClientMorphs.syncProxy`, corrected 2026-09-27).
    The plate is drawn at `(180 - bodyYaw) + yaw`, so the stand's own yaw is a *correction applied on
    top of the body* rather than a rotation of its own. Vanilla sets it to the stand's yaw, which
    cancels the body exactly and leaves the plate square to the world — right for a stand somebody
    placed, wrong for one that walks about. Three values, three results, all seen in game: the head yaw
    turned the plate under a body that had not moved, the body yaw cancelled it into a plate that never
    turned at all, and **zero** leaves the plate with the body, which is the one that reads as a
    costume.
  - **Only the armour stand wears your armour** (`ClientMorphs.syncEquipment`, 2026-09-27). Every biped
    mob in the game has an armour layer, so a zombie morph turned up in the wearer's own netherite and
    anybody who had seen them that morning knew exactly who it was. Hands are left alone: an item is a
    thing you are carrying rather than a thing you are, a mob can plausibly hold anything, and hiding
    them would take the sword out of a skeleton's grip too. The stand is the exception because
    displaying a set of armour is the whole of what a stand is for.
  - **The ender dragon can fly, and so can a modded ghost** (`MorphTraits.flies`, `MorphTraits`,
    2026-09-27). The dragon matched none of the four signals — it is a `MobEntity` with ordinary
    navigation and its own everything — and a dragon that cannot fly is the most obviously wrong form
    in the game, so it is named outright. A `FlightMoveControl` was added as a fifth signal, which
    catches most modded fliers that path on the ground.

    **And the rest are declared by tag**, which is the general answer to "as much mod compatibility as
    possible". `cataclysm:morph/flies` and `cataclysm:morph/burns_in_daylight` exist because those are
    the two traits that genuinely cannot be derived: vanilla has no "this thing flies", and a mod that
    runs its own sun check in its own tick keeps it somewhere unreadable. Bewitchment's ghost writes
    its own move control and matches no signal at all. Every entry this mod ships is `required: false`,
    so naming a mob from an absent mod costs nothing, and a pack can add to either tag without touching
    the code. **Bewitchment's vampire is in the burn tag on a judgement call** — remove the line if
    that is wrong.

    Traits are cached per entity type, so `MorphTraits.invalidate()` now runs when a client leaves a
    server: tags belong to the server that was just left, and the next one may answer differently.
  - **An enderman carries the block you are holding** (`ClientMorphs.carriedBlock`). Read off the held item
    every frame rather than kept as state, because the held item is already synchronised to everybody
    watching — an enderman morph picks a block up and puts it down by holding it and swapping it away.
  - **`TargetPredicate.createAttackable()` is the trap in this whole area** (2026-09-27). It does not
    mean "this mob wants to attack" — it is the flag that decides whether `canTarget` is consulted at
    all, and **three separate vanilla behaviours use it for things that are not attacks**. Two bugs
    came from assuming otherwise, and both were reported from play:
    - **Revenge.** `RevengeGoal.VALID_AVOIDABLES` is `createAttackable()`, so hiding a morph from
      hostile mobs also stopped a mob you had just punched from hitting back. `MorphInstincts.hidden`
      now exempts a mob whose attacker *is* that player, or which is already fighting them — so the
      one you hit knows exactly who you are and nobody else does. Group revenge comes in through
      `setTarget` rather than a predicate, so `MobEntityMorphTargetMixin` covers that half: punching
      one zombie in a pack must not bring the pack.
    - **Fear.** `FleeEntityGoal` filters with `createAttackable()` too, so the creeper swept up the
      cat-morphed player and then refused to be frightened of them. Fear and hunting were asking the
      same question and needing different answers. The goal now marks its own search
      (`MorphInstincts.beginFear`) and a costume is visible for the length of that one call.

    Worth knowing while testing: `FleeEntityGoal` also excludes **creative-mode players** through
    `EntityPredicates.EXCEPT_CREATIVE_OR_SPECTATOR`. A creative morph frightens nobody, and that is
    vanilla's rule rather than one of ours.
  - **Nothing hunts a costume** (`MorphInstincts`, `LivingEntityMorphMixin`, 2026-09-26).
    Injected at `LivingEntity.canTarget`, where vanilla decides whether a candidate is worth attacking
    at all, rather than at the goals that do the looking — there are dozens of those and every mod adds
    more. One rule settles a zombie's stare, an enderman's grudge and an iron golem's patrol. **It is
    not armour**, and that falls out of vanilla rather than being arranged: `TargetPredicate` only
    consults `canTarget` for *attackable* predicates, and revenge uses a non-attackable one, so hitting
    a zombie as a chicken gets you a zombie that has decided about you personally. Mob and block forms
    hide you; a player form does not, because wearing somebody's face still leaves you a player.
  - **And a creeper runs from a cat** (`FleeEntityGoalMorphMixin`). Every mob frightened of a particular
    animal says so the same way — one `FleeEntityGoal` built with that animal's class, sweeping for
    anything of it — so the whole of "correct fear" is adding the morphs of that class to what the sweep
    finds. Nothing in this mod knows that a creeper fears a cat or that a skeleton fears a wolf; each of
    them already said so, and every modded pairing on the server comes along for free. The class being
    searched for is the *argument* to the wrapped call, so there is no accessor to fall out of step.
    A player can be handed back from a list of cats because `FleeEntityGoal`'s type parameter erases to
    `LivingEntity` and nothing casts it — checked in the compiled goal, not assumed.
  - **A winged form flies where it is looking** (`MorphWings`, 2026-09-26). Creative flight is kept —
    the first plan was elytra gliding and was dropped before it was written — but the two vertical keys
    are replaced by the look pitch: look up and hold forward to climb, look down to dive. Vanilla
    already sends you along your yaw, so only the up-and-down is supplied, which leaves collisions,
    drag, sprinting and the flight-speed setting alone. The rate is vanilla's own `flySpeed × 3`,
    doubled while sprinting exactly as the horizontal is, so looking straight up climbs at the speed the
    key it replaces did. Client-side, because a player's own client decides where they move.

    **And the keys themselves are gone** (`ClientPlayerEntityMorphMixin`, 2026-09-27). Adding the pitch
    was not enough on its own: space still lifted a bat like an operator in creative, which is the exact
    thing the pitch was there to replace. The vertical is computed from the flight speed, and inside
    `ClientPlayerEntity.tickMovement` that is read **once**, in that one block — verified in the compiled
    method — so zeroing it there takes the lift away and touches nothing else. The horizontal comes from
    the movement input and is untouched. A creative operator keeps their own flight exactly as it was.
  - **Hold alt and the form lies down** (`MorphResting`, `MorphRestKeybind`, `MorphPoses.lie`).
    Sneak settles a form and needs no state at all — sneaking is already on the wire — but lying down
    has no flag to borrow, so it rides the illusion channel as a held boolean, which is the same shape
    of thing as a shorn sheep. Eased in over vanilla's own seven ticks, recomputed from the world clock
    the way the creeper's fuse and the sniffer's dig are, because a proxy ticks nothing.

    **Alt is shared rather than claimed** (2026-09-27). Vanilla keeps **one binding per key** —
    `KeyBinding.KEY_TO_BINDINGS` maps a key to a single binding — so registering a second thing on left
    alt does not give you two things on left alt, it silently gives you whichever registered last. That
    broke the crawl mod, which is on alt and is *meant* to be, since lying down and crawling are one
    gesture. The physical key is now read directly and no binding claims it, so both happen. A binding
    is still registered, **unbound**, for anyone who wants the pose on a different key.

    **Only two mobs can be told to lie down, and finding out why was the whole job** (corrected twice,
    2026-09-27). Two attempts assumed there was a general "lying" state to set. There is not — read
    out of Fresh Animations' own `.jpm` files, the pack has a lying animation for six mobs and **none
    of them is driven by a state a morph can set**:
    - **Fox** — `var.sleep` is `body.rz != 0`, and vanilla rolls the body straight off `isSleeping()`.
      A flag, so it works, and it always did.
    - **Cat and ocelot** — `var.sleep` reads `head.rz`, which vanilla rolls from an *animation counter*
      advanced in `tickMovement`, not from the flag. A proxy never ticks, so the flag went on and the
      counter stayed at zero and the cat sat there wide awake. `cataclysm.accesswidener` drives the counter —
      the same trap as the creeper's fuse and the dragon's wings, for the third time.
    - **Wolf, turtle and villager** — *idle timers*. A wolf's counter builds while it is sitting still
      and unhurt and takes the better part of a minute; a turtle's while it is on land and not moving.
      No state, no shortcut. A wolf morph does lie down — by sneaking and waiting, exactly as a real
      wolf does.

    The two dead ends are worth keeping: `EntityPose.SLEEPING` sends `LivingEntityRenderer` down a
    branch built for a villager in a bed (skips the usual facing, tips ninety degrees, adds a
    three-quarter turn — a wolf like a felled tree pointing the wrong way), and the sleeping
    *position*, which reads correctly through `isSleeping()` and which no animation in the pack looks
    at. Sitting is also no longer set alongside lying: doing both was why holding the key made a cat
    sit instead of sleep.
  - **An iron golem slams** (`Trait.SLAM`, `cataclysm.accesswidener`, `LivingEntityMorphMixin`,
    2026-09-27). Two halves, and copying the damage number was only the first. The **animation** is the
    ravager's problem exactly — both arms go over the head and come down from `attackTicksLeft`, a
    countdown vanilla sets on a hit and decrements each tick, and a proxy runs neither — so it is rebuilt
    from the swing the player is actually playing, the same way the head-bump is. The **launch** is
    vanilla's own number straight out of `IronGolemEntity#tryAttack`: 0.4 upward, scaled down by the
    target's knockback resistance. Applied at the return of `LivingEntity#damage`, because the launch has
    to be conditional on the hit landing and that is the one place that says so.

    **And the ravager batters** (`Trait.BATTER`, 2026-09-27), from `RavagerEntity#knockBack`: away from
    the attacker at `4.0`, barely upward at `0.2`, divided by the **squared** distance with a floor of a
    thousandth — which is why a ravager that catches you at point blank sends you over the treeline.
    That is not a bug copied by accident; it is the ravager, and reproducing it faithfully is the point.
    Its slam animation was already rebuilt from the swing (`cataclysm.accesswidener`).
  - **A strider goes cold out of the lava** (`ClientMorphs.syncProxy`, 2026-09-27). It shivers and
    turns purple when it is not standing in lava, from a flag vanilla sets in its own tick — which a
    proxy never runs, so a strider morph walked up the shore and stayed cheerfully warm. One line, and
    the same shape as the creeper's fuse and the cat's curl: a mob's own state, driven by hand because
    nothing ticks the stand-in.
  - **Borrowed wings are not a rocket** (`MorphTraits.MORPH_FLY_SPEED`, 2026-09-27). Creative flight is
    roughly eleven blocks a second and twice that sprinting, which outruns everything in the game by a
    wide margin and reads on a bat as a cheat rather than as wings. Cut to about two thirds, a flying
    form is a shade under a dolphin — the fastest thing that moves under its own power in vanilla, and
    a fair ceiling for something that borrowed its body. The climb rate follows for free, because
    `MorphWings` is written against the flight speed rather than a number of its own.
  - **A crossfade needs two proxies, and the cache only had one slot**
    (`ClientMorphs.ProxyKey`, 2026-09-28). Changing from one mob straight into another made the models
    flicker violently. The proxy cache was keyed by player, on the reasoning that a player wears one
    form — true until they change from one mob into another, when the crossfade draws both ends in the
    same frame: asked for a wolf, rebuilt as a cat, asked for the wolf again, rebuilt again, two fresh
    entities every frame with no animation state on either. Keyed by player **and form** now, swept
    when a new one is built rather than per frame. Changing between a mob and a player never showed it,
    because a player form needs no proxy and so only ever asked once — which is why it arrived with the
    form-to-form feature below.
  - **Choosing a form while wearing one changes straight into it** (`ShapeshiftAbility`, 2026-09-27).
    Being a wolf and picking a cat used to mean two trips through your own body. The selection is
    deliberately **not** cleared when it is worn, so "nothing new chosen" means the picker still shows
    what you already are — and that is what changes you back. No new machinery: the transformation has
    always been able to draw two forms at once, which is what the crossfade is.
  - **A strider stands on lava** (`Trait.LAVA_WALK`, `LivingEntityMorphMixin`). Vanilla asks the
    entity itself whether it can stand on a fluid, so the trait is read off the mob rather than listed,
    and anything modded that walks on lava walks on it as a morph. Lava only: nothing in vanilla walks
    on water and granting it on a modded mob's say-so would be a much larger promise.
  - **An animal steps up without jumping** (`ClientPlayerEntityMorphMixin`). Every mob has a step height that
    carries it over a block; a player has half of one, so a morph that has to jump onto every slab reads
    as a person in a suit. Vanilla's own auto-jump is held on through `isAutoJumpEnabled`, which is what
    `shouldAutoJump` asks — so the ledge test, the cooldown and the vehicle check stay vanilla's. The
    player's own setting is untouched for when the suit comes off.
  - **A running animal kicks up no dust** (`EntityMorphMixin`). Those block puffs belong
    to a sprinting *person* — no mob in the game makes them — so a cat leaving a trail of dirt clouds was
    the one part of a sprint that gave the disguise away. Vanilla asks permission before spawning them,
    so this is that question answered rather than anything intercepted. Footsteps are left alone; they
    are the form's own, and a silent mob reads as a ghost.
  - **A burning morph is visibly on fire** (`ClientMorphs.syncProxy`). The damage was always real —
    but flames are drawn by the dispatcher from *the entity it was handed*, and that is the proxy. A
    zombie morph in the sun was alight in every way except the one anybody could see.

    **The flag, not the fire ticks** (corrected 2026-09-27, play-tested). Copying `getFireTicks()` was
    the first attempt and did nothing at all, because **a client keeps no fire ticks**: burning is a
    tracked flag on that side and the counter behind it only ever exists on the server. So the player's
    own ticks read zero and the proxy was handed a zero. `setOnFire(player.isOnFire())` is the whole
    fix, and it is the same question the renderer asks.
  - **Walking and running are two numbers now** (`MorphTraits.Pace`, 2026-09-28). Vanilla grants
    sprinting as a modifier on the **same** attribute a form's pace is granted through, so the two
    multiply: a wolf at 1.4 walked at 1.4 and ran at 1.82. The run was right — it is a wolf — and the
    walk was not, because covering ground at a person's jog while playing a walk cycle reads as
    skating. The correction carries both and the modifier is swapped as sprinting starts and stops;
    the wolf walks at 1.0 and still runs at 1.82. Everything derived from an attribute uses one number
    for both, as it always did, and `setModifier` writes nothing when the amount has not moved, so
    that costs a comparison per tick.
  - **The horse and the wolf are corrected by hand** (`MorphTraits.speedCorrectionFor`). The horse is a
    measurement failure rather than a judgement: a real horse *rolls* its speed when it spawns and the
    classification probe is never initialised, so it reported the un-rolled placeholder of 0.225 and a
    horse morph moved at human pace. The wolf is a judgement and worth saying so — 0.3 is what a wolf
    declares, and a wolf that runs sheep down should feel quicker than the person it is chasing. Both
    sit at 1.4. Camels and llamas are `AbstractHorseEntity` too and are excluded: neither is a horse in
    any sense that matters here.
  - **Parzival's bad swimming does not apply to something with gills** (`SwimmingDisablility`). The curse
    is his body's, and while he is wearing one that breathes water it is not the body in the water. Any
    `AQUATIC` form — fish, squid, dolphin, guardian, the drowned — is exempt.
  - **Datapack variants never reached a dedicated server's clients** (`MorphNetworking.MORPH_VARIANTS`,
    2026-09-27). This is why Vanilla Backport's wolf variants did not appear, and the definition file
    was innocent all along — `data/cataclysm/cataclysm_morph_variants/minecraft/wolf.json` is correct,
    its `required_mod` is the right id and its NBT key is the right key. The fault is one word:
    `ResourceType.SERVER_DATA`. On a dedicated server that resource manager exists **only on the
    server**, so the client ran the same reload listener against its own resources, found nothing, and
    drew a picker with no variants on it. In single-player the two halves share a JVM and the map is
    simply already full — which is exactly why this worked everywhere it was tested and nowhere it was
    played. The definitions are now sent on join and re-sent after a `/reload`. Only pack-defined
    variants travel; the derived ones are computed from a probe, which both sides can do themselves.
  - Still to come: the forms that are still costume — `MILKABLE` and `SHEARABLE` give nothing real —
    and the allay's held item, which is drawn well below its hands and has not been diagnosed. Defaults
    taken until said otherwise: eggs drop where you stand.

- **New, not yet play-tested: characters are faces of their own in the form picker** (2026-09-21). The
  Players tab lists every registered character first, in registration order, then the accounts from
  `playerdata/` that do not play one — an account that plays a character is offered *as* that character, so
  it is not listed twice. A character has a UUID of this mod's own making, derived from its name
  (`CharacterFaces`), which is what lets Grand and Katya be two faces with two skins rather than one shared
  account. Chat, death, join/leave and the tab list show the character's name. A character's kit and skin
  are read from its account's player file **while that is the character the account is playing**; otherwise
  they come from the last copy taken of it (`CharacterAppearances`, saved to
  `cataclysm/character_appearances.dat`), captured on a `/character` switch, on logout, on server stop and
  every five minutes of play, and only from the account the character belongs to (never from an operator
  playing it). A character nobody has been seen playing yet falls back to its account's file,
  which is what a character was before this. Its skin has to be sent to clients
  (`MorphNetworking.MORPH_CHARACTERS` → `ClientCharacterFaces`), because no client can ask Mojang about a
  UUID Mojang never issued. An Essential-only skin is not in the account's profile and cannot be captured;
  the Mojang skin of the moment is what gets kept. A character nobody has been seen playing has no skin of
  its own, and falls back to the skin of the account registered to play it — on the client through the
  account's UUID, which Mojang *can* answer for, and server-side through `MorphFaceProfiles` **under that
  account's own name**. Seen on the live server 2026-09-23 and fixed: the fallback asked for a profile named
  after the *character*, and `SkullBlockEntity.loadProperties` resolves a **name**, so every character wore
  the skin of whichever stranger owns that username — Yurehhh alone looked right, because that character's
  name is also its account's. Nothing wrong was saved (`capture` only ever stores the player's own
  profile), so a restart clears it; `whenFilled` now refuses character faces for the same reason.
  **A character's name is the name everybody sees**: somebody who plays one is shown as that character in
  chat, death, join/leave and the tab list whether or not they are morphed — a nickname that cannot be
  faked, since it comes from the registry. A morph worn on top wins while it lasts, and taking it off
  returns them to their character rather than to their account. The **nameplate** follows it too:
  `EntityRendererMorphMixin` asked only about morphs, so the name over a character's head stayed their account's
  while chat and the tab list said otherwise — it now falls back to the shown face from `ClientDisguises`,
  the same directory the tab list uses. The **name wipe** during a transformation took the unworn end of
  the wipe from the account, so a character's name flicked to their username for the length of every change
  and back at the end of it; it now reads the character being played, sent with the faces as an `active`
  flag. Only the character you are **currently playing** is kept out of
  your picker; your other characters stay, since turning into the one you are not is the whole point of
  keeping a look for each. **A shown name can be typed at a command** (`PlayerManagerMorphMixin`):
  `/msg Grand` reaches them and tab-completion suggests it, beside the account name rather than instead of
  it. Asked only after vanilla has failed to find anybody by that name, which is the safety argument for
  borrowed faces — while the real owner of a name is online they are who it reaches, so a disguise cannot
  take delivery of their messages. **The Discord avatar** asks its service about the *account's* UUID for a
  character (`DiscordMcChatCompat.avatarUuid`): a character's own UUID is this mod's, and mc-heads answers a
  default skin for it, which is why characters came out as default faces while players were right. A server
  whose `avatarApi` uses `{player_textures}` gets the character's exact saved skin instead. **Wire format changed: server and every client must run the same
  build.**
- **Fixed, not yet play-tested: a trinket put on in creative spread into every trinket slot** (2026-09-19;
  on the live server for about a year). Not ours, but between Trinkets 3.7.2, Arsenal and vanilla's creative
  protocol. Arsenal and Trinkets both add slots at the end of `PlayerScreenHandler`'s constructor; each
  Trinkets rebuild re-appends its slots behind Arsenal's back slot, so every trinket slot number moves by one.
  The client rebuilds on every trinket sync, the server only at join and on slot-size changes, so after a
  respawn they could be one apart. The creative screen sends slots by number, a trinket sync makes the next
  click re-send every trinket slot, and the server wrote each into its own slot of that number without a
  validity check (Trinkets lifts vanilla's slot limit and nothing else). Each click moved every trinket one
  slot on. Evidence: lavizraPkipE's save has plastic drinking hats in the first seven trinket slots in
  Trinkets' order, spell-book slot included. Fix: `TrinketSlotNumberingMixin` rebuilds once when a player is
  created and renumbers every `Slot.id`, so later rebuilds change nothing on either side (and Arsenal's back
  slot stops pointing at the last trinket slot); `CreativeTrinketSlotGuardMixin` refuses a creative write of
  an item into a trinket slot type that is not valid for it (validator predicates only — not `canEquip`,
  which would refuse half of a move between two slots) and resyncs the client. **Already-duplicated items
  stay in saves** — remove them by hand.
- **Fixed, not yet play-tested: after a relog, a disguise showed the wrong trinkets on clients whose mod list
  differs from the server's** (2026-09-18). Loadouts went over the wire as `writeItemStack`, i.e. by registry
  number. Fabric 1.20.1 sends the client the server's numbering from `ServerPlayConnectionEvents.JOIN` — the
  same event that re-sends everyone's loadouts — and ours could go first, so the Cataclysm Test client read
  lavizraPkipE's drinking hats and vampiric glove as Malum prideweaves, a creative scythe and a spirit pouch,
  which drew nothing. The dev client matched the dev server's mods and never saw it; on the live server,
  with server-only mods, every client would. Items now go by name (`MorphLoadout.writeStack`, item NBT), and
  block forms likewise (`MorphState`, `NbtHelper.fromBlockState`). **Wire format changed: server and every
  client must run the same build.**
- **Fixed, not yet play-tested: a disguised first-person arm wore the wearer's own gloves as well as the
  borrowed ones** (2026-09-18). Own power glove + borrowed vampiric glove, drawn together. Artifacts draws
  the first-person glove from `getAllEquipped`, and `TrinketComponentBorrowedMixin` only hides the
  wearer's own while `MorphRenderScopes` says a body is being drawn — which was bracketed around the
  third-person body only. `HeldItemRendererMorphMixin` brackets vanilla's two first-person arm calls.
  Covers the transformation's arm passes too (they run inside the same call).
- **Fixed, working: right-clicking armour or an elytra while disguised deleted real gear**
  (2026-09-17). Wearing a chestplate, disguised as somebody in armour, right-clicking an elytra deleted the
  chestplate and put a copy of the imitated player's chestplate in the hand; clicking that deleted the elytra.
  Reproduced on the dev server — the save held lavizraPkipE's exact Strafe chestplate and neither original.
  Dispensers and `/item` had the same hole. See "The rule everything here is built on". Play-tested on the
  dev server 2026-09-18: the swap now trades with the real piece. Dispensers and `/item` not yet tried.

- **The character registry is in its testing block.** `CharacterSpellBookRegistry` registers all fifteen
  characters to one account (`c37deccd-…`, EpikParZival) so every character can be tried in game; the
  real per-player block sits commented out above it. **Swap the blocks back before a build reaches the
  live server**, or every player there loses their character and one account holds all of them.
- **Fire damage numbers disagree with their own comments.** `FireDamageQuirk` says it halves fire damage
  for everyone; its constant is `0.4`. Axel's `FireDamage` works an example on `0.25`; its constant is
  `0.1`. So in play everyone takes 40% of fire damage and Axel takes 4%. Decide which was meant.
- **Scott: the threshold curse is play-tested, its second round is not** (2026-09-18). Played on the dev
  server with two accounts: barred, knock, invite, revoke, turn away all worked. The flicker reported there —
  a door swinging open and shut, a wall block vanishing and popping back, snapping back after dropping into a
  yard — led to the solid barriers (*Threshold Curse › Solid, on both sides*); with them came the projectile
  barrier and character names in `/threshold`. Those are verified by throwaway gametests (a fake Scott lands
  on the air at wall height, stops at an open doorway, his arrow and snowball are turned back), **not yet in a
  game** — the client side cannot be reached headless. Bewitchment (with Patchouli, Pehkui and Voice Chat) is
  in `Cataclysm Test` and both dev runs since 2026-09-19, so blood and capsules can be played. Existing houses
  need `/threshold claim` on one door before they bar Scott — every door placed before this build is unowned.
- **Scott: invitations are per door since 2026-09-21** — see *Threshold Curse*. Worth testing that one
  "come in" no longer opens a second house of the same owner, that answering does nothing when the two of
  them are at different doors far apart, and that the written offer still arrives when the owner is out of
  earshot. Nineteen checks on the store itself (per door, save and reload, old saves) pass headlessly.
- **Scott: two ways a house stopped barring him, both fixed** (2026-09-21) — *The walk that wandered in* and
  *Whose home it is*. Both were found from the test world rather than from the code: its doors were scanned
  on a copy of it, headless. Worth re-testing on the round yard with the steps, and on a house where two
  people have each placed a door.
- **Scott: a door of his own no longer opens somebody else's house** (2026-09-21). See *Threshold Curse ›
  Whose home it is*. Worth re-testing on a house where two people have each placed a door, which is how it
  was found: walls, roof and door should all bar him again.
- **Scott: asking out loud is built and played in English; Dutch is not tested at all** (2026-09-20) — see
  *Scott › Asking*. English recognition is verified end to end on the dev server with synthetic voices (two
  Windows voices × twelve phrases, through Voice Chat's own Opus encoder and decoder, into the speech pack
  loaded from its jar) and then played for real. **Dutch has never been spoken to it**: this machine has no
  Dutch voice, so the Dutch model was only checked for the damage it can do to English — it hears "oke" in
  "no, go away" — which the weighing in `ThresholdPhrases.weigh` now handles. What a Dutch speaker actually
  says, and whether `ThresholdPhrases`' Dutch list matches it, is open. The live server needs
  `cataclysm-speech-1.1.0.jar` in its mods folder (see *Deploying*), and runs Linux x64 presumably — Vosk's
  Linux build is in the pack but has only run on Windows here.
- **Registered with nothing behind them yet:** Lucina, Yurehhh, Wett, Crow, Lavizrap.
- **Shader packs: the transformation is play-tested with Solas V3.7; Complementary is read, not yet
  played.** Under Complementary check the transformation, the hurling trail and the Bloodspark arc — the last
  two drew nothing under *any* pack until now, and neither has been looked at under one. **Fabulous** has not
  been looked at on its own: turn Iris's shader toggle off, then stand the player partly behind a block. The
  `Cataclysm Test` profile has no Sodium or Iris; the dev client has Sodium, Sodium Extra, Reese's and Iris.
- **Disguises: play-tested and working on the dev server** (2026-09-16) — chat, death, bleed-out,
  incapacitated, join and leave, the form kept through death, and graves named and skinned as the face while
  still owned by the wearer. **Live server** (2026-09-16, server log only): chat, join and leave under the
  borrowed name through ten faces and two relogs in disguise; Discord-MC-Chat 2.7.1 logged in and
  `DiscordMcChatCompat` raised no warning, and in the channel the names and avatars followed the face. Not
  exercised live: death, graves, Incapacitated.
- **Not ours: KoekieDennis's Discord avatar is a default Steve**, disguised or not (the real player had reported
  it before). mc-heads.net answers Steve for that account by UUID *and* by name, even on a fresh cache miss,
  while Mojang's profile has the skin and mc-heads draws it correctly by texture hash. Mineatar
  (`https://api.mineatar.io/face/{player_uuid}?scale=8`) and Minotar draw it correctly by UUID. Fix is the live
  server's Discord-MC-Chat `avatarApi`. **Not** `{player_textures}`: Discord-MC-Chat 2.7.1 reads
  `textures.SKIN.url` and catches only a missing textures property, so a player on a default skin (no `SKIN`)
  would throw there.
- **Seen once, not traced: a grave drawn twice.** One death showed "Grave of lavizraPkipE" on two grave
  blocks about three blocks apart, with the same protection timer, and breaking one removed both. The saved
  graves (`universal-graves.dat`) held exactly one grave per death, each owned by the wearer and carrying the
  saved face, and "Created grave" was sent once per death. Nothing of ours places blocks or display entities:
  the Graves hooks only change data, `updateDisplay` only rebuilds data, and the model rebinds a skull texture
  without spawning anything. Most likely a client-side ghost of Graves' Polymer display entities. If it happens
  again: does relogging clear it (client ghost), what does `/graves` list, and what happened just before —
  the first time, a grave had been broken nearby 16 s earlier and the player died again next to it.
- **Commands run by a disguised operator show the borrowed name to other operators and in the console** —
  `[lavizraPkipE: Killed lavizraPkipE]` — because a command source takes the player's display name. The
  `[Morph] … is now shown to everyone as …` log line still ties it to the real account. Could be split out
  if moderation wants the real name there.
- **First person may show your own glove and the borrowed one.** Outside a transformation the
  first-person arm asks Trinkets directly, which the seam answers as own ∪ borrowed, while third person
  swaps in the borrowed-only component. Unconfirmed; fixing it means scoping `MorphRenderScopes` across
  the arm methods without a flicker at the transition boundary.
- **Block morphs show no breaking progress**, only the result.
- **Shapeshifting has no limits** beyond its cooldown. Parzival and Kjenta carry it (2026-10-17).

### Housekeeping

- **Stale code comments.** `MorphLoadout`'s class javadoc still says a borrowed appearance is "illusion
  only" and that netherite does not make you tougher — borrowed armour has been real on both sides since
  the equipment mixin went common, and this exact stale claim already cost a round once. `NetherBuffs`
  says Regeneration I (the code applies II). `KatyaCharacter` promises a movement penalty "without the
  FOV-driven screen-sink"; `Tanker` applies plain Slowness I, sink and all. The two fire-damage comments above.
- **Diagnostics still in the tree**, all deduplicating and cheap: `[MorphKit]`, `[MorphPerf]`,
  `[MorphSkin]`, `[MorphClip]` behind `/morphdebug clip`, and `/morphdebug dumpskins`. The `[MorphTrinket]`
  trace, the immediate-provider probe and the sprinting-FOV recorder were pruned on 2026-10-17 (see
  *Fewer classes*); the perf and kit lines keep earning their place.
- **`EtfRenderContextCompat`** was built on a theory the measurements later disproved. It closes a real
  re-entrancy hazard and is kept as hygiene, not as a fix. It has an ETF 7.2 path since 2026-12-08 (see
  *Dependencies*).
- **Transitional:** `BlockMorphHandler.onJoin` still clears `NoGravity` for block morphs, left over from the
  removed lock. Deletable once no save predates the removal.
- **Illager RTS:** the active local system is documented below, including its integration baseline.

---

# Working on this mod

## Deploying a build — now automatic

**Every `gradlew build` copies the jar into the `Cataclysm Test` profile by itself.** The `deployToTest`
task is wired as `finalizedBy` on `build`; the destination is `deploy_dir` in `gradle.properties`.

**`gradlew runServer` opens the test client with it.** The chain is
`remapJar -> deployToTest -> runTestClient -> runServer`, so the jar is current and the launcher is up
by the time the server is listening. `test_client_exe` in `gradle.properties` points at it; clear that
line to stop it happening, or pass `-x runTestClient` for one run.

It **opens the launcher, it cannot press Play** — and that is a limit of the Modrinth App rather than a
thing left undone. Checked rather than assumed: its Start Menu shortcut passes no arguments, its
executable exposes no command-line flags, and no `modrinth` URL scheme is registered. Going further
would mean launching Minecraft ourselves, which means reproducing the whole command the launcher builds
— including the account's access token, which is not something to lift out of a log file.

The order is deliberate: `deployToTest` runs *before* the launcher opens, because a client already
holding the jar makes the copy REFUSED. Reversed, that guard would fire on every single run.

**The speech pack is not deployed anywhere.** `build` also makes `build/libs/cataclysm-speech-1.1.0.jar`
(102 MB: Vosk and its English and Dutch models, no code — see *Scott › Asking*). It belongs in the **live server's**
mods folder, once; it changes only when Vosk or the model does, not with Cataclysm. Clients never need it,
the test profile included — the dev server loads it from the build.

`Cataclysm Test` is the **only** profile to deploy to. `Reality Libratum` is the client for the live
server and runs whatever version that server runs, so writing a dev build there produces exactly the
kind of client/server mismatch this pack keeps getting burned by.

**Why it is automated rather than remembered.** Doing it by hand meant occasionally not doing it, and a
stale jar is invisible: neither the file name nor the version string changes between builds, so nothing
looks wrong and nothing warns. A session was spent chasing "the two clients disagree" that turned out to
be a profile two days behind.

**It refuses to overwrite a jar the game has open.** The JVM has it mapped, and replacing it corrupts
that process's view — the game then dies on whatever class it happens to load next with:

```
java.lang.RuntimeException: Failed to load class file for '<some unrelated class>'
Caused by: java.util.zip.ZipException: ZipFile invalid LOC header (bad signature)
```

That reads exactly like a mod bug and is not one. Windows refuses to rename a held file, which is the
only reliable way to detect it, so the task tries a rename first and prints

```
deploy: REFUSED — cataclysm-<version>.jar is in use. Close the game and build again.
```

rather than writing. The build still succeeds — a refused deploy is not a broken build — so **read the
line**: `deploy: ... (verified)` means it landed. The copy is then opened as a zip to prove it is intact,
because a truncated jar fails at class-load time, a long way from the copy that caused it.

## Comparing two clients — read this before diagnosing "they disagree"

Two long investigations ran under the heading "the dev client and the Modrinth client show different
things", and **both turned out to have nothing to do with there being two clients.** Both are written
up in the Morph chapters (*Solved: the borrowed skin defaulted*, *Solved: the eyes*), with every wrong
theory kept deliberately so none of them is re-derived.

- **The borrowed skin defaulted** — vanilla discards the profile it just resolved. It failed in
  singleplayer too; the cross-client framing was a symptom mistaken for the problem.
- **The eyes hollowed out during a transformation** — a vertex-consumer wrapper silently disables ETF's
  emissive layer. Six wrong theories, fixed by one interface.

**The rule both of them earned:** a client signed in as a different account is not a control. The dev
environment runs as `Player20` with a default skin, so ETF never activates there — which made it look
like a control while being the one place the suspect was switched off. Establish the account state before
reading any difference between two clients as evidence of anything.

### Rule out the jar first, and check its timestamp

The file name and the version string do not change between builds, so a stale jar looks identical to a current one. A session was lost to a profile two days behind. See the deploy note at the top of this document.

**Worse: never overwrite a jar while a client has it open.** The JVM has it mapped, and replacing it corrupts that process's view — the game then dies on whatever class it happens to load next with:

```
java.lang.RuntimeException: Failed to load class file for '<some unrelated class>'
Caused by: java.util.zip.ZipException: ZipFile invalid LOC header (bad signature)
```

That reads exactly like a mod bug and is not one. The deploy script refuses to write a jar that is in use — Windows blocks renaming a held file, which is the only reliable way to detect it — and verifies the copy with a zip integrity check afterwards rather than trusting the copy's exit code.

### The two clients may not be logged in as the same person

```
run/client       Setting user: Player404        ← the launcher's dev account
Cataclysm Test   Setting user: EpikParZival     ← a real Microsoft account
```

This matters more than it looks. Several mods gate per-player features on an authenticated session:

- **ETF** substitutes per-player skins only when it can resolve them, which is why `etf_skin:<uuid>.png` appears in one log and never in the other.
- **Essential** cosmetics need to authenticate before they will draw.

*(Essential can be installed in the dev environment to sign in with a real account, which changes this — so check the `Setting user:` line rather than assuming from which client it is.)*

The consequence is worth stating plainly: **when the two clients are authenticated differently, a difference between them is not evidence of a bug.** It is evidence that one of them has per-player mod features switched on. Any comparison has to establish the account state first.

### Resource pack order differs, and here it does not matter

The two profiles list `FreshAnimations` and `Fresh Moves` in opposite order, and order is override priority — so it looks like a cause. It is not: the two packs share only `pack.mcmeta` and `pack.png`, so neither overrides any of the other's content. Recorded because the difference is real and will be noticed again.

## Testing notes

- **The lift after a transformation was Pehkui (found and fixed 2026-10-16)** (`MorphManager.resize`).
  Another client saw a player who had changed from an armour stand back into themselves, or from
  themselves into a block, standing up to about 0.3 above the ground for a couple of seconds, hitbox
  and all; the changing player's own client never did. Both are changes into a *shorter, wider*
  body. **Cause:** Pehkui hooks `Entity.calculateDimensions` and, when a box gets wider, moves the
  entity to the nearest spot the new box fits, measured from the middle of the *old* box. That
  lands a body that also got shorter half the lost height higher. The transformation rebuilds the box
  every tick, so it climbed about 0.02 a tick. The changing player's own client is pulled straight
  back down by gravity, and the server takes its position from that client, so neither showed it. A
  watching client has nothing pulling them down until the server next sends a position.
  **How it was found:** two probes. The first logged sudden rises with stack traces, five per change,
  and caught only jumps (and that session had neither change in it). The second logged the height
  every tick on all three sides. Only the watching client was ever off, and the stack trace of its
  first rise went through `pehkui$calculateDimensions`. An earlier guess, sending watchers the full
  position at the end of a change, did nothing and is removed, as are both probes.
  **Fix:** every box rebuild of ours (the transition ticks on both sides, the swap, the client's
  receipt of a form) goes through `MorphManager.resize`, which calls `calculateDimensions` and puts the
  player back where they were if anything moved them. Vanilla never moves a player there; it is their
  own client's to decide.
- **The remapped jar kept deleted classes (2026-10-03).** Loom's `remapJar` wrote over the last jar
  instead of replacing it, so the deleted illusion package was still in the built jar. That also
  applied to the collidable mixin removed the round before (it isn't in the mixin config, so it never
  loaded). `build.gradle` now deletes the old jar first. To check a build, compare the class lists of
  `build/devlibs/*-dev.jar` and `build/libs/*.jar`.

- **The Test profile needs every mod that changes what the server sends** (2026-09-30). The dev server
  (`run/server`) and RL have **Crawl** (`crawl-0.12.0.jar`), which adds a 16th `EntityPose`; the Test
  profile didn't. Enchancement's slide puts players in that pose, so each time Lavizrap slid, the Test
  client failed to decode the pose (`EntityTrackerUpdateS2CPacket`, "Index 15 out of bounds for length
  15") and dropped the connection. Crawl was copied from RL into Test. A kick like that after another
  player does something is worth checking against the two mod lists first.
- **Which client is which.** The Modrinth `Cataclysm Test` profile signs in as the real account and takes
  its jar from `deployToTest`. The Gradle `runClient` signs in as an offline `Player###` — or as a real
  account when logged in through Essential — and takes its classes from `build/`, so it needs a restart
  after every build. **Read `Setting user:` at the top of a log before concluding anything from it.**

  | Log | Path |
  |---|---|
  | Modrinth client | `F:/Modrinth App/profiles/Cataclysm Test/logs/latest.log` |
  | Dev client | `run/client/logs/latest.log` |
  | Dev server | `run/server/logs/latest.log` |

- **One Gradle game launch at a time.** Two runs at once lock the remapper's working files.
- **With Iris installed, Fabulous is off whenever Iris's shader toggle is on — even with no pack chosen.**
  `graphicsMode:2` in `options.txt` then means nothing. Turn shaders off in Iris to test Fabulous.
- **The two clients hold separate configs.** `config/cataclysm/morph_sway.json` is per profile, and more
  than once the amplitude was set on one and not the other. Read the config of the client the screenshot
  came from, exactly as with logs.
- **A profiling run needs the game warm and several changes in it.** One transformation just after start
  measures class loading. `[MorphPerf]`'s `worst=` and `slow=` exist because an average hides a stutter.
- **A trace line proves a call happened, not that the call does anything.** The bunny hoppers "ticked" in
  the trace for a whole round while the method being ticked was empty.
- **Somebody standing next to you can hide a bug.** The borrowed-skin default only happened when the
  imitated player was *not* online — which was almost never the case during testing.
- **Logic that needs real blocks but no player can be checked headless, with a throwaway gametest.** Add a
  `gametest { server(); vmArg "-Dfabric-api.gametest"; runDir = "build/gametest" }` run to `loom.runs`, a
  `fabric-gametest` entrypoint to a class implementing `FabricGameTest`, and run `gradlew runGametest`; the
  server builds what the test builds, runs it and exits. **`build/gametest/mods` needs
  `porting_lib-2.3.15+1.20.1.jar`** (the umbrella mod — the classpath carries only its modules, which is why
  `run/server/mods` has it too). Mods from a profile's folder can be dropped in beside it; Fabric remaps them.
  Take all of it out again afterwards. Scott's home scanner and blood rework were verified this way.
- **The dev server can be driven headless over RCON** (2026-10-29, the dreamscapes). `gradlew runServer -x
  runTestClient` in the background (no launcher), `enable-rcon=true` and a throwaway password in
  `run/server/server.properties` for the length of it, and a twenty-line Python RCON client: every command
  comes back with its feedback, and `stop` shuts down cleanly so the world is saved. Chunks the world is not
  holding need a `forceload add` before an `execute … if block`, and a `forceload remove all` after.
  **Logic that needs a player** gets a throwaway command in `src/devrun` (an entrypoint in its
  `fabric.mod.json`) driving Fabric's `FakePlayer` — which is invulnerable, ticks nothing, and is not in the
  player list, so call what is being tested directly and invoke events through their `invoker()`.
  `FakePlayer.get` returns the same instance for a profile, so a fresh profile per test. Put
  `server.properties` back afterwards and take the command out.
- **A dev client can drive itself and take its own screenshots** (2026-10-29, Berlin's moons) — no hands on
  the user's mouse, which matters while they are playing. A throwaway `ClientModInitializer` in `src/devrun`
  (a `client` entrypoint), armed by a marker file in `run/client` holding a world's folder name: on the first
  title screen it calls `createIntegratedServerLoader().start(screen, world)`, presses through the
  `BackupPromptScreen` ("I know what I'm doing!" — **its labels are untranslated keys the first time it opens,
  while the language is still loading**, so match both) and the experimental-features `ConfirmScreen` (first
  button), calls the code under test on the integrated server's thread, points `client.player` with
  `setYaw`/`setPitch` and `prevYaw`/`prevPitch`, hides the HUD and calls `ScreenshotRecorder.saveScreenshot`
  into `run/client/screenshots`, which Read can open. It keeps `pauseOnLostFocus` off and the cursor unlocked
  every tick. Shaders by reflection on Iris's config (`setShaderPackName`, `setShadersEnabled`, then **`save()`
  before `Iris.reload()`**, which reads the file back), then `scheduleStop()`. Back up and put back
  `run/client/options.txt` and `config/iris.properties`, delete the marker and take the class out. **The window
  is still a window:** the user may click into it — once they did, and a run ended up in a world they had just
  made. **Answer screens from a tick, never from `AFTER_INIT`:** a button pressed during a screen's own setup
  runs the next screen's setup inside it, and once the load simply stalled on a backup prompt; record the
  screen, and press ten ticks later if it is still the current one. **Put `iris.properties` back between
  runs**, not only after the last: the shader switch saves it, so the next run starts with the pack on and its
  "plain" shots are not.
- **VanillaBackport and Platform are in Cataclysm Test, `run/server/mods` and `run/client/mods`** (2026-10-29, copied from RL).
  The scenes are built with pale oak and pale moss, and the blocks change the registry the server sends, so
  both sides need them or the client cannot join.
- **Compile stubs live in `src/stubs`, not in main** (2026-09-19). In main they were on the dev runs'
  classpath next to the real ETF, Artifacts and LambDynamicLights, and **Fabric shuffles mod order in a dev
  run** — so each launch was a coin flip over which copy of a class loaded. The dev client died in Artifacts'
  init (`CrystalHeartItem.addAttributeModifier` missing from the stub) one launch and in ETF on joining a server
  (`ETFTexture.<init>(Identifier)`) the next. Now `main` compiles against `sourceSets.stubs.output` and nothing
  runs with it, so no `jar { exclude }` is needed either. A new stub goes in `src/stubs/java`.
- **Speech can be tested without a microphone.** Windows' own voices (`System.Speech`, Hazel and Zira) write
  48 kHz WAVs of any phrase from PowerShell. A throwaway class in `src/devrun` — `ModInitializer` plus
  `VoicechatPlugin`, so it gets Voice Chat's API — can encode them with Voice Chat's Opus encoder, decode them
  with its decoder and `SpeechPack.feed` them on the dev server, logging what is heard. That is how the pack
  was verified; the class is gone again.
- **Bewitchment will not start in a dev run on its own**, because Pehkui 3.8.3 finds
  `MobEntity.method_5933` through `mapFieldName` — the field mapper — which is right in production and wrong
  in dev; the client or server then dies in Bewitchment's init with `NoSuchMethodError: Identifier.method_60655`.
  **Fixed for good since 2026-09-19** by `src/devrun`: a second mod, `cataclysm_devrun`, that `runClient` and
  `runServer` load (`source sourceSets.devrun` on both runs) and the jar never contains. Its one mixin adds
  `public Entity method_5933()` to `MobEntity`. Any other mod that only breaks under named mappings gets its
  fix there too, and a throwaway gametest run wants `source sourceSets.devrun` as well. IntelliJ needs a
  Gradle reload before its run configs pick up the `devrun` module.

## Dependencies: what is at which version, and how to update (2026-12-08, user's requests)

"update all mods and depencies, including fabric api and fabric loader to the latest versions, not the minecraft
version itself." Then, asked: Loom 1.19 "no"; the dev runs' other mods "yes"; Loader 0.20.1 as the minimum
"update it"; the unused Common Protection API "yes remove it"; ETF 7.2 and EMF 3.3 once our ETF compat was
ported, "Yes to both, cant we just add back the emmisive layers if we update?". Every dependency was checked against its newest release for Fabric 1.20.1 on 2026-12-08
(Modrinth's API filtered to `loaders=["fabric"]` and `game_versions=["1.20.1"]`, and each Maven's
`maven-metadata.xml`):

| Dependency | Version | Where it is set |
|---|---|---|
| Fabric Loader | **0.20.1** (was 0.19.5) | `loader_version`, and the jar's minimum: `fabricloader >=0.20.1`. The Test profile and Reality Libratum were on 0.20.1 already (read from the Modrinth App's database); a live server must be too |
| Fabric API | **0.92.13+1.20.1** (was 0.92.7) | `fabric_version` |
| Porting Lib | **2.3.15+1.20.1** (was 2.3.9) | `porting_lib_version` for the five modules compiled against; the umbrella mod for the dev runs is `libs/porting_lib-2.3.15+1.20.1.jar` (from Modrinth, hash checked), also in `run/client/mods` and `run/server/mods` |
| Essential (dev runs only) | **1.5.3** (Modrinth version `EWyXUCJC`, was 1.5.2) | `essentialDistribution` in `build.gradle`, and only there: not in `run/client/mods` (see below) |
| Simple Voice Chat API | **2.6.27** (was 2.5.0; the newest Voice Chat for 1.20.1 is 2.6.27) | `build.gradle`, compile-only |
| Already the newest for 1.20.1 | Yarn `build.10`, Pehkui 3.8.3, Spell Engine 1.10.10, Spell Power 1.6.1, TinyConfig 3.1.0, playerAnimator 1.0.2-rc1, Cloth Config 11.1.136, Cardinal Components 5.2.3, Trinkets 3.7.2, Lodestone 1.6.2.3f, Bewitchment 1.20-10, Arsenal 0.1.5, Ratatouille 1.0.9, Malum 1.6.3.0b, Vosk 0.3.45, the foojay resolver 1.0.0 | |
| The dev runs' other mods (`run/client/mods`, `run/server/mods`; the probe's folder is a link to the client's) | Platform 1.4.2, Vanilla Backport 1.2.2, Simple Voice Chat 2.6.27, Puzzles Lib 8.1.36, 3D Skin Layers 1.11.4; in the client, **ETF 7.2.8 and EMF 3.3.15** (was 7.1 and 3.2.4) once our ETF compat was ported (below). All from Modrinth, hash checked | the folders; the old jars are not kept |
| Removed | **Common Protection API** (nothing used it; 2.0.0 is for Minecraft 26.1 anyway) and its Maven, `maven.nucleoid.xyz`. Universal Graves on the dev server nests a copy of its own | |
| Kept back | **Loom 1.17.21**, the newest 1.17: Loom 1.19.7 needs a Java 25 Gradle daemon and Gradle 9.8 or newer (the user: not now) | |

- **Porting Lib is fetched only from `mvn.devos.one` now** (an `exclusiveContent` block, like Modrinth's and
  Voice Chat's). Ladysnake's and uuid.gg's Mavens answer **502, not 404**, for a file they do not have, and
  Gradle stops at an error rather than trying the next repository: a version not yet in the cache could not
  resolve at all. 2.3.15 nests no MixinExtras (2.3.9 did), so that exclude is gone.
- **ETF 7.2 changed what our ETF compat is built on, and the compat was ported to it; 7.1 still works.**
  `javap` on both jars: `ETFVertexConsumer`'s provider is ETF's own `URenderTypeToVertexConsumer` now (a class
  wrapping a `VertexConsumerProvider`), not Minecraft's, so `FormClipVertexConsumerEtfMixin` (see *Solved: the
  eyes*) would be asked for methods it does not have: a crash on the first transformation of a skin with an
  emissive layer. And `ETFRenderContext` is down to three methods; its state moved to `ETFState`. Now:
  - **Two mixins, one per shape of the interface.** `FormClipVertexConsumerEtfMixin` (7.1) is unchanged.
    `FormClipVertexConsumerEtf72Mixin` declares 7.2's four methods as plain methods (only one stub of the
    interface can be compiled against, and it is 7.1's), and its `etf$getProvider()` wraps our `FormClipProvider`
    in ETF's new type, so the emissive buffer is still fetched back through it and clipped like the body. A
    compile-only stub of `URenderTypeToVertexConsumer` joined the stubs.
  - **`EtfMixinPlugin` reads ETF's interface from ETF's jar** (ASM, without loading it) and applies the mixin
    whose four methods match it exactly, by name and descriptor (Minecraft's types through the mapping resolver,
    so the dev run's Yarn names match too). For the 7.2 one it adds the interface to the class in `postApply`.
    Not by version number: an ETF that changes the interface again gets neither mixin and a warning, not a
    crash. It logs its choice, e.g. `ETF 7.2.8: Cataclysm's ETF compat uses FormClipVertexConsumerEtf72Mixin`.
  - **`EtfRenderContextCompat` has a 7.2 path.** 7.2 pushes and pops each entity render's state itself
    (`mount`/`unMount` in `EntityRenderDispatcher.render`), so a nested render leaves the outer entity and the
    layer-modify and overlay-phase stacks as it found them. Still single-slot are four static fields: the
    model-part depth (which the pop sets to zero), the features flag, and the patching and properties-only-random
    flags. Those are saved and put back. The 7.1 path is kept, used when 7.2's class is not there.
- **Do a Barrel Roll 3.6.1+1.20.1 is an optional compat** (2026-12-13), client only: in the Test profile, Reality
  Libratum and `run/client/mods` (so in the probe too). `compat/DoABarrelRollCompat` reads how far it rolls the view
  (its `RollCamera`, mixed into `Camera`; a compile-only stub in `src/stubs/java/nl/enjarai/doabarrelroll/api`) so a
  stunned glider's fall rolls on from their bank (see the 2026-12-13 round). Named only in a nested class touched
  when `do_a_barrel_roll` is loaded; an API that changed reads as no roll, once, not a crash.
- **ETF's "Emissive trims" warning** ("For an unidentified reason, 3D Skin Layers and Iris together break emissive
  armor trims", on ETF's Mod conflicts screen with both installed) only informs (2026-12-12, from the 7.2.8 jar): it
  is registered with no fix attached, so unlike some of ETF's warnings it turns no setting off, and ignoring it only
  hides it. Its `ETFArmorHandler`, with a `renderTrimEmissive`, is called by nothing in 7.2.8 or 7.1 (nor by EMF
  3.3.15); trims, drawn from an atlas, would go through ETF's sprite hooks (`MixinSpriteIdentifier`,
  `MixinSpriteCoordExpander`) — read from the jar, not traced in a run. Why Iris and 3D Skin Layers together break them ETF does not say, and it was not reproduced here: no
  compat fix yet. It matters only with a resource pack that gives trims emissive textures.
- **Essential comes from `build.gradle` only; a second copy in `run/client/mods` crashed the dev client**
  (2026-12-12). The mods folder had its own Essential container (1.3.10.6, updated to 1.5.3 with the rest), so
  Essential's loader found two and loaded Essential twice. That had gone unnoticed while Essential was already
  remapped; the first launch after the update downloaded 1.5.3 and remapped it to the dev mappings, and the second
  load then failed before the game started (`Failed to remap Essential to dev mappings`, caused by
  `FileSystemAlreadyExistsException`: the first load leaves a zip file system open on a jar the second one opens).
  The copy was taken out (kept in the session's scratchpad, not the repo); a probe client on the dev client's own
  classpath and Essential state then loaded Essential once and ran through. In a debug log, a second batch of
  `A newer version (314) of mod vigilance ... is already loaded, skipping` means Essential is loading twice.
- **A newer version is not always for this Minecraft.** A library whose `fabric.mod.json` names no Minecraft
  (Common Protection API) can still be built for another one: read `Fabric-Minecraft-Version` in its jar's
  manifest before taking it.
- **Checked:** the build and deploy, each time. A headless dev server (`runServer -x runTestClient`, stopped
  over RCON), twice: Loader 0.20.1, Fabric API 0.92.13, Porting Lib 2.3.15, and the second time Vanilla Backport
  1.2.2, Platform 1.4.2, Puzzles Lib 8.1.36 and Voice Chat 2.6.27; ready in 5 s, saved and stopped cleanly; no
  mixin of ours failed (the warnings Porting Lib's client mixins on a server and other mods' optional compat, the
  errors recipes for mods not installed). The probe client (`launch_probe2.py`: a server run's classpath plus
  Minecraft's client-only libraries, since Loom keeps only the last run's arg file), twice: with ETF 7.1 it
  started with Essential 1.5.3, joined, drew the ward and two transformations (mischief, then default) and quit
  cleanly; with ETF 7.2.8 and EMF 3.3.15, before the port, the mixin was left out and the run went through
  without a crash. **After the port**, twice more, with a throwaway resource pack giving the zombie an emissive
  layer (bright head, chest and arm fronts), at night, two transformations into a zombie: on ETF 7.2.8 and EMF
  3.3.15 the plugin chose the 7.2 mixin, and the glow showed during both transformations, only on the part of the
  zombie already arrived (the head stayed Parzival's, unlit, until the rim passed it); on ETF 7.1 and EMF 3.2.4,
  through the 7.1 mixin, frame for frame the same. No errors; the pack was removed afterwards. Vanilla Backport 1.2.2 adds Copper Age and Mounts of Mayhem content, on by default (its config corrected
  itself), and a world's recipe books drop its old `minecraft:saddle` and `minecraft:bundle` recipes with an
  error line each. Not played.
- **The Test profile is the Modrinth App's** and was not touched: Loader 0.20.1 already, but still Fabric API
  0.92.12, Porting Lib 2.3.9, Essential 1.3.10.6, ETF 7.1 and EMF 3.2.4, and the older versions above. Its
  "update all" would take ETF to 7.2.8 and EMF to 3.3.15, which the jar supports as well as 7.1.

## Rules learned the expensive way

Each of these cost at least one full round of work, and each applies well beyond where it was learned.

| Rule | Learned on |
|---|---|
| **All work happens on `fabric+1.20.1_dev`. Never create a branch** (the user's rule, 2026-12-07) | The twentieth round was built on a new branch, `character-rewrite`; it was moved back onto `fabric+1.20.1_dev` and the branch deleted |
| **A borrowed item is never written into the wearer's real inventory, and a slot that is written as well as read cannot be lied to on the server.** | The off-hand override going common: one press of F duplicated a borrowed item and destroyed a real one, in survival |
| **A name is not an identity: resolve a profile by UUID unless the name really is a Mojang username** | `SkullBlockEntity.loadProperties` resolves names, so a character face looked up by character name dressed every character in a stranger's skin |
| **No write may be decided by a borrowed read** — a slot that stays borrowed needs every read-then-write path pointed at the real item | Armour "written through `equipStack`" was called safe; right-clicking an elytra read the borrowed chestplate first and deleted two real items on the live server |
| **Any wrapper around a `VertexConsumer` silently disables every mod that checks the consumer's type.** Carry their interfaces, or push the capability into the object that already holds the identity | ETF's emissive eyes; Sodium's `VertexBufferWriter`; 3D Skin Layers |
| **Instrument the object the data flows through, not the object you own** | Six diagnostics that could never have seen ETF's emissive layer |
| **Vanilla's `ADDITIVE_TRANSPARENCY` is `ONE, ONE` and ignores alpha.** Hand-written glow that fades by alpha needs `LIGHTNING_TRANSPARENCY` (`SRC_ALPHA, ONE`) | The band's first falloff; three rounds of god-ray shapes |
| **Whatever decides what the server resolves must decide what the wire is told** | The kit handover leaving `MorphEquipmentSync` on the applied form |
| **A derived timing is not a free timing** — check what it actually derives to | A handover hung off a swap tick that lands at 83% of the change |
| **Becoming somebody is when their appearance is read again; leaving them is exactly when it must not be** | Loadouts, skins and Essential skins — three separate times |
| **Unknown is not the same as different** | Rims on gear whose owner's skin had not downloaded yet |
| **A stale note is worse than no note, because it is trusted** | "Borrowed armour has no mechanical effect" |
| **Every `@Mixin` class needs a json entry and every entry a class** — a missing registration fails in total silence | `LivingEntityRendererMorphMixin`, written and reasoned about for weeks while unregistered |
| **Never ask the world's entity buffer to draw one layer from a world-render event.** Under a shader pack Iris replaces it with a batched buffer whose `draw(RenderLayer)` is empty. Draw through a buffer you own (`LateWorldDraw.consumers()`) | The late glow, the hurling trail and the Bloodspark arc, all at once |
| **A disguise changes the name the game prints, never the profile name.** Commands, selectors, scoreboards and permissions resolve by it | `MorphDisguise`: `/msg` must still reach the person being imitated |
| **Anything inside `EntityRenderDispatcher.render` also runs in Iris's shadow pass**, from the sun's camera | The transformation glow recorded for `LAST` from the shadow pass |
| **Under a shader pack, a render layer must name a vanilla program Iris replaces, and one the pack keeps to colour alone.** Iris blocks all writes from programs it does not replace; a pack's surface programs write material data too. The eyes program is the safe one | The hurling trail and Bloodspark arc drawing nothing; Solas's water breaking behind the rays |
| **Never put cross-side state in `DataTracker.registerData`** — ids are positional and the two sides' mod lists differ | Carry On's carry state under Real Nicknames |
| **Put the bookkeeping where the thing happens, not where you remember it happening** | The loadout snapshot recorded in `apply()` while `beginTransition` took the reading actually worn |
| **Smoothing must tell a dropout from a departure** | Seam-light rays lingering on a head after the rim had gone |
| **A finding that explains less than the symptom is not the cause, however well evidenced** | Two faint eye pixels, real and measured, while a whole eye was missing |
| **For "it looks wrong", render the intermediate value; don't reason about it** | The hurling trail's tip anchors |
| **Read the exact code that produces the output** — a builder's units included | Lodestone's `setColor` dividing by 255 |

---

# Characters

## Character build system (2026-11-13, user's requests): structure only

What a character is built from, in `parzival.cataclysm.character.build`. Two passes the same day gave the pieces a place
and sorted every character's powers, perks, skills and traits into it; a third put every item in `item/` and the
character classes side by side in `character/type/` (`ParzivalCharacter` and the rest, no package each). No gameplay
changed, no class was renamed, no string id changed
(identifiers, NBT keys, channels, translation keys, config keys and files), and nothing read a build then (power
styles read the domains since 2026-12-07, below). On branch `build-system`. Four kinds of pieces:

- **Domain** (`Domain`): a shareable lens powers are seen through, plus perks only that domain gives; several
  characters can share one. Two layers:
  - **Base**: exactly one per character, the species (`WolfDomain`, `HumanDomain`, `PiglinDomain`, `ElfDomain`).
    Only removable in very specific circumstances.
  - **Overlays**: any number, stacked on the base, gained and lost (`MischiefGodDomain`, `ChaosGodDomain`,
    `WarGodDomain`, `GreekHeroDomain`, `VampireDomain`, `WitherDomain`, `MageDomain`, `CursedPhoenixDomain`).
  - Powers are seen through the base first, then each overlay in the order added
    (`CharacterBuild.domainsInLensOrder`). Perks add up, and an overlay's perk replaces one with the same id from
    below (`CharacterBuild.perks`). Losing an overlay falls back to what is underneath. An overlay too strong for its
    base strains it (`Domain.strainOn`: none, light, heavy).
  - **Perks** (`Perk`, physical or mental) belong to their domain and are declared in it, with any code that already
    did them beside it: the wolf's Instinct and Hearing; the mischief god's Wit, Intellect and Languages; the
    piglin's Piglin Aura and Lava and Fire Immunity (`PiglinAura`, `LavaFireImmunity`); the wither's Wither Immunity
    and Nether Buffs (`WitherImmunity`, `NetherBuffs`); the mage's Magic Protection (`MagicProtection`); the
    vampire's Nyctophilia, Undead Aura, Threshold Curse and Grand Vampire Blood (`Nyctophilia`, `UndeadAura`,
    `ThresholdCurse` with the threshold in `threshold/`, `GrandVampireBlood`; its Photoderm Capsules are an item,
    in `item/`).
    Not traits.
  - **The cursed phoenix** stays a status effect (`cataclysm:cursed_phoenix`, `CursedPhoenixEffect`, in the domain's
    `effect/`; its Maligold Scythe is an item, in `item/`); `CursedPhoenixDomain` only names what it makes of whoever
    has it.
    No perks yet, and in no build: a domain, but one only the status effect lays on someone ("a domain, but can only
    be applied to characters via the status effect"). Power styles count it, outermost, while the effect lasts
    (`ActiveDomains`, 2026-12-07); it gives none yet.
  - **Chaos Morph** (Kjenta changing other people, `ChaosMorph`, its wave `client/ChaosWaveEffect`) sits in the chaos
    god's package: it is the chaos god's way of morphing, not a power of its own, and is in no build (Kjenta's has
    Morphing and the Chaos God). Its look is Kjenta's transformation, her style's (`MorphManager.lookOf`): the
    `default` look since 2026-12-08, the Chaos God giving no style for now (see Power styles, below).
- **Power** (`Power`): a shared system, seen through the character's domains unless it opts out (god strength is not
  tied to a domain). Its hotbar actions are the existing `CharacterPower`s; which slot each sits on is still
  `PowerSlots.assign`. Built: god strength, Sorcery, Telekinesis, Morphing, Scorched Earth (Grand's ultimate), Fire
  damage (far less damage from fire, `FireDamage`), Ice protection (immune to freezing, `IceProtection`) and the
  Illager RTS (Rafiu9's RTS, raids and captains, "technically its not really a power, but well just classify it as
  one", 2026-12-08). Stubs,
  not built yet: Illusion (decoys and fake sounds), Invisibility (unseen, slipping grabs and traps), Teleportation
  (including swapping places), Theft (items or effects), Hexing (misfortune), Conjuration (daggers that vanish),
  Pocket space (hidden weapon slots). Every one is drawn in its user's style (2026-12-07: their domains', and their
  character's own over it), by reading the style's traits where it draws or plays something. See Power styles, below.
- **Skill** (`Skill`): learned, the character's own, survives losing their powers; a proficiency, lacking, average,
  skilled or exceptional.
- **Trait** (`Trait`): what the body or mind is like, physical or mental, born with or acquired: perfectionism
  (mental, born); cancer (physical, acquired; `CancerAttack`); arachnophobia (mental, born; weakened and slowed near
  spiders, `SpiderWeakness`); tanker (physical, acquired from an experiment gone wrong; `Tanker`). Unrelated to
  `MorphTraits`, which is about borrowed mob bodies.

Perks and traits are descriptive only: an id, a name, a description (meant for the character book, not wired in yet)
and a kind; their text is `Text.literal`, to be rewritten. Mental ones stay descriptive; physical ones may get
behaviour later. What already does what one describes keeps doing it itself, switched on by its character's
`register()` and `tick()` as before, whatever the build says.

**The builds**, defined at the end of each character's `register()` (`CharacterBuilds.define(BOOK_KEY, …)`):

| Character | Base | Overlays | Powers | Skills | Traits |
|---|---|---|---|---|---|
| Parzival | Wolf | Mischief God | God strength, Sorcery, Telekinesis, Morphing, Illusion, Invisibility, Teleportation, Theft, Hexing, Conjuration, Pocket space | Swimming, lacking | Perfectionism |
| Kjenta | not decided | Chaos God | God strength, Sorcery, Telekinesis, Morphing | | |
| Grand | not decided | War God, then Greek Hero | Scorched Earth (god strength taken off, 2026-12-06) | Swimming, exceptional | Cancer |
| Katya | not decided | | | | Tanker |
| Ace | Piglin | Wither | | | |
| Axel | not decided | Mage | Fire damage, Ice protection | | |
| Valtr | not decided | Mage | | | Arachnophobia |
| Scott | not decided | Vampire | | | |
| Illager (Rafiu9) | Human, for now | | Illager RTS | | |

Open: Axel's build has the mage's Magic Protection on paper, which his code does not give him (only Valtr's
switches it on). The elf is in no build yet. The human is the Illager's base (2026-12-08: "Illager isnt really a
domain, unless its a different species then human do human for now"), until Rafiu9 says what species the Illager is.

**Items** are none of the four kinds: every one is in `parzival.cataclysm.item`, beside `CataclysmWeapons` and the
scythes that were there: Grand's Spear of Divinity and Gerolstein helms (`GerolsteinArmorMaterial`; the helm's
renderer in `client/render/`, beside the other renderers), Mackenzie's Bloodspark Rod, the vampire's Photoderm
Capsules, the cursed phoenix's Maligold Scythe, and the egg hunt's tracker (`EggTrackerItem`). Their two mixins are
in `mixin/item/`: `GrandOnlyCraftingMixin`, and `client/BloodsparkShockRenderMixin`.

`character/type/` holds the characters' classes (`AceCharacter`, `AxelCharacter`, `GrandCharacter`, `KatyaCharacter`,
`KjentaCharacter`, `ParzivalCharacter`, `ScottCharacter`, `ValtrCharacter`, and Rafiu9's `IllagerCharacter`, beside
them since 2026-12-08, when the rest of his `illager/` became the Illager RTS power in `power/illagerrts/`).

```
character/build/
├── CharacterBuild · CharacterBuilds    A build (immutable, a builder) · every character's, by book key
├── style/    PowerStyle · PowerStyles · PowerStyleSync · client/ClientPowerStyles    how powers look and sound
├── domain/   Domain · Perk · ActiveDomains
│   ├── human/ · wolf/ · elf/ · mischiefgod/ · wargod/ · greekhero/    the domain alone
│   ├── piglin/          PiglinDomain · PiglinAura · LavaFireImmunity
│   ├── wither/          WitherDomain · WitherImmunity · NetherBuffs
│   ├── mage/            MageDomain · MagicProtection
│   ├── vampire/         VampireDomain · Nyctophilia · UndeadAura · ThresholdCurse · GrandVampireBlood ·
│   │                    threshold/ (client/ too)
│   ├── chaosgod/        ChaosGodDomain · ChaosMorph · client/ChaosWaveEffect
│   └── cursedphoenix/   CursedPhoenixDomain · effect/CursedPhoenixEffect
├── power/    Power, and the hotbar framework: CharacterPower · PowerSlots · PowerNetworking · PowerSync ·
│             PowerSpellCasting · PowerSpellSource · client/
│   ├── sorcery/         SorceryPower, and Sorcery as it was (client/ too)
│   ├── telekinesis/     TelekinesisPower, and Telekinesis as it was (client/ too)
│   ├── godstrength/     GodStrengthPower · GodAbility
│   ├── morphing/        MorphingPower · ShapeshiftAbility · ShapeshiftSelection, and the morph as it was
│   ├── scorchedearth/   ScorchedEarthPower · ScorchedEarth · ScorchedEarthWave · ScorchedEarthCooldown ·
│   │                    client/ScorchedEarthChargeVfx
│   ├── firedamage/      FireDamagePower · FireDamage
│   ├── iceprotection/   IceProtectionPower · IceProtection
│   ├── illagerrts/      IllagerRtsPower · IllagerRts · IllagerBook · IllagerSounds · ability/ · client/ ·
│   │                    pillager_plus/ · raid/ · rts/   Rafiu9's (2026-12-08)
│   └── illusion/ · invisibility/ · teleportation/ · theft/ · hexing/ · conjuration/ · pocketspace/   stubs
├── skill/    Skill · swiftswimming/ (SwimmingSkill · SwimmingDisablility · SwiftSwimming)
└── trait/    Trait · perfectionism/ · cancer/ (CancerTrait · CancerAttack) · arachnophobia/ (ArachnophobiaTrait ·
              SpiderWeakness) · tanker/ (TankerTrait · Tanker)
character/type/   AceCharacter · AxelCharacter · GrandCharacter · KatyaCharacter · KjentaCharacter ·
                  ParzivalCharacter · ScottCharacter · ValtrCharacter · IllagerCharacter (Rafiu9's)
item/             every item (and CataclysmWeapons)
mixin/item/       GrandOnlyCraftingMixin · client/BloodsparkShockRenderMixin
mixin/character/build/
├── domain/   piglin/ (the Piglin Aura's targeting) · vampire/ (the undead aura's two, the threshold's two)
└── power/    the hotbar framework's · sorcery/ · godstrength/ · morphing/ (block/, client/) · firedamage/ ·
              illagerrts/ (Rafiu9's)
```

What moved, for older notes and commits that name the old packages:

| Was | Now |
|---|---|
| `morph` | `character.build.power.morphing` |
| `mixin.morph` | `mixin.character.build.power.morphing` (the ETF config's package with it) |
| `character.power` | `character.build.power` |
| `character.sorcery`, `mixin.character.sorcery` | `character.build.power.sorcery`, `mixin.character.build.power.sorcery` |
| `character.telekinesis` | `character.build.power.telekinesis` |
| `mixin.character.power` | `mixin.character.build.power` |
| `character.ability.GodAbility`, `mixin.character.ability.LivingEntityGodDamageMixin` | `…build.power.godstrength` |
| `character.ability.ShapeshiftAbility`, `ShapeshiftSelection` | `character.build.power.morphing` |
| `character.type.parzival.ability.SwimmingDisablility`, `character.type.grand.ability.SwiftSwimming` | `character.build.skill.swiftswimming` (`skill.swimming` at first) |
| `character.type.grand.ability.CancerAttack` | `character.build.trait.cancer` |
| `character.type.ace.ability.PiglinAura`, `LavaFireImmunity`; `mixin.character.type.ace` | `character.build.domain.piglin`; `mixin.character.build.domain.piglin` |
| `character.type.ace.ability.WitherImmunity`, `NetherBuffs` | `character.build.domain.wither` |
| `character.type.axel.ability.FireDamage`; `mixin.character.type.axel` | `character.build.power.firedamage`; `mixin.character.build.power.firedamage` |
| `character.type.axel.ability.IceProtection` | `character.build.power.iceprotection` |
| `character.type.valtr.ability.MagicProtection` | `character.build.domain.mage` |
| `character.type.valtr.ability.SpiderWeakness` | `character.build.trait.arachnophobia` |
| `character.type.katya.ability.Tanker` | `character.build.trait.tanker` |
| `character.type.scott.ability`, `.threshold`; `mixin.character.type.scott` | `character.build.domain.vampire`, its `threshold`; `mixin.character.build.domain.vampire` |
| `character.type.grand.war_god.scorched_earth`, `character.type.grand.client.fx.ScorchedEarthChargeVfx` | `character.build.power.scorchedearth` (the VFX in its `client`) |
| `character.type.kjenta.ability.ChaosMorph`, `character.type.kjenta.client.ChaosWaveEffect` | `character.build.domain.chaosgod` (the wave in its `client`) |
| `character.type.parzival.cursed_phoenix` (`effect`) | `character.build.domain.cursedphoenix` |
| `character.type.<name>.<Name>Character` (each in its own package) | `character.type` |
| `character.type.grand.item.*`, `character.type.mackenzie.item.BloodsparkRodItem`, `character.type.scott.item.PhotodermCapsules`, `character.type.parzival.cursed_phoenix.item.MaligoldScytheItem`, `egghunt.item.EggTrackerItem` | `item` |
| `character.type.grand.client.render.GerolsteinHelmRenderer` | `client.render` |
| `mixin.character.type.grand.GrandOnlyCraftingMixin`, `mixin.character.type.mackenzie.client.BloodsparkShockRenderMixin` | `mixin.item`, `mixin.item.client` |
| `character.type.illager` (all but `IllagerCharacter`), `mixin.character.type.illager`, the GameTests' `character.type.illager.raid` (2026-12-08) | `character.build.power.illagerrts`, `mixin.character.build.power.illagerrts`, `character.build.power.illagerrts.raid`; `IllagerCharacter` to `character.type` |

- **A package named `build` is ignored by git** unless excepted: `.gitignore`'s `build/` (Gradle's output) matches
  every folder of that name. `!/src/**/build/` under it lets these through; without it the files stay out of every
  commit with no warning but an ignored colour in the IDE.
- Mixins: none new, none removed (still 163 both ways); the mixin configs' entries follow the moves.

### Lineage, standing and essence (2026-12-06, user's request: "code structure first")

The rewrite of the character system starts with the structure, before the character sheets, which are to be written
from it. Still descriptive only: nothing reads any of it for gameplay yet.

- **`character/build/lineage/`**: `Lineage`, a record of the pantheon a character's line goes back to (`GREEK`,
  `NORSE`, `EGYPTIAN`, `IRISH`, or none), where they were born (`TERRA`, `OTHERWORLD`, `OTHER_UNIVERSE`) and the line
  in words; and `Standing`, what their pantheon's myths would call them (`MORTAL`, `HERO`, `GOD`). Canon: where a
  pantheon's own myths have a rule (who can become a god, whether a gift can be taken back), it wins over RL's
  general rules.
- **`character/build/essence/`**: `Essence`, a record of a kind (`ARCANE`, `DIVINE`), how far it has come (`TRACE`,
  below manifesting; `MANIFESTED`, at `MANIFESTS_AT` 100 or past it; `FAR_PAST`) and the inherited `Aptitude` (how
  easily it grows), undecided everywhere for now. The canon behind it is in the class's notes: in the body and the
  blood, trained like a muscle, a domain waking up with it, children inheriting only how easily it grows.
- **`CharacterBuild`**: `lineage()`, `standing()`, `essences()` and `essence(kind)`; the builder's `lineage`,
  `standing` and `essence` (one of each kind).
- **War God, and a Greek hero over it** (2026-12-07): Grand keeps `domain/wargod/WarGodDomain`
  (`cataclysm:domain/war_god`, "War God"; for a day, 2026-12-06, it was `domain/war/WarDomain`, "War"). A domain is
  shared and does not make whoever has it a god: over it he has `domain/greekhero/GreekHeroDomain`
  (`cataclysm:domain/greek_hero`, "Greek Hero", an overlay, no perks yet). In the Greek myths a hero (hemitheos) can
  carry a god's powers without being a god, and only the gods can make a mortal a god, almost always Zeus
  (Heracles). Grand has the War God's powers, from the essence in Mhór's old body, but is a hero.
- **The builds**: Grand, the War God's domain with the Greek hero's over it, Greek, born on Terra, "Mhór's father's family, far down the line, with a trace of
  Zeus's blood", a hero, divine essence far past manifesting, and no god strength (his strength and toughness are
  the essence in Mhór's old body; see Open). Parzival, Norse, Terra, "Loki's line", a god, divine essence
  manifested. Kjenta, from another universe, pantheon not decided, a god, divine essence manifested. Axel and Valtr,
  arcane essence manifested (a mage's domain wakes up with it). The rest undecided.
- Mixins: none new.

### Power styles: by domain, and by character over it (2026-12-07 and 08, user's requests)

Asked for in steps: looks by domain ("every power should be set up like that"); then "make the current sorcery style
pretty basic ... we need to make a base, where we can easily build ontop of, and make super clear instruction in
ModStatus.md. And this for every power that is there, so its super easy to add new powers, or make an effect for a
domain, colours for certain powers that have a setable colour stay dependent per character"; then add-ons to powers
per character, in each power's package (built, then dropped); then "make the style, not the colour domain specific ...
a domain would determine the style, and if we wanna make it perfect, we make the domains in such away, that when we
make a power, that it automatically catches the style if its applied to a character with a specific domain"; and on
2026-12-08 "we could also add for domain styles, charcater styles, thay overshadow any domain style, and or combines
the domain style with the character style, so we can have variation per character, this should be able to be
determined in the character classes then". Built across both days, replacing two earlier tries (look hooks per power;
add-ons per character and per power), neither played; compile-checked, not played. Nothing looks different from
before but Sorcery's sigils, now off.

**Taken off the domains for now** (2026-12-08, fourth round: "Remove any domain styles for now. Except for parzival's
morph transition. Ill look at a default look myself, and tweak it until its right. Then we can start with proper domain
styles that the powers can easily mimic."). The Chaos God gives no style: Kjenta's bubble sweeps, and her
transformations and those she causes are the `default` look. The Mischief God's gives only its transformation
(`mischief`, Parzival's). Every other power, and every other character's changes, are in their default looks. The
system and its traits stay, for the proper domain styles to come.

**The idea.** A **style** is a few general traits about no power in particular: how what a power makes forms and goes,
whether it leaves sigils, whether it crackles with lightning, what it sounds like. A domain gives one in its class, for everyone with it; a character can
give one of their own in their build, on top of their domains' or in place of it. Every power reads the traits where it
draws or plays something and does it its own way, so every power has its user's style, a power made later too, with
nothing written for that power. Colours are never a style's: they stay the character's.

**Where everything is**

| What | Where |
|---|---|
| A style and its traits | `character/build/style/PowerStyle`: immutable, made with `PowerStyle.builder()`; `PowerStyle.PLAIN` is everybody's who has none |
| A domain's style | the domain's own class, `style()`, beside its perks (`ChaosGodDomain`, `MischiefGodDomain`) |
| A character's own style | their build, in their character class (`character/type/<Name>Character.register()`): `.style(...)` or `.styleInstead(...)` |
| Who has which | `style/PowerStyles`, on the server: `of(entity)`, `of(power, entity)`; the rule itself, the same on both sides, `resolve(build, domain, throughDomains)`; `domain/ActiveDomains`, someone's domains in lens order |
| Telling the clients | `style/PowerStyleSync` (S2C `cataclysm:power_style`); on the client `style/client/ClientPowerStyles`: `of(entityId)`, `of(power, entityId)` |
| Colours | the character's, never a style's: `SorceryThemes` (the two colours Sorcery and Telekinesis draw in) and `PowerSlots.colour` (the icon), both in the character class |

**Which style someone has** (`PowerStyles.resolve`):

1. **Their domains'**: their domains, outermost first (the Cursed Phoenix while its effect lasts, then the overlays
   newest first, then the base), the first whose `style()` is not null, whole: an outer domain's replaces an inner
   one's, traits and all. Losing the overlay falls back to what is underneath. None: plain.
2. **Their character's own**, if their build gives one:
   - `.style(s)` **combines**: each trait `s` sets is theirs, each it leaves unset stays their domains'; sounds both
     change, theirs (`PowerStyle.over`).
   - `.styleInstead(s)` **overshadows**: `s` alone, whatever the domains give; a trait it leaves unset is plain.
3. A power that opts out of domains (`Power.seenThroughDomains`, God Strength) skips step 1: the character's own over
   plain.

A trait is *unset* when the builder was not given it; it reads as plain's. Decided on the server every half second
from who is playing whom; sent when it changes, to the player and whoever sees them, and to anyone who starts seeing
them, as where it comes from (the book key, if their build has a style; the styled domain's id). Each client works it
out with the same rule, every build and domain being known on both sides.

**The traits**

| Trait | Plain | What it is | How each power reads it |
|---|---|---|---|
| `formation(Formation)` | `SWEEP` | How whatever a power makes comes and goes: `SWEEP`, front to back the way its maker faces; `PIXELS`, pixel by pixel, each at its own random moment. `Formation.order(facing, random)` gives each piece its turn, 0 first, 1 last | Sorcery: the bubble forming and going (`SorceryVisuals.bubble`). Nothing else forms anything yet (until 2026-12-08 it also chose Morphing's look; that is `transformation` now) |
| `sigils(boolean)` | off | A sigil (two rings of pixels and a six-pointed star turning between them) where a power strikes hard | Sorcery: hard hits of the chain, a combo's finisher, the runes at the heart of the clash's circles. Telekinesis: a detonation |
| `lightning(boolean)` | off | Lightning in what a power draws: arcs, forks crawling, jagged bolts, a beam zig-zagging and its thread thrown anew, an arm's glow jumping and flickering (2026-12-12: "try to remove as much of the lighting or electricity effects on the default sorcery effects"); and lightning's sounds, its crack and its thunder and a trident's thunder (2026-12-13: "yes remove the sounds too"), played as something else without it (`PowerStyle.calm`: a shulker bullet's hit, a dragon fireball's blast, a riptide's rush) unless the style voices them itself | Sorcery: all that crackled, drawn calm without it (see the 2026-12-12 round); by whose an effect is (`SorceryVisuals.electric`); its sounds through `voiced` (nobody's in the plain style's voice; a stun-killed body's and the crystal's crack on the client by the moment's and the formation's). Telekinesis: what it holds glows calm unless its holder's style has lightning (2026-12-13). The Illagers' strokes through `SorceryStrokes`: as they were |
| `transformation(look)` | `default` | How a body changing into another is drawn, its own or one its powers cause: a whole look by name, tuned in `morph_sway.json`. A trait of its own, not worked out from `formation`, since one domain's change may be nothing like another's (2026-12-08) | Morphing: every change of form (Shapeshift, `/morph`, a form running out) and Chaos Morph's changes of others, in the changer's look (`MorphManager.lookOf`; the config's `characters` map, set by hand, comes first). The name goes with the change, and each client draws it from its own `morph_sway.json` |
| `voice(sound, instead)` | none | Any sound swapped for another, or silenced with null, whichever power plays it | Sorcery: its sounds, in the style of whose power they are, wherever heard (`Sorcery.play(whose, at, ...)`, `Sorcery.sound(whose, world, at, ...)`, a bolt's burst in `EnergyBoltEntity`); a clash's own sounds are nobody's. Telekinesis and the rest: not yet |

**Every style now**

| Whose | Style |
|---|---|
| Mischief God (Parzival) | `transformation("mischief")` only: his changes are the line curling round the body. The rest of his powers in their default looks |
| Every other domain | none. The Chaos God's `formation(PIXELS)` (her bubble pixel by pixel, her changes the `chaos` look) was taken off on 2026-12-08 |
| Every character | none of their own |

**How to give a domain a style.** Only the domain's class:

```java
private static final PowerStyle STYLE = PowerStyle.builder()
        .formation(PowerStyle.Formation.PIXELS)
        .sigils(true)
        .voice(SorcerySounds.IMPACT, SoundEvents.ENTITY_EVOKER_CAST_SPELL)
        .transformation(MorphSwayConfig.MISCHIEF)
        .build();

@Override
public PowerStyle style() {
    return STYLE;
}
```

Return the same one every time (a constant). Everyone with the domain has it in every power, unless an outer domain of
theirs gives one, or their character's own overshadows it.

**How to give a character a style of their own.** Only their character class, in their build:

```java
CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
        .overlay(MischiefGodDomain.INSTANCE)
        // On top of the Mischief God's: still its transformation, and sigils besides.
        .style(PowerStyle.builder().sigils(true).build())
        .build());
```

or `.styleInstead(PowerStyle.builder().formation(PowerStyle.Formation.SWEEP).build())` for a style that is theirs
alone, their domains' not counting (here: things sweep, no sigils, every sound as it is, changes the `default` look).
One per character; a second
throws.

**How to make a power catch the style** (a new power, or a stub when it is built). Nothing to register or list: where
the power draws or plays something, it asks for the style of whoever's power it is (the caster, the thrower, the
hitter; for one of Sorcery's events that is `id` or `other`, as the event says):

1. On the client `ClientPowerStyles.of(<Name>Power.INSTANCE, entityId)`; on the server
   `PowerStyles.of(<Name>Power.INSTANCE, entity)`. Passing the power keeps one that opts out of domains to the
   character's own.
2. Whatever it makes that forms or goes: each piece in its turn, `style.formation().order(facing, random)`, `facing`
   how far the piece faces its maker's way (1 ahead, -1 behind), `random` a number of the piece's own from 0 to 1, the
   same every frame. As the bubble does.
3. Where it strikes hard: `if (style.sigils()) SorceryVisuals.sigil(at, normal, colour, colour2, size)`.
4. Every sound it plays: `style.voiced(sound)` of its user's style, nothing for null, wherever it is played, even at
   the one it hits. As `Sorcery.play(whose, at, ...)` does.
5. A change of body it causes: in the look of whoever causes it,
   `MorphManager.beginTransition(target, form, 0, MorphManager.lookOf(whose))`, as Chaos Morph does.
6. All of it in the colours it is handed (its user's), never colours of its own.

Then its row in the traits table. (Sorcery's visuals have `SorceryVisuals.style(id)` for short.)

**How to add a trait** (a new way for every power to look or sound). In `PowerStyle` only:

1. A field, null for unset; a setter on its `Builder`; a getter that gives the plain value when it is unset; and its
   line in `over` (this one's if set, else the one under's) and in the constructor.
2. When it chooses between ways of doing something, an enum (as `Formation`), so the next way is one more constant,
   with a helper on it any power can use (as `Formation.order`, a switch with no default, which stops compiling when
   a constant is added, so nothing is forgotten). When it is a whole look of its own (as `transformation`), it names
   the look, and the look's values live in its power's config.
3. Each power with something it fits reads it, and the traits table gets its row.

**A transformation, a whole look per domain.** Asked 2026-12-08: "for the morph power, it gets a bit difficult because
the transition might have a completely different style, like here we had the rim transition, and maybe a different
domain has the style of like their body contorting into a different morph, so think about that too. So like insane
level of customisation per domain." Where it stands: a domain names its transformation outright (`transformation`),
not worked out from its other traits, so two domains' changes need share nothing. The name goes with every change and
every client draws that look. The server's half (when the form changes, the pace, the kit changing hands a quarter of
the way in, the camera, the box) is the same whatever the look. A look is one kind only today, the rim: a line moving
over the body with the old form on one side and the new on the other, its shape, light, pixels and pace all tunable;
every look in `morph_sway.json` is one of these. A change that is no rim at all, a body contorting into the next, is a
second kind, drawn its own way: its look gets a `kind`, and where a changing body is drawn
(`EntityRenderDispatcherMorphMixin` to `MorphTransitionRenderer.renderCrossfade`, and the first-person arm in
`PlayerEntityRendererMorphMixin`) each kind has a renderer of its own, the rim's being what is there now
(`MorphTransitionRenderer`, `MorphSway`, `MorphSeamLight`, the dynamic light). Not built: there is no second kind to
build it against yet.

**Kept in mind.**

- Colours stay per character: a style is shapes, motion and sound, drawn in the character's colours. One domain's
  style on two characters is in each one's colours.
- A style changes looks and sounds. What a moment does to the game (who is hidden, paralysed, pinned, pushed, the
  view shaken) never depends on it.
- A transformation's look can still be named for a character by hand in `morph_sway.json`'s `characters` map, over
  their style.
- Mixins: none new.

## Character Spell Book System

Each real-world player has a hardcoded UUID mapped to one or more named "characters" (e.g. `parzival`, `rafiu`, `ace`). When that player joins the server, the system automatically forces their **active** character's spell book into their Trinkets `charm/spell_book` slot and keeps it there permanently.

### Multiple characters per player & `/character`

A UUID can be registered to **several** characters — `CharacterSpellBookRegistry` maps `UUID → ordered list of book keys`, and registration order matters: the **first** one is that player's default (e.g. the shared Grand/Katya UUID defaults to `grand`). A player with just one character always plays it; a player with several switches with **`/character <type>`**.

- `CharacterSelectionManager` holds the active choice per UUID and resolves `getActiveBookKey` = *saved choice if still valid, else the default*. Every `CharacterSpellBookAssigner` lookup goes through this, so the assigned book and its locks follow the active character. **Since 2026-12-08 the powers follow the book, not the selection** ("All characters should follow the book. The commands just apply the book."): `CharacterSpellBookAssigner.characterOf` is the character whose book is worn, and every power, perk, domain, style and colour reads it; the selection puts that book on. Since the third round that day, who a player is shown as (name, face, saved look) follows the worn book too (see the Illager RTS section, "Beams only, every character by its book").
- **Persistence:** the choice is saved to `<world>/cataclysm/character_selection.dat` (NBT, same pattern as the egg hunt) on every switch and on server stop, loaded on server start — so it survives logout and restarts. The file is a **sparse override map**: only non-default choices are stored, so a player who never switches always resolves to their default.
- **`/character`** (no arg) prints the active character and, for multi-character players, the roster. **`/character <type>`** switches; suggestions and validation are scoped to the running player's own list, so no one can select a character that isn't theirs, operators excepted (below). Switching (`switchActiveCharacter`) purges the old bound book, commits the selection, and assigns the new book; the old character's hidden buffs lapse within a few seconds as the ability tick now routes to the new character.
- **Operators play anyone** (2026-12-07, user's request): an operator (permission level 4, a full operator's: what `/op` gives by default, and the host's in singleplayer with cheats on; raised from 2 the same day, "do level 4 instead") is offered every character by `/character` and can switch into any of them, with or without characters of their own (`CharacterSelectionManager.canPlay(player, …)`, `isOperator`). Such a choice is *borrowed* (`isBorrowed`): it is saved like any other, but kept only while they are an operator. Every second the assigner checks, and a player who is not one any more is put back on their own default, or, with no character of their own, taken off it entirely, and told so (`returnBorrowedCharacter`). A borrowed character never sets its saved look (`CharacterAppearances.capture` skips it): that stays its own account's, so an operator's skin and kit never end up on somebody else's character. Switching into the Illager puts the portable Illager book on, for an operator as for Rafiu9 (see the Illager RTS section), and they keep it after switching away, as Rafiu9's book does.

### Book Assignment

`CharacterSpellBookAssigner` runs every server tick. Every 20 ticks it calls `ensureAssignedBook()` per registered player:

- Finds the Trinkets spell-book slot (Spell Engine 1.10's `spell/book`, then 0.15's `charm/spell_book`, then any slot by name).
- If the correct book is already there and stamped with the player's UUID, it deduplicates any copies in their main inventory.
- If the slot holds an unstamped matching book, it stamps it (adds NBT: `CataclysmAssignedSpellBook`, `CataclysmSpellBookKey`, `CataclysmBoundOwner`) and applies Curse of Binding.
- If the slot holds anything else, it displaces it to inventory/drops, then creates and places a new stamped book.

The slot is locked by three mixins (`LockedCharacterSpellBook*`) so players can't remove it. A thread-local flag (`runInternalBookMutation`) lets the system bypass its own locks.

### Spell Engine Integration

Each book is one of Spell Engine's trinket spell books (`SpellBookTrinketItem`), registered by `CataclysmSpellBooks` as `cataclysm:character/<key>_spell_book` (model at `models/item/character/<key>_spell_book.json`) and let into the `spell/book` slot by the `spell_engine:spell_books` item tag (`data/spell_engine/tags/items/spell_books.json`). The ids are the ones Spell Engine 0.15's `SpellBooks.createAndRegister` made (it appended `_spell_book`), kept so books already out there still count; 1.10 has no such helper. The books are empty: the powers live on hotbar slots. `CharacterSpellBookAssigner.resolveSpellBookItem` searches `character/<key>_spell_book` first; the fallback item id is `spell_engine:spell_book`. Book keys are matched **case-insensitively** — the registry may store a capitalised `"Parzival"` for display in `/character` while the item path and each `BOOK_KEY` constant stay lower-case. The system uses `TrinketsApi` to locate the slot.

### Characters & Abilities

> **The registry is in its testing block** — every character on one account. See *Status at a glance*.

| Character | Book Key | Abilities |
|---|---|---|
| Parzival | `parzival` | The god set (`GodAbility`: hidden Resistance I + Strength I, 50% magic reduction, fall/kinetic death protection) + swimming disability. Carries **Sorcery** on the first hotbar slot, **Telekinesis** on the second and **Shapeshift** on the last — the whole Morph System below. Item: the Maligold Scythe (an Arsenal `ScytheItem`). A Cursed Phoenix status effect is registered under his package |
| Grand (War God, a Greek hero) | `grand` | The god set (`GodAbility`); swims ~200% faster (hidden Dolphin's Grace, `SwiftSwimming`); **cancer attacks** (`CancerAttack`) — 1%/10s roll → crippling Slowness + Nausea for 3–7 s plus **3–8 armour-ignoring cough hits** (~1.5 hearts each); the fit always **opens on a cough** and the rest have random timing. Each cough plays a stylised hack/spit and sprays black gunk (`BlackSludgeParticle`) out of the mouth — it arcs under gravity, inherits his motion, rests on the ground and floats on water. Anything caught in the forward spray cone (range 5, line of sight) is **blinded for 6 s**. Per-life (cleared on respawn). Effects are hidden; Wither is cosmetic only (black hearts, damage cancelled) so a lethal fit reads as cancer, not withering. **Scorched Earth** ultimate (below). **Gerolstein helms**, which only Grand can take out of a crafting grid (`GrandOnlyCraftingMixin`). Item: Spear of Divinity (an Arsenal `AnchorbladeItem`). Shares a UUID with Katya and is the default of the two |
| Rafiu | `rafiu` | Pillager Aura (villager/golem/mob pacification), Pillager Plus member registry, trade surcharge, Bad Omen immunity. **Pillager King** (below): raid horns and royal raids, immune to raider damage, raiders within 32 blocks pacified |
| Ace | `ace` | Fire/lava immunity, Wither immunity, Piglin Aura (pacifies piglins, brutes, hoglins, blazes, magma cubes, ghasts and every undead short of the Wither), Nether-only hidden Strength II + Resistance II + Regeneration II |
| Katya | `katya` | Tanker: permanent hidden Resistance I + Slowness I. Shares a UUID with Grand |
| Kjenta | `kjenta` | The god set (`GodAbility`); Sorcery, Telekinesis and Shapeshift on the first, second and last hotbar slots, as Parzival has them; her changes are drawn in the **default** look since 2026-12-08 (**chaos** before), his as **mischief** (see *The transformations' looks*). **Chaos Morph** beside it: she changes other players (see *Chaos Morph*) |
| Valtr | `valtr` | Full magic damage immunity; **spider dread** — Weakness + Slowness near spiders, scaling with a proximity weight (normal spider = 1, cave spider = 2, capped at level III within 8 blocks; `SpiderWeakness`) |
| Axel | `axel` | Full freeze/cold immunity. Fire damage **reduced**, not increased: ×0.1 on top of the global ×0.4 (`FireDamageQuirk`), so 4% overall — see the open item about these constants |
| Mackenzie | `mackenzie` | The **Bloodspark Rod** (its own chapter below) |
| Scott | `scott` | The Grand Vampire (its own chapter below): **Nyctophilia** — hidden Strength I, Resistance I, Speed I at night, Slowness I and Weakness II by day; **Undead Aura** — the undead ignore him unless he hurts one, and then only that one fights back; **Threshold Curse** — cannot open or pass an owned door, nor enter the home behind it, uninvited; **blood rework** (with Bewitchment) — free healing, blood is a boost; **Photoderm Capsules** — belt trinket against the sun |
| Lucina · Yurehhh · Wett · Crow · Lavizrap | `lucina` · `yurehhh` · `wett` · `crow` · `lavizrap` | Registered; nothing yet |

Alys was removed as a character; her magic immunity lives on as Valtr's.

### How Abilities Work

- **Event-based** abilities (e.g. damage modification, mob targeting) are registered once in `register()` with a predicate that checks if the affected player has their equipped assigned book.
- **Tick-based** abilities (status effects, freeze clearing) are applied in `tick()` which `CharacterSpellBookAssigner` calls every tick per active player.
- **"Magic damage" definition is shared** (`character.damage.MagicDamage` — a damage *classification* helper, not an ability, which is why it lives in its own `damage` package rather than under `ability`): vanilla `minecraft:magic` + `minecraft:indirect_magic` plus anything tagged `c:is_magic` (covers Malum's `malum:voodoo` staff bolts and other modded magic).
- **Magic damage modification** (Parzival, Kjenta, 50% reduction) and **fire damage modification** (the global `FireDamageQuirk` and Axel's own reduction) cannot be done via Fabric's `ALLOW_DAMAGE` event (it only returns boolean). These use mixins into `LivingEntity.modifyAppliedDamage()` at `@At("RETURN")`, reading and overwriting `cir.getReturnValue()`. Multiple such mixins compose correctly since each reads the prior mixin's output.
- **Shared god power set** (`character.build.power.godstrength.GodAbility`): the bundle carried by every divine character — permanent hidden Resistance I + Strength I, −50% magic damage, and kinetic death protection — behind a single OR-combined "is a god" predicate. Each god's `*Character` class calls `GodAbility.register(::isOwner)` and `GodAbility.tick(player)`; **Parzival, Kjenta, and Grand** use it (Grand a hero, not a god, since 2026-12-06: see the build system). This replaced three near-duplicate per-character classes (`Effects` × 2, `MagicDamageReduction` × 2) and folded in the former standalone `KineticDeathProtection`, so a new god is one `register`/`tick` pair rather than a copied file.
- **Kinetic death protection** (part of `GodAbility`): fall/fly-into-wall damage is clamped so it leaves the player at half a heart unless they were already at (or below) half a heart — then it kills.
- **Mob targeting block** (Ace's Piglin Aura) uses a mixin into `LivingEntity.canTarget()` at `@At("HEAD")` to prevent acquisition at the root. Brain-driven mobs (Piglins, Hoglins) also need their `Brain` memory `ATTACK_TARGET` cleared separately since they use it independently of `MobEntity.getTarget()`.
- **Hidden status effects** use the 6-arg constructor: `StatusEffectInstance(effect, duration, amplifier, true, false, false)` — ambient=true removes particles, showIcon=false hides the HUD icon. Effects are refreshed via threshold check (reapply when remaining duration drops below 5s / 100 ticks).
- **Directional server-spawned particles** (e.g. Grand's cough, `CancerAttack.spawnPukeArc`): vanilla `ServerWorld.spawnParticles(...)` with **`count = 0`** is the only mode where the offset args are the particle's *velocity* rather than a random spread, so it can be launched along a direction. The cough sprays specks from the mouth along the look vector (with a random cone + slight lift) and adds the player's **position-delta motion** (`getX() − prevX`, reliable for players unlike `getVelocity()`) so the puke carries with him. Server-spawned particles sync to clients automatically — no packet needed.
  - **Velocity clamp gotcha → custom particle.** Vanilla's base `Particle(world, x,y,z, vx,vy,vz)` constructor *re-normalises* any launch velocity to a tiny fixed magnitude, so `count = 0` alone still drops most vanilla particles (block-dust, redstone) at the feet, and redstone dust ignores velocity entirely. Grand's gunk is therefore its **own pure-vanilla particle** — `DefaultParticleType` `cataclysm:black_sludge` (`index.CataclysmParticles`, `FabricParticleTypes.simple()`) rendered by `client.fx.BlackSludgeParticle`. Its constructor calls the **position-only** `super(...)` and assigns `velocityX/Y/Z` itself (bypassing the clamp), sets `gravityStrength`/`collidesWithWorld` so it arcs and lands, and a **10 s `maxAge`** (fading out over the last 1.5 s) so the dust dwells on the ground. Texture `assets/cataclysm/textures/particle/black_sludge.png` (16×16 soft dusty dot) + `particles/black_sludge.json`; type registered in `Cataclysm.onInitialize`, factory in `CataclysmClient` via `ParticleFactoryRegistry`. No Lodestone involved.

### Character Mixins

| Mixin | Purpose |
|---|---|
| `CharacterSpellBookPersistenceMixin` | Saves/loads assignment through player NBT (respawn, relog) |
| `LockedCharacterSpellBookScreenHandlerMixin` | Prevents removal via open screen interactions |
| `LockedCharacterSpellBookScreenSlotMixin` | Locks the trinket slot in screen rendering |
| `LockedCharacterSpellBookSlotMixin` | Locks the Trinkets slot object itself |
| `character.build.power.godstrength.LivingEntityGodDamageMixin` | Applies both `GodAbility` damage modifiers (−50% magic, kinetic-death clamp) for every god in one pass |
| `character.build.domain.piglin.LivingEntityCanTargetMixin` | Blocks mob target acquisition against Ace |
| `character.build.power.illagerrts.LivingEntityPillagerTargetMixin` | Blocks raid-mob target acquisition against Rafiu / Pillager Plus members |
| `character.build.power.illagerrts.LivingEntityBadOmenMixin` | Refuses Bad Omen to Rafiu and Pillager Plus members |
| `character.build.power.illagerrts.*` (twenty RTS additions, updated 2026-11-16; moved 2026-12-08) | The Illager RTS: see its section below and the Mixin Count Summary |
| `character.build.power.firedamage.LivingEntityFireDamageMixin` | Applies `FireDamageQuirk` to everyone, then Axel's own fire reduction |
| `item.GrandOnlyCraftingMixin` | Only Grand can take a Gerolstein helm out of a crafting grid (`Slot.canTakeItems`, which also covers shift-click) |
| `item.client.BloodsparkShockRenderMixin` | Makes anything in a Bloodspark arc judder on the spot (client, render transform only) |
| `character.build.domain.vampire.LivingEntityUndeadAuraTargetMixin` | `canTarget`: an undead mob Scott has not hurt cannot choose him, nor keep him |
| `character.build.domain.vampire.MobEntityUndeadAuraSetTargetMixin` | `setTarget`: refuses him to mobs handed a target directly — group revenge, reinforcements, a zombified piglin's horde |
| `character.build.domain.vampire.BlockItemThresholdMixin` | Records who placed a door or trapdoor; stops Scott building inside a home that bars him, on the server and, from the homes it was sent, on his own client |
| `character.build.domain.vampire.EntityThresholdBarrierMixin` | Homes that bar Scott are solid to him — added to the collision list `adjustMovementForCollisions` gathers, on client and server alike |
| `compat.bewitchment.BewitchmentBloodWardMixin` | Skips Bewitchment's blood-for-survival death ward for Scott. Own config, `cataclysm.bewitchment.mixins.json`, applied only when Bewitchment is installed |

## The powers kill switch (`CataclysmPowersConfig`)

`config/cataclysm/powers.json`, hot-reloaded a couple of seconds after it changes, so a power can be
killed mid-session without a restart. The file self-populates: `isEnabled(key, default)` writes any key it
has not seen back out with its default, so a new power appears in the JSON the first time it is checked.
It is **global** — disabling a key disables it for everyone holding that book. It gates
`grand.scorched_earth`, `grand.swift_swimming`, `grand.cancer_attack` and Scott's five —
`scott.nyctophilia`, `scott.undead_aura`, `scott.threshold_curse`, `scott.threshold_speech` (off: voice at a
door only knocks, and the speech model is never loaded), `scott.grand_vampire_blood` — and carries
`grandScorchedEarthCooldownHours` (48) and the numbers of Scott's blood (`scottRegenSeconds`,
`scottBoostRegenSeconds`, `scottBoostAttackDamage`, `scottBoostSpeedPercent`, `scottBoostBurnSeconds`,
`scottBatFormBurnSeconds`), all read live.

## Scorched Earth — Grand's ultimate

A five-second charge that releases an expanding blast wave.

- **Cast through Spell Engine, from its hotbar slot.** `data/cataclysm/spell/scorched_earth.json` defines the
  five-second charge (Spell Engine draws the cast bar and the cooldown); the slot's spell is offered by
  `PowerSpellSource` like every power's. The blast cannot live in the spell JSON — Spell Engine's impact
  actions are a closed enum with no terrain work — so `PowerSpellCasting` listens on `SpellEvents.SPELL_CAST`
  and calls `ScorchedEarth.onPrimary` on `RELEASE`, detonating immediately (a two-second post-release delay
  was removed; the charge VFX already carries the build-up).
- **The wave** (`ScorchedEarthWave`): a front sweeping from 10 to 30 blocks over 60 ticks, three
  explosions every five ticks around the current ring (power 2.5–6), ring damage 28, craters up to 5 deep,
  scorching and occasional fire behind it. Everything within **2.5 blocks** of the epicentre is left
  standing — every explosion carries a `PlatformSparingBehavior` that vetoes block destruction inside the
  platform, the only way to get a hard edge — so Grand ends on an island in a donut of ruin.
- **The cooldown is wall-clock and persisted** (`ScorchedEarthCooldown`). Spell Engine's cooldown manager is
  a per-player map with no NBT, so it resets on relog; for a 48-hour cooldown that is worthless. Written
  the moment the power fires, it ticks while offline and survives crashes; the spell JSON's own cooldown
  is still set purely so the on-screen indicator draws.
- **The charge VFX** (`ScorchedEarthChargeVfx`, client): fire dragged inward from every direction, then
  flung back out with the torn-up ground. It reads cast state directly, because `SPELL_CAST` only ever
  fires server-side.

## Arch-Illager / Illager RTS — Rafiu9

Local integration, 2026-11-12: `EpikParZival/cataclysm-1.20.1`, branch
`fabric+1.20.1_dev`, commit `7df9b5fcc1ed10ea803662b89823dffad238a0b8`, merged with
Rafiu9's local additions using the original downloaded sources as the merge base.
All Minecraft-facing text remains English.

The active code lives under `character/build/power/illagerrts` (`character/type/illager` until
2026-12-08), especially `rts`, `raid`, and `ability`. The roster grants Rafiu9 an initial Illager book, but **all Illager permissions
follow the worn, stamped book, never Rafiu9's UUID** (since 2026-12-08 the Illager's book works exactly like every
other character's; see below and "Beams only, every character by its book").
Spell Engine 1.10 uses the `spell/book` trinket slot; the old `charm/spell_book` slot is
also recognised. Carrying the book in the inventory or hand does not activate it.

The book works exactly like every other character's (2026-12-08, user's request: "The pillager book should work
exactly like the rest"): stamped for whoever plays the Illager (`CataclysmBoundOwner`) and bound (Curse of Binding),
put on and kept on while they play the Illager (the slot locked), and taken away when they switch to someone else.
Gone: the issued-once tag (`cataclysm_illager_book_issued`), the unlocked slot, the switch putting the book away or on
(`putAwayIllagerBook`, `putOnIllagerBook`), and the Illager book coming before the stamped one. The portable books
from before (their owner tag stripped, unbound) are made like the rest when found on a player (`IllagerBook.update`,
`migrate`): owned by the holder if they play the Illager, else by the account the Illager is registered to (the user
confirmed it, 2026-12-08), and bound,
their other data and enchantments kept. Whoever wears a stamped Illager book is the Illager, whoever it was stamped
for. This is the character's book only; the Pillager Plus book of names is a separate thing.

The current wearer receives RTS controls and snapshots, Seek horn and raid-stop access,
ravager control, raid protection, eligible kill credit and victory notifications. Removing
the book revokes these permissions; the client closes its RTS menu/selection, and a mounted
ravager dismounts its former wearer. Existing building buffs expire naturally within three
seconds unless the player remains an eligible Pillager Plus ally. Normal OP administration
is retained. Materials, population, settlements and ongoing raids belong to the shared
Illager kingdom and survive changing wearers. A new wearer can stop an earlier wearer's
Seek raid; handing over the book cannot bypass the one-active-Seek-raid limit.

- **P menu:** materials, population, five raid tiers, Litematica imports, building placement,
  and separate selections for settlements and defense areas. Vanilla defaults allow testing without schematic files.
- **Buildings:** Camp costs 150 materials, takes 5 minutes, has 4 builders; Outpost costs
  300, takes 15 minutes, has 5; Big Outpost costs 500, takes 30 minutes, has 6. Camp grants
  Haste and nearby 2x construction; Outpost Strength I; Big Outpost Strength I and
  Regeneration I, for allied illagers, Pillager Plus and the owner.
- **Builders:** place connected blocks floor first, then walls/details, then the next floor.
  They walk along built stairs, may place through walls within reach, and hold the correct
  block. No temporary oak-plank scaffolding. Idle builders eat bread and stroll, then resume;
  they remain after completion and reload. Legacy surplus workers remain, while concurrent
  assignments obey the crew cap.
- **Settlements:** overlapping selections of the same kind merge. Citizens and guards use bells and react
  to attacks. Raid targeting, sabotage, raid fire and raid TNT respect schematic volumes
  and exact settlement footprints, including concave merged areas.
- **Economy:** natural population growth; at 1,000 population, 1 material per 20 seconds of
  active server time. Eligible village victories award 150 materials. Free, Lesser, Mid,
  Big and King's raids scale in cost and strength; Free needs no population.
- **Seek horn:** commanded raids anywhere, allied-player protection, iron golem targeting,
  firestarters and bombers. Only bomber TNT produces the extra fiery blast.
- **Ravager:** mount, steer, horse-style jump, left-click bite, right-click roar, **V** charge.
  Charge breaks logs/planks and stops at stone.
- **Commands:** `/seekraid stop`, `/illagerrts materials add <amount>`,
  `/illagerrts population add <amount>`, `/illagerrts timeskip [minutes]`. Time skip advances
  budgets and growth; workers still physically place blocks.

A builder who falls below the next stair on an assigned route now chooses a new approach
from its feet. If another builder reaches the upper floor and can already place the assigned
block, the distant worker releases the assignment. Both still have to walk, look and obey the
usual placement order. The walking-and-climbing GameTest passed in three separate fresh worlds.

### Into the build system: one power, the captains on the beam, its sounds and looks (2026-12-08)

User's request: "move the illagers rts system into the build system as a single power, technically its not really a
power, but well just classify it as one. Illager isnt really a domain, unless its a different species then human do
human for now". Rafiu9 is to be asked what species the Illager is.

- **One power.** All of `character/type/illager` (`ability`, `client`, `pillager_plus`, `raid`, `rts`, `IllagerBook`)
  is now `character/build/power/illagerrts`, its mixins `mixin/character/build/power/illagerrts` (the mixin json
  with them), its GameTests beside them; `IllagerCharacter` moved up to `character/type` beside the other characters.
  `IllagerRtsPower` (`power/illager_rts`, "Illager RTS", no hotbar actions) is the power in the build. `IllagerRts`
  registers the RTS (its sounds, the engine, Seek raids, ravager riding, the Beast Tamer, the Duskbinder, the ward
  totem, the raid captains, the Illusioner Captain, the Pillager Plus aura and glint) and is what the character's
  `tick` and `onUseEntity` call. The Illager's build: base Human, for now; the Illager RTS power. Who has the RTS still
  follows the worn book (`IllagerBook.isWearing`), as above, not the build; since the next round every character
  follows its book ("Beams only, every character by its book", below).
- **The captains on the beam, not the stun blast** ("those illagers still rely on the pary to activate a beam
  clash"). A player charging a beam (X and Z held) at the Illusioner Captain makes him ready his: he stops, faces them
  and holds Sorcery's charging orb, his charge theirs (`IllusionerCounterClash.readies`). When theirs goes out he
  answers at once: the same two-person clash and seven-second duel as before, from the midpoint of their hands
  (`answer(Clash, …)`). He lets go if they stop. The `beam_clash` event's practice caster charges a beam at him
  instead of throwing a Stun Orb, and he readies and answers it. A beam reaching the Duskbinder's ward starts the ward
  channel (`DuskWardClash.start(Clash, …)`) as a Stun Orb did. The Stun Orb paths were taken out in the next round
  ("Make it beams only", below).
- **Sounds, a complete custom rework** ("the sounds need a compete custom rework, since codex didnt do that
  properly"): 24 sound events of the Illager's own (`IllagerSounds`, `illager.*`; 32 files in
  `assets/cataclysm/sounds/illager/`, mono, each with a subtitle), synthesised: war drums, a snare, a rising horn call,
  a low horn, a victory fanfare, an order's quill and knock, a hammer and bell, a guard's chains and drum, bowstrings,
  fire, a growl; the ward rising, cracking (three), shattering and its glass note, the dusk cast, a fang snap; the
  Illusioner readying his beam and answering, his starbow, two star arrows, a star burst, the fissure's crack and
  eruption. Each over a vanilla layer where one fits. Rewired: `IllagerBattleSounds` (the warden's sonic boom gone from
  the bellow), `RtsSounds`, `DuskbinderSounds` (the ward's struck and shatter through it), `WardOverload`,
  `WardTotemEntity`, `IllusionerCaptain`, `CaptainArrowEntity`, `StarfallFissureSounds`; the captain's beam and duel in
  `CaptainSounds`. Not yet: `StarfallFinaleAudio` (client), the Warbeast ravager's, the RTS screen's.
- **Its looks in Sorcery's** ("rewrite the vfx so that it fits the style for the current powers, cause what the
  illagers can do is mostly based off of the Sorcery system"): `sorcery/client/SorceryStrokes` lets anything draw
  Sorcery's flash, ring, wave, strike, burst and bits in colours of its own. The Illusioner's sparks and bursts
  (`IllusionerCaptainVisuals`, in his blue, 0x398DFF and 0xCBF8FF), the Starfall impacts (`StarfallArmory.impact`) and
  the Duskbinder ward's motes, crack stages, shatter and ripples (`DuskbinderWardVisuals`) are drawn with them instead
  of Lodestone's. The Duskbinder's hand beams were Sorcery's already. A first pass: the rest of the Starfall domain,
  the fissures and the Beast Tamer are as they were.
- **Found on the way, not changed:** wearing the Illager book cuts short another character's tick and use-entity in
  `CharacterSpellBookAssigner` (moot while the book takes the spell-book slot); the RTS follows the book, not the
  character selected; about 35 `isChunkLoaded` deprecation warnings; the Illusioner's duel is written for him to win
  after seven seconds, whatever the player does; the ward needs four beams at once (`REQUIRED` 4), and its channel
  follows the player's look, not the beam's lock; `IllusionerCounterClashGameTest` and part of
  `CaptainBeamIntegrationGameTest` were written for the Stun Orb trigger (updated in the next round, below).
- Compile-checked (with the GameTests), built and deployed 2026-12-08; not played. No config change.

### Beams only, every character by its book, the looks taken further (2026-12-08, second round)

User's requests: "Could u first run a test on my computer to look at the captain mob, the one with the big area that
turns into a galaxy. Call Rafiu Human for now. Keep the sound generator script. All characters should follow the book.
The commands just apply the book. U can take all visuals further make it awsome. Yes update it [the captain
GameTests]. Make it beams only."

- **Beams only.** A stun blast at a raid captain is a stun blast. Gone: the Illusioner's countershot
  (`IllusionerCounterClash.answer(EnergyBoltEntity, …)`, `respond`, `meet`), `EnergyBoltEntity`'s aimed-captain
  fields, `DuskWardClash.start(EnergyBoltEntity)`, and their calls in `Sorcery.collide` and `intoClash`.
  `stunBlastsClash` now only brings back stun blasts clashing with each other and joining clashes.
- **Every character by its book.** `CharacterSpellBookAssigner.characterOf(entity)` is who someone is: the character
  whose stamped book is in their spell-book slot (its own book item; the Illager's like any other, since the third
  round below), whoever it was stamped for; nobody in a dream; empty with none on. The ability tick and use-entity, `hasEquippedAssignedBook`, `PowerSlots` (powers,
  colours, hotbar), `ActiveDomains`, `PowerStyles`, Sorcery's palette and the morph sway and look read it, not the
  selection. `/character` still chooses and puts the book on (`switchActiveCharacter`, kept on by
  `ensureAssignedBook`). `CharacterBuilds.get` takes either spelling of a key. Rafiu (the Illager): base Human, as it
  was. Names, faces and looks followed in the third round (below).
- **The sound generator kept**: `tools/sounds/illager_sounds.py` (numpy and soundfile; scipy is blocked on this
  machine) writes the 32 OGGs into `assets/cataclysm/sounds/illager/`; give names to make only some. What it writes
  differs from the committed files only in each Ogg stream's serial number.
- **The GameTests updated.** `CaptainBeamIntegrationGameTest`: the practice caster's real beam answered; a beam at
  the captain readied at half charge, answered, and lost after the hold; stun blasts, and a captain behind cover,
  never duel; removing the captain ends the duel without hurting the shooter. `IllusionerCounterClashGameTest`: the
  stun tests gone; `commandStartsRealBeamDuelWithoutPlayerOrSorcery`. Compiled, not run.
- **A look at the captain, on this machine.** A separate dev client in `run/claude-visual` (gitignored; its own
  options and world, the dev client's mods and resource packs linked) with a throwaway probe mod (not in the repo)
  put a spectator by the Starfall domain on a sky platform, played `captain_event illusioner domain`, and saved
  screenshots, day and night, from outside and from inside. The galaxy floor, the rim letters, the constellation bows,
  the fissures, the great bow and the recall all drew. The plainest moments were the casting (a dark ball and a few
  rings), the opening and the recall. A second run looked at the new strokes below, and at the Duskbinder's
  corruption and fang and the Beast Tamer's roar and stun.
- **The looks taken further**: Sorcery's strokes over each captain's own drawing, on the client only, fewer with
  fewer particles.
  - The Illusioner (`StarfallMoments`): his light drawn into him as he casts, rings pulsing, a sigil at his feet; the
    domain bursting open in two columns of light, a burst, waves out to its edge on its own thirty-tick edge, three
    rings, lightning falling on it one bolt after another, and a shake; stars falling through it while it holds, a
    ring where each lands; a flash and two rings off every bow that looses; the great bow's sigil and rings; the
    target's sigil, ring and a strike when it locks, light rising off its edge until the arrow comes; the great arrow
    loosed in white light, rings and lightning; rings racing along each fissure as it warns, lightning up its curtain,
    flashes and bits when it tears; the domain pulled in, its light streaming from the shrinking edge, and a last
    flash, rings and a column. The great arrow's landing adds a burst, a column and lightning along the ground; an
    ordinary arrow's, a few bits. A domain first seen part way through does not replay what it already did.
  - The Duskbinder (`DuskbinderMoments`, on her effect packet): the corruption (green waves to 14 blocks, her sigil,
    rings, lightning to its edge, motes rising, a shake); the fang's warning (a sigil and rings where the jaws will
    close); the bite (flashes, rings, a wave, the jaws in lightning, bursts); a victim dragged under; a golem taken
    over (struck by a bolt in her three colours, her sigil under it). Her ribbons became pixels in the third round.
  - The Beast Tamer (`BeastMoments`): a roar throws rings off ahead of the mouth with a flash and a spray and rolls
    waves out to its reach; the rider's roar, the waves; a stagger wears Sorcery's stun rings for as long. In the
    stagger's pale sand (0xDBCFA6) and bone white.
  - `SorceryStrokes` gained a delayed `strike`, `pillar`, `sigil`, `burstOut`, `slam`, `firework` and `stunned`
    (`SorceryVisuals.pillar` new). The last stand opens in two columns under its sigil, and its portals flash as
    they fire (`StarfallMoments.lastStandBegins`, `lastStandShot`).
- **In pixels, and the End portal for a floor** ("For the vfx it should resemble the minecrafty style. Like pixelate
  it, also with the floor, for the starfall maybe its better to use the animated end portal texture for that"):
  - Every line the Starfall draws (`IllusionerCaptainVisuals.Geometry`: its rings, bows, arrows' glow, the recall's
    currents, the last stand's rays, the inscriptions' rails, the seals, the arrows' trails) is drawn in pixels:
    squares of light upright on the screen (since the third round as wide and tall as one facing the eye is seen there),
    one in every cell of the world's grid of sixteenths of a block the line passes
    through (so a slanting line is a staircase, not a row of dots; a cell landing on the one before it, where the
    line runs away from the camera, is left out so the overlap doesn't shine twice as bright), two pixels
    across at least, more for a wide line or a far one, a dimmer one twice the size in every other cell for its glow,
    as Sorcery's waves are. A strip lying flat on the ground (the domain's circles, the last stand's footprint and
    rims, the fissures' cracks and their dark beds) is tiles on the ground instead, each drawn once however many
    strips cover it. The fissures' curtains are stepped in flat bands four pixels high, not blended. Flat shapes
    (arrowheads, the bow's crystals, the curtains' shards, the cracks' end caps) followed in the third round.
  - The floor of the domain and of the last stand is the End portal: vanilla's sky and fifteen drifting layers of
    stars, projected on the screen as the portal is, in a program of its own (`shaders/core/starfall_portal`, in
    place of `starfall_galaxy`), cut exactly on the domain's outer line (third round). Under a shader pack it is
    still the old still galaxy (`textures/vfx/starfall_galaxy.png`).
- Compile-checked (with the GameTests), built and deployed 2026-12-08; looked at in the test client, not played.
  The third look found the End portal floor and the pixels drawing and the program compiling, but the
  inscriptions' rails broken into dots and bright overlaps up close; fixed by the cell-by-cell walk above, built
  and deployed, a fourth look started.

### The book is the character, and the rest in pixels (2026-12-08, third round)

User's answers: "1. Everything about that character should be connected to its book. 2. Yes [the Beast Tamer's sand and
bone]. 3. Yes, it should be pixelated [the Duskbinder's ribbons, the roar's glass shell, the flat shapes]. 4. The
pixel sizes are right, just for the end textured floor, is it posible to have it cut out exactly on the outer line?"
Then: "The pillager book should work exactly like the rest", and "this is about the illager charcater book, not they
pillager plus book".

- **Who someone is shown as follows the book.** `CharacterSpellBookAssigner.shownAs(player)`: the character whose book
  they wear (`characterOf`); in a dream, where the book is in the dream's stash, the one they wore going in (the
  user confirmed it, fourth round; `WORN`,
  kept through a dream and a logout; `lastShownAs(account)` for one not online). It decides the name everybody sees
  and the face (`CharacterFaces.activeFace(player)`, `MorphDisguise.of`), whose live skin and kit a character shows
  (`CharacterFaces.isBeingPlayed(server, key)`: its own account wearing its book; anyone else in it shows its saved
  look), the look saved (`CharacterAppearances.capture`: the worn book's character, still only by the account it
  belongs to), the characters packet (now also each online player and who they are shown as, for the name wipe),
  `/character`'s "Playing as", and the threshold's names and its name lookup (whoever wears a character's book
  first). A book put on or taken off by hand is noticed on the next tick (`noticeWorn`): the old character's look is
  saved and everyone sees the new name and face. The selection still chooses which book `/character` puts on and
  keeps on, and operator borrowing is still about the selection.
- **The Illager's book like the rest**: see the Illager RTS section's book paragraph above. `IllagerBook.isWearing` is
  `characterOf` on the server and the stamped book in the slot on the client. `IllagerBookGameTest` rewritten for it
  (a stamped book worn by another account gives the Illager and its face; an unstamped one gives nothing; the book is
  bound, owned, locked and put back; an old portable book migrates and stays on; a switch away takes it). Compiled
  on its own with javac: the GameTest source set does not compile as a whole, because `IllagerRtsGameTest` still calls
  `SeekRaidCommand.stopRaid`, commented out in cf026ad ("Temporaril disabled methods").
- **The End floor cut exactly on the outer line**: per fragment, at the radius of the domain's outer cyan ring
  (`StarfallDomainSurface.rim`: 0.8 inside the spreading edge), no longer the edge itself in quarter-block steps; the
  last stand's floor likewise. `DomainGrid` gone from `starfall_portal`.
- **Flat shapes in pixels** (`Geometry.sprite`, and `quad` through it): laid in the shape's own plane on a grid of its
  own, as an item's sprite is, so neighbours never overlap; one pixel of a block near, more far away; each pixel one
  flat colour from its corners' (the shards' and caps' gradients become stepped). Every flat shape of the Starfall's
  armory (`StarfallArmory`: arrowheads and fins, the bows' crystals, the charge's points, the falling shards, the
  glints) and the curtains' shards and the cracks' end caps (`StarfallFissureVisuals`).
  The last stand's beam columns are surfaces, not flat shapes, and stay as they were.
- **The Duskbinder's strokes in pixels**: her `Brush` (corruption skirt, fang ring, bite annulus, takeover coils,
  caster strands, and the ward's strokes through it) draws squares of the world's grid along each stroke with the
  Starfall's pixel lines (`Geometry.textured`, from the middle of each layer's solid texture), a wide stroke in up to
  four rows; Lodestone's trail builder is no longer used there. The ward's glass is in pixels since the fourth round
  (below).
- **Pixel lines no longer break into dots toward the screen's edges.** The test client (field of view 110) showed her
  strokes near the camera as separate squares a square apart: toward the edges of a wide view the world is drawn
  stretched, and a pixel only parallel to the screen stayed smaller than the step to the next cell. Each pixel of a line
  (`Geometry.square`, so the Starfall's lines too) is now upright on the screen and as wide and as tall as one facing
  the eye is seen there (at most three times), so neighbouring cells meet, without overlapping more than before.
  Found by running `Geometry` itself outside the game and drawing what it gives.
- **The roar's glass shell in pixels**: `roar_glass.fsh` draws each block of the screen (a 240th of its height, two
  pixels at least) as one, from the glass at the block's middle, so what is seen through it is a mosaic; its rim in
  five steps and its shine in four. Without the glass (a shader pack, minimal particles) each of its facets is one
  flat colour.
- Built and deployed 2026-12-08 and looked at in the test client (`run/claude-visual`): the floor ends on the outer
  ring, her strokes are unbroken staircases, the roar's glass is a mosaic with its rim and shine in steps; no shader
  errors. The book half (names, faces, the Illager's book) is not seen there and is not played yet. Her corruption's
  lightning is Sorcery's own strike (`SorceryStrokes.strike`), thin lines, and stays so: the fourth round's answer
  was to take the domain styles off (see Power styles).

### The ward's glass in pixels, and the domain styles off (2026-12-08, fourth round)

User's answers: "1. Yeah thats fine [the name kept in a dream], 2. Yes that js right [old Illager books on someone else
owned by Rafiu9's account]. 3. Yes make it pixilated too [the Duskbinder's ward glass]. 4. Remove any domain styles for
now. Except for parzival's morph transition. Ill look at a default look myself, and tweak it until its right. Then we
can start with proper domain styles that the powers can easily mimic." With a word on the morph power's transitions
being entirely different per domain (Power styles, "A transformation, a whole look per domain").

- **The ward's glass in pixels** (`DuskbinderWardVisuals`, `WardGlass`). Its layer draws through a new core shader,
  `ward_glass`: each block of the screen (a 240th of its height, two pixels at least, as the roar's glass) is one
  colour, taken at the block's middle; its brightness in steps of half a stop (each about four tenths above the one
  below, so faint glass and a bright flare both show them), its colour in sixteenths; fog faded as vanilla's lightning
  layer does it. Everything in that layer goes through it: the shell, the light out of its cracks, the burst (the
  palms' balls, the glare, the waves, the rays) and the flash. The shell is shaded point by point (each point its own
  rim brightness) so the steps run round it in bands, no longer one flat shade per facet. The cracks themselves are
  pixel lines, hot ivory with a jade glow in every other pixel (`Geometry.line` with a halo, as the Starfall's
  lines); the shards are pixel sprites, each corner its own colour (`Geometry.sprite`). Under a shader pack the shell
  is in flat facets as before, its cracks and shards still pixels. The totem's own crack light (`WardTotemModel`,
  its crown) is not the dome and is unchanged.
- **A pixel right at the eye is not drawn** (`Geometry.plot`, so every pixel line: the Starfall's, the Duskbinder's
  strokes, the ward's cracks): within half a block of the camera it is left out, and it fades in by a block and a half.
  Stood against the shell, a crack across the camera came out in pixels filling a quarter of the view.
- **The domain styles off**, all but the Mischief God's transformation, and the transformation a trait of its own
  (`PowerStyle.transformation`), with a `default` look in `morph_sway.json` (version 19) for the user to tune: see
  Power styles and *The transformations' looks*.
- Built and deployed 2026-12-08 and looked at in the test client (`run/claude-visual`): the dome in blocks of the
  screen with its rim in bands, from 34 and 18 blocks; its cracks pixel lines with their glow, the light out of them
  ending in stepped blocks; Parzival's change the green rim (`mischief`), Kjenta's the `default` look, the same rim in
  her purple and red (both through `MorphManager.beginTransition`, as Shapeshift makes them; `/morph` changes at once,
  with no transition); `morph_sway.json` replaced with version 19; no shader errors. The fade at the eye came after
  the first look and was not seen again (the second look's ward stood elsewhere); the shell going (the burst) was not
  caught. Not played.

### Sorcery integration with Illager RTS (2026-12-07)

The character rework and Illager RTS both change how Sorcery handles beams. Their merge at
`c60380a` dropped server hooks for the Duskbinder shield, the Illusioner counter and the
ravager's wall pin. This caused Java compilation to fail before Minecraft could start.
The upstream fix in `98842dc` restored the missing hooks. This follow-up keeps those
changes and routes a ward beam, a captain counter and an ordinary solo beam
separately. The shield still counts each attacker independently, the Illusioner duel
retains its two combatants, and regular beams retain the rework's power scaling.
On the client a lone caster pushing against the shield still feels its resistance.

All 111 Fabric GameTests passed, including a regression that intersects a solo beam with
each captain channel and with an ordinary clash. The remapped JAR passed its archive
check on top of `98842dc`. Both the IntelliJ Gradle `runClient` task in a separate
checkout and the packaged client using Fabric Loader 0.19.5, Minecraft 1.20.1 and Java 17
passed client startup. The packaged client also loaded a singleplayer world and the
player joined it with the complete Cardinal Components API 5.2.3 installed. The development
title screen capture is stored locally in
`build/reports/captain-wards/sorcery-merge-client-title.png`. These checks did not use
the reporting player's launcher profile or establish the cause of their separate crash.

### Commanded raid captains and Royal Guards (2026-12-06)

| Commanded raid | Captain arrival |
| --- | --- |
| Free Raid | No special captain |
| Lesser Raid | The Beast Tamer in the final wave |
| Mid Raid | The Duskbinder in the final wave |
| Big Raid | The Illusioner Captain in the final wave |
| King's Raid | The Beast Tamer, The Duskbinder and the Illusioner Captain at one third, two thirds and the end, rounded up |

The schedule uses the saved wave count, including the additional Bad Omen wave. With eight
waves the King's Raid captains arrive in waves 3, 6 and 8. This applies to commanded
attacking and defensive raids. Vanilla raids keep their existing captains. Each special
captain has a named boss bar for nearby tracking players. Retreat and removal clear it.

**The Beast Tamer** loads a crossbow and fires five burning arrows in a single spread,
from a ravager scaled to 118% or on foot. He uses the vanilla crossbow charge and holds
the loaded shot briefly before release. An older captain carrying a bow switches to his
Flame crossbow. Each of the five arrows can start fire on impact, under the same rules
as the raid fire-support arrows. The rider has 36 health,
the mount has 72, and one boss bar shows their combined remaining health. If the mount dies,
the rider can continue on foot. The warbeast retains its bite, short dash and close roar.
Its enhanced charge tracks a target for up to five seconds, launches enemies it hits and
stops at a solid obstruction. Its empowered roar sends a translucent pressure shell across
13 blocks in 14 ticks. A nearby player feels a camera shake. The shell refracts the scene
and catches a reflective highlight. Minimum particle settings and active Iris shader packs
use the cheaper highlight path. A textured smoke renderer takes its color from the surface.

The roar depresses the collision surface as well as the visible terrain. The center sinks
one block. From there the depth tapers toward the rim, reaching 0.035 block for the
empowered roar or 0.018 block for an ordinary roar. The book rider's roar reaches 10 blocks,
the warbeast's ordinary roar reaches five and its empowered roar reaches 13. After the last
ring lands, the ordinary depression holds for 120 ticks and the empowered one for 200 ticks
before the ground rises again over 12 ticks. A standing entity follows the returning
surface. Terrain returns to its original state. Settlement and building protection, mobGriefing, kinetic terrain settings and solid cover still apply.
The effect uses the floor already present, including existing support under sand and gravel.
Each surface block leans in a direction determined by the world seed and its position. Most
of the bowl tilts by 5–9 degrees. Tilt fades at the deepest center and the rim, keeping
the top above the support. Its height at the center of each block still matches the walkable
surface. Adjacent blocks keep their full footprints. Tracking clients receive each tilt
with the depth, and a client loading the chunk later reads the same pose from block data.

Both the Beast Tamer and the Arch-Illager's book-mounted ravager can dent exposed walls and roofs with a roar. The wave reaches each face in three dimensions. It pushes into the face it hits and tilts the block slightly. Opposing walls move in opposite directions, and a roof hit from below bows upward. Displacement is strongest close to the source and fades toward the rim. Walls, slabs and stair roofs keep their original collision shapes and recover on the same schedule as the ground. Hidden masonry, block inventories and protected RTS buildings stay in place. Right-clicking on the book mount uses the Beast Tamer's glass shockwave, local material dust, camera shake and layered bellow at the rider's existing ten-block range.

A side hit on a supported, one-block-high wall also pushes horizontally.

Both mounts also leave a temporary dent when a dash strikes a stone wall. The stone at the point of contact moves up to 0.49 blocks horizontally into the wall. Nearby stone on the same face moves less. The backing layer stays in place. Blocks return after the configured kinetic dent duration (eight seconds by default). Walls keep stopping the ravager during the visual effect.

Verification on 2026-12-07 covered both real roar entry points, opposite walls, a one-block parapet, roof stairs and upper slabs, protected masonry, inventory contents, collision, reload data and restoration. Both stone dash paths were tested for inward displacement, edge falloff and stun recovery. All 110 Fabric GameTests passed and the remapped JAR was checked. In separate Minecraft client runs the Beast Tamer pressed the front wall inward by up to 0.289 blocks and lifted the roof by up to 0.268. The mounted Arch-Illager reached 0.233 and 0.208 blocks respectively. All 172 building blocks in each run returned to their original states on both client and server. The two roar recordings are in `build/reports/captain-wards/ravager-roar-wall-and-roof.mp4`. A separate Beast Tamer dash against stone bricks pushed 18 face blocks inward, from 0.490 blocks at the center to 0.084 at the edge. All 45 wall blocks were verified in their original states after recovery on server and client. The recording is in `build/reports/captain-wards/ravager-dash-stone-wall.mp4`.

If a charging ridden ravager or the Beast Tamer's warbeast strikes a stone wall, the ravager
is stunned for 40 ticks. It lowers its head and cannot steer, jump, bite, charge or roar
until it recovers. Logs and planks still break where terrain damage is permitted. A roar
also staggers enemies, with a swaying posture and circling sparks. The book roar lasts
40 ticks and the warbeast's roar lasts 28. Allies in the roar receive Strength I and
Resistance I for six seconds. This includes the rider, eligible illagers and protected
players. The roar's colored dust lingers for 34–49 ticks.


**The Duskbinder** starts with 90 health and two guardian vexes. His gold-and-jade ward
follows his position, centered 0.9 block above his feet, with a radius of 14 blocks. He can
raise it after 20 ticks in combat. Once raised, it stays active even if he loses his target.
Using the ward event again leaves the same shield and crown in place. The totem, ricochets,
beam contacts and ally bonuses move with him. A ripple marks each entry or re-entry. Allies inside
receive Regeneration II and gain four armor points, 20% movement speed and two attack damage where the attribute
exists. Pillagers firing from the ward also gain 35% projectile damage. These benefits
apply to allied illagers, ravagers, protected book wearers and Pillager Plus players.
Leaving the sphere removes its bonuses. Overlapping wards do not stack them.

Eligible iron golems inside the ward freeze while black patches spread across their bodies.
Their vines turn blue and their eyes dark blue. A converted golem guards the captain for
up to 32 seconds. The captain can corrupt each golem once during the same encounter. His
eclipse inflicts Blindness and Darkness on eligible enemies. With the crown and ward intact, the giant fang bites for
12 damage, draws its victims inward and lowers their models and first-person view briefly.
The collision floor stays intact. Lodestone draws the aura, eclipse, corrupting bands and
fang effects. A depth-tested mesh draws the ward shell with rings at the points of entry.
Vanilla gold and green totem motes drift throughout the open space inside the sphere.
Emission is local, capped across overlapping wards and reduced at lower particle settings.
A totem sigil and a short increase in motes mark the transition into Phase II. The bite's
dust ring takes the color of the ground.
Ordinary evokers and their fangs retain their vanilla particles.

**Burrowing evocation fangs.** Breaking the Duskbinder's crown or shattering his ward
changes his next giant bite. An attack already emerging still finishes. Three giant sets
of vanilla Evoker jaws travel underground with the captain. A curved wake of local
block fragments traces their movement. They wait below ground when the area is quiet
and seek eligible enemies within 24 blocks, giving players priority. On an open floor
they prefer to emerge five blocks away from their victim and lunge toward it. A tighter
space allows a shorter lunge if the floor, wall or ceiling offers a clear path. Each set of jaws
can hunt a separate victim. They can breach an exposed floor, wall or ceiling. Loose
fragments and a low cracking sound warn of the breach. Seven square stone segments connect the burrow to the giant vanilla
jaws. Each segment has four flat faces and a raised collar textured with the side panels
from `minecraft:textures/entity/illager/evoker_fangs.png`. The middle undulates and
the final two segments stay aligned with the back of the jaw as it turns.

After 1.2 seconds, a successful bite closes around the lower third of the enemy on the
spot where the server confirmed the hit. The space between the teeth accounts for
the target's width. The jaws follow that point as the victim moves or sinks. A hit on
terrain that cannot support burial still plays the bite. Moving out of reach or taking
cover before the snap still avoids damage. The body shares the jaws' render pass,
adds no hitboxes and requires no updates for individual segments.

A hit deals 6 points of magic damage before defenses. Over suffocating terrain it
also drags the victim underground over 8 ticks, leaving Minecraft to deal in-wall
damage. The grab ends within 2 seconds. Digging away the enclosing block can break
it early. When the captain dies, retreats or unloads, the victim is released. The
spell leaves the actual blocks in place. Pillager Plus protection and the current
raid's hostility rules apply throughout the attack.

Eight GameTests cover both unlock conditions, valid surfaces, dodging, repeat attacks,
suffocation, release on caster removal and body geometry. Moving targets are checked
both inside and outside striking distance. The geometry checks cover the midpoint
between the teeth, their opening and the alignment of the two links behind the jaw
throughout closure on all six block faces. In the
[in-game recording](build/reports/captain-wards/duskbinder-blocky-bite.mp4), a husk
moves more than a block during each windup. The floor, wall and ceiling attacks each
produce a confirmed hit. The [wall bite still](build/reports/captain-wards/duskbinder-blocky-wall-hit.png)
shows where the teeth close around the moving enemy. The final run passed all 101 required
GameTests and the remapped JAR passed a ZIP integrity check. During earlier runs the
existing settlement cleanup and ward intruder tests each failed once. Both passed in
the final run. The player suffocation test now uses an isolated arena with the
captain's auxiliary vex AI disabled for that test only.

The Duskbinder's first lethal hit triggers **Phase II**. He revives on 64 of 112 health and
can have three guardian vexes. His active ward expands to a 16-block radius and continues to follow him. The golem takeover shortens from 36 to 24 ticks. His intact-crown giant bite
deals 16 damage and becomes available every 82 ticks instead of 112. Eclipse's cooldown
falls from 185 to 125 ticks. Phase II persists on save and reload. A second lethal hit
can kill him. Damage that bypasses invulnerability also bypasses this rescue.

The crown uses the vanilla Totem of Undying artwork and pixel silhouette, centered 1.25
blocks above the top of the sphere. Its front and back are one Minecraft model pixel apart.
Exposed edge faces give it a visible thin profile when seen from the side. It rotates
independently of the camera. The first direct melee or projectile hit opens fine luminous cracks. The second extends the cracks and
sends a stronger flash from the idol. The fine cracks themselves project sustained gold and
jade light using the same light fans as the shield, on both faces. Both stages preserve the Evoker's protection.
The third hit breaks the idol into pieces, releases a final burst of light and disables
this captain's crown for the remainder of the fight. Each projectile counts once. The
Evoker retains crown damage while moving, entering Phase II and reloading.
A broken crown leaves the sphere's other effects and the personal phase transition available.

A hostile player with Sorcery selected can put their beam (X and Z held; until 2026-12-08 a Stun Orb, Z) on the ward and
maintain it by aiming at its surface from within 48 blocks of contact. The Duskbinder
raises both arms and sends two gold-green beams up toward the shell. They use the
same continuous beam geometry, material and shader path as a Cataclysm Sorcery duel. One, two or three
incoming beams make ripples at their contact points. They cannot damage the ward.

Four distinct hostile players must maintain beams on the **same ward at the same time**
for 240 consecutive ticks (12 seconds). Thin, tapered fissures start after 1.5 seconds,
branch further after five seconds, and intensify again at 8.75 seconds. Each of the four
beam contacts has its own fracture pattern and dust cloud. Broad shafts of
light extend out from the growing fractures as the glass sounds and heartbeat build. Dropping below four interrupts the overload and clears its
progress. At detonation two lights appear at the Evoker’s raised hands and merge in five ticks.
A single white-gold ball then expands for eight ticks, reaching beyond the old shield. It fades
out over the following 28 ticks. Hide Lightning Flashes suppresses the bright expansion and the
screen flash. Damage still occurs at detonation. The crater and its crooked rim
form together in that same server tick. An outward pressure front and successive gusts
roll colored dust over the ground. The ward overload uses the Beast Tamer's lit smoke
atlas, sampling the terrain around the crater. Its wind reaches 22.4 blocks in Phase I
and 25.6 in Phase II. It resists movement toward the explosion for 2.1 seconds and does
not add damage to the totem rescue. See `build/reports/captain-wards/duskbinder-overload-dust.mp4`. The glare fades with distance. Hide Lightning Flashes disables the bright wash. Nearby simultaneous blasts do not
stack that brightness. The typical terrain radius including the rim is 17 blocks in Phase I and 19 in Phase II. The crater respects
`mobGriefing`, protected RTS areas, block inventories and blast-resistant blocks.

An intact crown is consumed to save the Evoker and **every living occupant** from the
blast, including enemies. He enters Phase II if he has not already used it. If the
crown was destroyed before the explosion, the Evoker dies even in Phase I. The blast
also deals 8–18 points of damage before armor to enemies inside the ward. Nobody outside the sphere receives this damage. A shattered ward cannot
reopen during that fight, including after reloading the Evoker. A surviving captain
hunts with burrowing evocation fangs and can corrupt nearby golems without the ward. While up, the
shell reflects incoming projectiles. Ordinary shots also ricochet off the crown, including on
its breaking hit. They retain their owner, item and enchantments and leave at 80% of their
incoming speed at the reflected angle. If Enchancement is installed, its Brimstone beam
returns 180 degrees along the incoming line with native damage. A Stun Orb that starts
a valid clash still channels at the shell. Eligible enemies inside move
about 90% slower. At the shell, outgoing arrows (including spectral arrows) gain 35%
speed once per crossing. Other outgoing projectiles keep their speed. A ripple marks
both a deflection and a shot passing out. The exposed crown can still be hit.

At the phase transition, an intact totem grants a single magical rescue to living occupants
of the existing sphere, including enemies, neutral mobs and players. If he has not yet raised a ward,
he creates one and grants the rescue to its current occupants. A shattered ward stays broken. The casting Duskbinder
has already used his own rescue. Spectators and armor stands receive no charge.
Late entrants receive ordinary ward benefits but no retroactive charge.

Leaving the sphere preserves the gift while its source survives. Breaking the top totem,
killing the captain or dismissing him removes that source's gifts, including those held by
offline players and creatures in unloaded chunks. A world-saved ledger tracks the sources.
If another active Duskbinder also granted a rescue, that contribution remains available.
A lethal hit spends every contribution to that one rescue before either hand is checked
for a vanilla totem. Reloading the captain or re-entering the ward cannot repair a broken
totem. Old unsourced gifts from the earlier local version expire on migration.

Unloading the captain releases temporary bonuses and retires the physical crown. His saved
state records whether he raised the ward. When he loads again, an intact shield follows him
without needing a new target. It reapplies bonuses in range and restores one crown with its previous
damage, provided the crown survived. Death, raid dismissal and a completed overload still remove the shield. Further tests cover interruption, four-player overloads, and revocation of Phase II gifts held outside the sphere.

**The Illusioner Captain** has 64 health. He keeps his vanilla illusion spells and carries
no bow or crossbow in either hand. A floating defensive bow fires three real,
non-explosive magical arrows in a spread. Each arrow checks its own path and can deal five
direct damage. Vanilla hurt immunity applies. After firing, the bow curves back into the
moving captain's chest over 14 ticks and reforms above him over the next ten. His Starfall
Domain keeps its own eighteen-bow volley and greatbow finisher. A small floating ring near the
captain’s bow bears the same glyphs as the vanilla enchanting table. Starfall adds two
counter-rotating bands of inscriptions around the perimeter of the open domain, one above the
other. They expand with the domain and shrink during recall. Nearby observers can read the
lettering from either side. Ordinary Illusioners do not display the captain’s rings.
All three captains respect commanded raid stance and allied targets during their normal attacks.

**The Illusioner Captain’s last stand** lasts 24.4 seconds. A lethal hit makes him drop to
both knees. The starfield spreads to a radius of 40.5 blocks, one and a half times his
normal domain. Sixteen inscribed circles open around the field. At 3.2 seconds they begin
a barrage of 76 shots, one every two ticks. The rays deal one point of magic damage on
contact, stop at solid cover and hit enemies. The final column and its wind also spare allies and peaceful animals.
Creative and spectator players are exempt. With no targets, the circles fire into the ground.

During this last stand, the expanding ground sigil applies **Starfall Gravity** to unprotected survival
and adventure players and to enemy mobs, including hostile undead and uncorrupted iron golems.
It slows movement by 30% inside the runes, up to 40.5 blocks from the captain and within
12 blocks of his elevation. On solid ground the body sinks up to 0.16 block over nine ticks.
Small blue souls spiral inward and downward around the ankles. The first-person camera
follows the same motion. The hitbox and blocks stay in place, so movement and jumping
remain possible. After leaving, the body rises over six ticks. The visual pull pauses in
the air, in water and on mounts. Passive bystanders and friendly illagers are unaffected.
The ordinary Starfall Domain never applies this effect.

At 10.8 seconds he raises his arms. Eleven rings of enchanting-table script assemble above
him, reaching 112 blocks into the sky. A thin ray descends through the rings before the
full beam strikes at 17.2 seconds. The strike deals 80 points of magic damage before
defenses. Enemies still touching the beam, including later arrivals, take 40 more every
half second while the beam is present at their position. Its initial width is 54 blocks,
the full width of the normal Open Domain. The outer glow and the gaps deal no damage.
The wind front reaches 40.5 blocks in 1.2 seconds. Gusts keep pushing outward every
quarter second for the duration of the 7.2-second beam. They oppose walking toward
the source and scale with knockback resistance. The caster, creative players and
spectators can watch without being pushed. The dust originates in a ring roughly
33–42 blocks from the axis, beyond the full beam and its glow. Each cloud stays
outside the column as it rises. For a camera outside the beam, foreground smoke
and wind ribbons fade wherever they would cover a visible beam segment. A viewer
inside the column can still see the dust ring outside. This affects the rendering
only. At impact each dust cloud shoots radially away from the beam before it slows
and disperses. In its first ten ticks an individual cloud travels about 17–25 blocks.
Subsequent gusts kick up fresh dust with the same outward motion.

Measured from impact, the 54-block-wide beam stays fully open for 2.1 seconds. It
then narrows smoothly to a 1.62-block diameter at 4.9 seconds. This thin line is
continuous for another 0.3 seconds. Only then does the first interruption open,
roughly 41 blocks above the ground. A second break opens at 5.75 seconds, roughly
74 blocks up. The three sections flicker individually and taper away. The laser is
gone at 7.2 seconds. Gaps and completely dark sections cause no beam damage.
The original 80 damage on impact and 40 per half-second of exposure are unchanged.
The beam hum follows the remaining light. The runic lenses and their inscriptions dim
smoothly from the top down. **Hide Lightning Flashes** also reduces the glare.
Eight ticks after the full beam strikes, the captain dies and the original attacker
receives the kill. The already-fired beam persists for 6.8 more seconds after
his death. Its remaining pieces can still damage a new arrival after the captain’s
entity is gone. The terrain survives. Chunk or world reloads preserve the remaining
attack, including its wind phase. Ordinary Illusioners still die normally. A seven-note flute and bass phrase follows
the Music slider. Beacon, amethyst, the impact and the passing wind follow Hostile Creatures.
The current client recording with in-game audio is
`build/reports/captain-wards/illusioner-last-stand-extended.mp4`. It includes all
167 consecutive game ticks from immediately before impact through the fading runes.
The stills `illusioner-extended-beam-intact.png` and
`illusioner-extended-beam-double-break.png` in the same folder show the thin
continuous shaft and the later gaps respectively.
The earlier clip `build/reports/captain-wards/illusioner-final-blast-wind.mp4` shows
the previous, shorter release from ground level and from above. In both takes, the
client continued drawing the beam after the server had removed the dead captain.
The client geometry regression can be run with
`python3 src/test/client/check_starfall_dust.py` from the repository root. It checks the dust launch speed and the outer ring, then verifies that clouds remain
visible outside the shaft and through fully dark sections. The release and Last Stand
GameTests passed, including damage inside lit sections and safe openings during the
flicker. The last full run passed 104 of 108 tests. Four intermittent failures were in
the settlement alarm, the standalone counter-clash, the moving ward and the ward
overload preview. The previous release had passed all 108. The remapped JAR was built
and its ZIP integrity checked independently.

The release GameTest samples the beam four times per tick. It checks the full initial
strike, progressive narrowing, the two distinct gaps, erosion at both ends and complete
extinction. It also checks that the rune brightness decreases continuously. All 93 required
Fabric GameTests passed. A Minecraft client recorded the full strike, the first gap, the
two gaps together and the shrinking pieces from a fixed camera near ground level.
In that earlier version, the captain survived until the animation ended. See
`build/reports/captain-wards/illusioner-fractured-beam.mp4` for the clip with game audio.

In a separate Minecraft test world, a survival player and a husk each sank 0.16 block.
The player's first-person camera followed to within 0.001 block. A nearby cow and allied
pillager stayed at their ordinary height. The client recorded blue soul sprites moving
down at both sets of feet. The earlier ankle-particle recording is at
`build/reports/captain-wards/illusioner-soul-sink.mp4`.

**Since 2026-12-08 a beam starts this, not a stun blast** (see "Into the build system" above). What follows was the
stun blast's; since "Make it beams only" (the same day) a stun blast never starts it, whatever `stunBlastsClash` is.
A Sorcery stun blast aimed at an exposed hostile captain draws a countershot from his
hand. Both stun projectiles fly toward each other. When they meet, they start the same
two-person beam clash used by Sorcery, including its beams, strike prompts, opening
sound and impact. The captain drives the meeting point toward the attacker over seven
seconds (140 ticks). The special counter-clash explosion also sends a 16-block dust front
and a short outward wind lasting 1.7 seconds. Ordinary Sorcery duels keep their original
effects. The pitch rises during the last two seconds and the final notes
come in at four-tick intervals. He wins even if the player lands every timed strike. Releasing early or running
out of energy gives him the win sooner. Other players cannot join this duel. An
interrupted encounter ends without a hit if the captain dies, retreats or leaves.
Walls, a nearer body, allied-player protection and the server's PvP setting apply.
Ordinary Illusioners and ordinary Sorcery duels retain their existing behaviour.
Three GameTests cover a genuine player throw with perfect return strikes, a normal
Illusioner and a walled-off captain, and cancellation when the captain is removed.
A live client received both beam states, played the clash audio, and cleared the clash
after impact. The server measured exactly 140 ticks before the finishing beam began.
Perfect strikes still left the test player at 110.17 of 160 health. The captain took no
damage. An equipped Illager book prevented the counter in a separate run.


Summon a standalone captain with one of these commands. All three also accept an
optional block position, including relative coordinates. The command requires permission
level 2 or the equipped Illager Character Book.

- `/illagerrts summon_beast_tamer` spawns the mounted Beast Tamer.
- `/illagerrts summon_duskbinder` spawns the evoker.
- `/illagerrts summon_illusioner` spawns the Illusioner Captain.

The existing `/illagerrts summon_captain <beast_tamer|duskbinder|illusioner>` forms
also work.

### Playing individual captain events (2026-12-07)

Use `/illagerrts captain_event <captain> <event>` on **Easy or higher**. The equipped Illager
Character Book or permission level 2 grants access. Enter just the captain name for the English
event list. Tab completes both the captain and the event.

| Captain | Event | What plays |
| --- | --- | --- |
| `beast_tamer` | `roar` | Expanding pressure shell, terrain depression, dust and enemy stun |
| | `ordinary_roar` | Short-range roar and stagger |
| | `dash` / `short_dash` | Five-second pursuit or short charge toward a target |
| | `stone_stun` | Stone-impact reaction and two seconds of stun |
| `duskbinder` | `ward` | Gold-green bubble, crown totem, particles and ripples when entities enter |
| | `corruption` | A nearby iron golem becomes corrupted. An empty arena gets a temporary golem |
| | `giant_fang` | Play the current fang attack against a target |
| | `burrowing_fangs` | Stage a broken crown and release the burrowing Evoker jaws against an eligible target or practice husk. The earlier `serpent_ambush` command remains available |
| | `phase_two` | The captain uses his extra life and grants the ward's revival effect |
| | `brimstone_reflect` | Fire a native Brimstone demonstration at the shield when Enchancement is installed |
| | `totem_hit` | Apply one hit and inspect the new crack stage |
| | `totem_break` | Replay the remaining hits with 0.6 seconds between them, ending in the 3D crown breaking apart |
| | `beam_clash` / `two_beams` / `three_beams` | One, two or three practice casters create ripples. The Evoker answers with two upward beams |
| | `shield_overload` | Four practice casters sustain the 12-second overload. The current crown decides the outcome |
| | `overload_with_totem` / `overload_without_totem` | Run the full four-beam explosion with an intact or broken crown. The command can stage a fresh captain if the previous one is spent |
| | `projectile_block` / `slow_intruder` | Test an incoming arrow or watch a hostile practice mob enter the ward and slow down |
| `illusioner` | `domain` | Full Starfall attack from the opening charge through the volley, fissures, greatbow and recall |
| | `ward_bow` | Floating guard bow fires three arrows |
| | `last_stand` | Trigger the fatal kneeling ritual, rapid laser barrage and final sky beam. The captain dies during the beam |
| | `volley` / `fissure` / `finisher` | Play the bow volley, the ground fissure and beam, or the charged greatbow separately |
| | `beam_clash` | A temporary practice caster charges a beam at him; he readies his, answers it and wins the seven-second duel (2026-12-08; two Stun Orbs met before) |

The command reuses the nearest available standalone captain of the chosen kind within
32 blocks. Otherwise it spawns one on open ground nearby. Active raids, Royal Guards and
another player's event captains are skipped. These are real attacks that can damage nearby
entities and affect terrain. Offensive spells can use a temporary practice target on an
empty field. Neither clash demonstration needs Sorcery equipped on the watching player.

Use `/illagerrts captain_event clear` within 64 blocks to remove your command-created
captains, mounts and practice actors. Temporary targets also expire on their own within about 35 seconds.
A spent revival, broken totem or shattered ward stays spent on that Duskbinder. Clear the
event captain and run the command again for a fresh one. A manually summoned captain stays
when you clear, so move outside his 32-block range to stage a fresh fight.

The earlier 2026-12-07 ward build passed all 89 then-required Fabric GameTests. An earlier full run
missed the walking-distance threshold in the unrelated builder break test. The complete rerun
passed without changes to the builder. Dedicated-server tests check moving protection, crown
damage, repeated ward commands and actual chunk reload. In an isolated client, 262 sampled
frames during a walk and teleport kept the shield centered on the interpolated captain.
See `duskbinder-mobile-ward.mp4` and `duskbinder-hand-sphere.mp4` under
`build/reports/captain-wards` for the moving shield and the hand-light overload. The same
folder contains `illusioner-captain-inscriptions.png` and `illusioner-domain-inscriptions.png`
from a separate live Starfall cast. The command tests exercise
the real dispatcher, the protected and exposed crown, the incoming arrow and the moving
intruder, and count the individual projectiles from the Illusioner's spell. A four-player
Sorcery test verifies the 30, 100, 175 and 240 tick thresholds and resets progress when a
participant leaves. The terrain test checks the crater core, distant terrain and displaced rim in the instant of detonation. The remapped JAR passed
its ZIP integrity and class-presence checks. In a separate live client, four practice beams
started at tick 168. Fracture cues arrived at ticks 198, 268 and 343, and the crowned shield
burst at tick 408. The two native hand beams, thin seams, outward light fans and sustained
burst are visible in the frame captures under `build/reports/captain-wards`. The short
`duskbinder-shield-overload.mp4` shows the late fracture, burst and aftermath with game audio. A second live capture,
`duskbinder-crown-three-hits.mp4`, shows the vanilla front, the one-pixel side and three
individual arrow rebounds. Each arrow retained its UUID and owner and left with 80% of
its incoming speed. The crown kept its gold/jade light shafts between hits and shattered
on the third. `duskbinder-overload-flash.mp4` shows the immediate terrain change and
white-gold glare. The reduced-flash comparison suppresses the bright pulse and preserves
the visible shockwave and debris.

The standard dev runtime has no Enchancement dependency. An additional disposable
Minecraft 1.20.1 server with Enchancement 1.20-26 passed its native beam integration test.
Real Brimstone shots returned from the crown and shell toward their respective shooters,
dealing damage, while a witness behind the shield remained unharmed. A nearer stone wall
stopped the shot before it could reflect. The XML report and measurements are saved under
`build/reports/captain-wards/brimstone-enchancement-1.20-26.*`.

### Illusioner Captain and Starfall Domain (2026-12-06)

Use `/illagerrts summon_captain` to spawn a standalone captain near the player, or
`/illagerrts summon_captain <x> <y> <z>` to place him explicitly. OP or the worn Illager
Character Book is required. Put an eligible target, such as a villager, in sight within 24
blocks to see the attack. The captain first charges for 1.8 seconds inside a rising seal. The
open domain then spreads across a 27-block radius. The End portal's sky and drifting stars
(since 2026-12-08; a midnight-blue starfield with violet nebulae before, still so under a shader pack) coat visible
floor and wall faces, including steps and doorways, cut exactly on the outer ring. Three circular rings trace the perimeter and eight rotating
seals mark its edge. Players and mobs can cross
freely. The terrain keeps its original blocks and collision. Blue vanilla soul particles
rise from exposed ground across the open domain, including the outer edge. Open space above
the surface is required. New souls stop when the greatbow releases. Distance, the particle
setting and a shared client budget limit the effect during simultaneous casts.

Eighteen floating recurve bows take different positions around the circle each cast. Each
charges for 1.6 seconds as crystals draw inward, its string bends and its arrow forms.
Up to six are charging together. The bows split their fire among visible enemies.
Each bow vanishes as its arrow leaves. A standalone or attacking captain can start
the cast against villagers, golems, hostile mobs and unprotected players. A defensive
captain waits for a threat, and a Royal Guard captain defends its summoner.
Both impact sizes spare allied illagers, the book wearer and Pillager Plus.

The captain's magical arrows leave a continuous tapered cobalt trail with a cyan core.
Nearby viewers can also see a fine silver-blue strand. Distant shots use fewer vertices.
Peak speeds are 1.50 blocks per tick for the defensive spread, 1.55 for the domain volley
and 2.05 for the finisher. These limits apply only to the captain's projectiles.

The small arrows cause explosion damage within 2.75 blocks. After the volley the captain
draws a gem-set greatbow for three seconds and marks the impact area. At release, 12.8
seconds into the cast at normal tick speed, the domain stops dealing damage. Its surface
contracts inward for 25 ticks while the greatbow and remaining light converge on the
captain. The client then releases the terrain meshes.
The arrow keeps flying and causes a six-block explosion on impact. Both blasts respect
solid cover and leave blocks intact. A flash of stars, a ring of wisps and falling sparks
mark the final blast. Particle counts scale with the player's particle settings.

Three blue fissures open in succession. Each jagged warning runs from edge to edge of the
domain on open ground, about 54 blocks. The crack widens for 1.2 seconds. Dark lips and
branching cyan seams show where it will open. A flash marks the eruption. A blue-violet
wall with a white-blue core and rising shards fills the same line for one second.
It is 1.92 blocks wide and reaches 8–10 blocks high on open ground. The warning is harmless.
The wall deals 10 indirect magic damage once per target per eruption, including between
sampled positions. Low ceilings cap the wall. Solid walls and gaps interrupt light and
damage locally, and both resume on exposed ground beyond. Allies and terrain are unharmed.
The warning uses pitched deepslate and amethyst sounds, followed by a phantom swoop.
Lower-pitched vanilla lightning and respawn-anchor sounds mark the eruption. Each listener
hears these cues from the nearest sampled point on the fissure.
A 512 × 512 texture supplies both moving layers with two texture samples per pixel. An active
Iris shader pack uses the same star map as a still texture. The client keeps up to four GPU
meshes for each domain and updates affected terrain after block or chunk changes. It releases
those meshes when the cast ends or the client leaves. Distant bows and circles use fewer
vertices, and simultaneous impacts and arrow trails share a particle budget.
A positional vanilla beacon hum rises in pitch during the draw, following the sorcery beam's
sound design. Each bow has its own pitched arrow and amethyst sounds. The timing of the magical volley
takes inspiration from [Radahn's Rain](https://eldenring.wiki.gg/wiki/Unique_Skill:_Radahn%27s_Rain).
The bows, fissures and sigils use procedural geometry over an original star map.

Equip the Arch-Illager Character Book, press **P**, open **Raids**, then **Royal Guards**.
Select one captain and confirm with **Summon Escort**. Six pillagers accompany the chosen
captain, with two fire crossbows, two standard crossbows and two iron axes. The Beast
Tamer also brings his mount. Summoning replaces that wearer’s previous squad, including
members that load later in a different dimension. The last choice is saved per summoner.
Escorts need no active raid, Seek horn, materials or population. The command accepts the
same three captain IDs under `/illagerrts summon_royal_guards`. With no ID it uses the
last chosen captain and defaults to the Illusioner on first use. The escort protects its
summoner and captain. Choose **Dismiss Royal Guards** to send your current escort away. Its surviving
guards, selected captain and any Beast Tamer mount leave combat and retreat before
despawning. Dismissal only affects your escort. A dismissed member in an unloaded
chunk leaves when it loads. You can summon another escort immediately and your last
captain selection is preserved. On open ground the guards leave after running at
least 16 blocks for at least 2.5 seconds. A blocked guard departs within nine seconds
of active ticking. Equipment and experience do not drop. In a separate client world,
the menu button sent all six guards, the Beast Tamer and his mount 17–26 blocks away.
All eight disappeared after 2.5 seconds. See
`build/reports/captain-wards/royal-guards-dismiss.mp4` for the menu and departure.
Guards engage visible enemies within 20 blocks of the summoner, including unprotected
players, villagers, unbound golems and hostile mobs. The escort does not count
towards raid progress.
The fire guards use real crossbows for
combat and choose enemies rather than looking for buildings to burn. Their arrows use the
same fire-placement rules as the raid specialists. Guards do not
count toward an active raid.

The previous captain build passed all 71 required Minecraft GameTests on Fabric 1.20.1.
That older build was recorded with its former single-hit crown and two-piece break. That recording predates the four-player threshold and shows the old single-caster fracture and falling facets. The recordings include
in-game audio. The crown and full ward have separate counters and separate break animations.
The tests also cover the original gift recipient logging out, a second ward still protecting
the same recipient, and unloading and reloading the caster, vexes and crown in their chunk.

The earlier captain build passed all 61 Minecraft GameTests, including all six standalone
command forms (three names, each tested with and without coordinates), wave scheduling
across a simulated reload, replacing a royal escort and restoring the center-first roar
depression. CLI GameTests use a fresh generated world per invocation so old forced
arena chunks cannot spill into a later run.
The glass and rendered smoke were also exercised at 2000 × 1240 with three simultaneous
roars and three Duskbinders. Two active samples averaged 4.59 and 4.85 ms per frame
(95th percentiles 6.69 and 7.55 ms) in the eight-chunk test scene without a shader pack.
These frame times were measured before the full terrain bowl, stationary ward, ambient particles and new arrow trails.
In a later 1.20.1 client test, the Beast Tamer displaced all 529 cells of a flat 13-block
disc. The center reached one full block, the rim reached 0.035 block, and all 529 original
surfaces returned with the support layer intact. A later client run at 2000 × 1240
received 529 tilted blocks, measured slopes in all four directions up to 8.999 degrees
and displayed the warbeast's stone-stun pose after its head met mossy stone bricks.
The coverage test also verified the same angles on a second cast and after loading
the initial chunk data. Screenshots are saved under `build/reports/captain-wards`
as `ravager-tilt.png` and `ravager-stone-stun.png`. In a separate client run, the defensive
bow fired three distinct arrows and all eighteen domain shots fired before the greatbow.
Four domain mesh buffers were released as the spell returned to the moving captain. A
particle audit saw blue souls in all four quadrants, including on Minimal, and no new souls
after the greatbow released.
The captain selection screen was opened in the Minecraft client. The menu GameTest
checks book authorization, all three choices, exclusive ownership, composition and no
raid or resource cost. The default escort and typed commands remain available.
In the recorded test, all three boss bars appeared at full health and fell after 14 damage.
The Beast Tamer's bar fell to 87.0% after hitting its mount, the Duskbinder's to 84.4%
and the Illusioner's to 78.1%. The same 296 sand and 130 gravel blocks stood on stone
before the roar and after the dash. The live recording includes the corrupted golem,
giant bite, floating ward, Starfall rings and the English captain menu.
The tests exercise Big Raid captain promotion, both summon commands, the eighteen-arrow volley
and its timing, finisher damage, terrain and doorway preservation, guard formation, following
and all three guard weapon types in combat.
In a live Minecraft 1.20.1 client, the warning and eruption both reached opposite edges of the
domain. The blue-white sheet, rising shards, bow volley, greatbow and final impact were captured
with in-game audio. Removing a wall block mid-cast refreshed its mesh. All four surface buffers
were released when the cast ended. The fissure GameTests cover both ends, the middle, grazing
hits between samples, exact damage and timing, allies, ceilings, wall and pit breaks, resumption
beyond cover, and a client snapshot round trip.

Before the captain roster and decorative ring updates, three Illusioners casting at once
on an Apple M1 Pro at 2000 × 1240 with full-width fissures
averaged 2.18 and 2.07 ms per frame on the second and third casts. The 95th percentiles were
4.44 and 4.28 ms. The same setup used the same camera and eight-chunk view distance without
recording or a shader pack. These are measurements of the test scene. External shader packs
were not tested.
The Illager RTS integration is based on revision `3832ddc` of `fabric+1.20.1_dev` in
`EpikParZival/cataclysm-1.20.1`. On 2026-12-07 all 110 Fabric GameTests passed, the
Starfall dust projection test passed, and the remapped mod JAR passed its archive check.
Recording paths under `build/reports/` refer to local verification artifacts.

### Raid commands, fire support and ravager impacts (2026-11-16)

Active IntelliJ checkout: `Downloads/cataclysm-1.20.1`, branch `fabric+1.20.1_dev`.
Pulled `origin` (`EpikParZival/cataclysm-1.20.1`) before editing; starting revision `916c301`.
Project workflow is recorded in `AGENTS.md`: pull first, work on dev, update this document.

The P-menu Raids tab now has **Attacking Raid**, **Defensive Raid** and
**Stop Raids / Retreat**. Army tiers and prices remain independent of the stance. The chosen
stance and each active raid's stance persist across reloads. Small screens paginate the army
tiers to keep the mode controls and retreat button accessible. The retreat action requires the
worn Illager book, stops all active commanded raids across dimensions, cancels their rewards
and further waves, and clears dangerous projectiles, vexes and TNT. Both the menu and
`/seekraid stop` now send surviving troops sprinting away. Each raider tries alternate paths
around obstacles and disappears individually after running away. The four-minute timeout
cleans up blocked or unloaded units. Retreat skips victory, celebration and animal collection.
The victory caravan still gathers and leaves together.

Commanded wave members now use distinct, collision-checked ground positions around their
spawn location. Normal uncommanded vanilla raids keep vanilla spawning. Defensive troops
hold position until attacked, share nearby allies' retaliation targets, and engage unprotected
players entering **12 blocks**. They otherwise ignore villagers and neutral mobs. Creative,
spectator, current Illager-book wearers and Pillager Plus allies remain protected. Their vexes
follow the same target rules. Defensive raids never spawn firestarters, bombers or fire support.

An attacking raid's first wave includes **three crossbow fire-support pillagers**, initially
behind the commander. Their dedicated ranged goal stays about **22–44 blocks** from the village
and backs off from enemies closer than 18 blocks. They load actual crossbows and fire staggered
salvos using trajectories that account for arrow drag and gravity. They prioritize exposed
flammable roofs and building surfaces near the village center, and choose enemies or villagers
when no suitable building target is available. Burning arrows place actual fire beside the
struck block where vanilla fire can survive, trying another exposed adjacent face if
needed. On these arrows the animated Minecraft fire texture covers only the arrowhead.
It rotates with the tip, leaving the shaft and fletching visible. The fletching sheds
gray smoke along the actual path. The wisps stay in the air as the arrow moves on,
then drift upward, widen and fade over 18–25 game ticks (0.9–1.25 seconds at 20 TPS).
The smoke uses the same lit atlas and rendering code as the Beast Tamer’s roar. Smoke density follows
the particle setting and has a shared per-client limit. Impact and extinguishing stop
new smoke. The fire on a lodged arrowhead lasts while the arrow remains on fire.
Only the Beast Tamer’s volley,
the attacking raid’s fire support and the two fire-crossbow Royal Guards use this effect.
Ignition respects mobGriefing, the world border, waterlogged impacts, protected buildings
and settlements. Fire spreads and consumes flammable blocks under the world's normal
fire rules. A defensive Beast Tamer may fire at an enemy but cannot set the terrain
alight. Ordinary pillager shots, player Flame arrows and celebration rockets keep their
existing behavior.

Firestarters now show a **torch**, wind up, swing their arm and throw a visible torch projectile
with a larger flame and smoke trail. Fire starts on an eligible impact rather than appearing
instantly beside the pillager. Bombers retain visible TNT placement and sword fallback. Rendering
uses vanilla projectiles, tracked item/charging states and particles. The existing effects
library is Lodestone 1.6.2.3f for Fabric 1.20.1, declared in `build.gradle` and supplied in
`libs/lodestone-1.20.1-1.6.2.3f-fabric.jar`. Existing Lodestone particle code can be found
in `CataclysmChargeVfx` and `ScorchedEarthChargeVfx`.

The RTS uses short cues, built from Minecraft's own sounds until 2026-12-08 and led since by the Illager's own
(see "Into the build system" above). Attack and defense orders
have distinct rhythms. Waves, retreat, guard summons and dismissals, settlement alarms
and victory each have a separate cue. Builders use work sounds and a completion bell.
Settlement work uses the sound of the assigned profession. Trade, placement and area
selection also have feedback. The Beast Tamer's charge and roar build on percussion,
the Duskbinder's ward uses sculk and tuned glass sounds at the beam contacts, and the
Illusioner's final laser has its own musical phrase. World cues play near the action;
repeated orders in the same location are limited to keep multiplayer battles audible.

The client recordings in `build/reports/captain-wards/` cover these events.

- `incendiary-arrowhead-smoke.mp4` compares a marked pillager arrow (upper) with
  an ordinary burning arrow (lower). The ordinary arrow kept its vanilla appearance
  throughout 36 comparison frames. After extinguishing the marked arrow, the last
  remaining gray wisp dispersed 23 ticks later.
- `raid-captain-sound-preview.mp4` combines all three captains and their in-game audio.
- `beast-tamer-roar-and-volley.mp4` captures the crossbow loading, five arrows firing
  together and three fires starting at a wooden wall. The smoke remains visible after impact.

**Verification on Fabric 1.20.1.** All 107 required GameTests passed and the remapped
mod JAR passed an integrity check. The tests cover the five-shot crossbow, firework
ammunition, ordinary crossbows, mobGriefing, protected settlements and schematics.

**2026-12-06 verification:** all 47 Minecraft GameTests passed and `remapJar` succeeded.
The tests cover sprinting before despawn, stopping through the current book wearer, cleanup of
reloaded hazards, and an actual crossbow volley igniting a roof with a villager in range.
Verified on the GameTest server; the effects were not reviewed in a live client window.

Completed buildings replenish one garrison member per **30 seconds**, up to **4/6/8** for
Camp/Outpost/Big Outpost. Garrison identities and cooldowns persist, including unloaded members,
to prevent duplicate troops. Losing the last original template block permanently marks the
building destroyed and stops its garrison and buffs. Partially damaged buildings remain active.
Temporarily crooked original blocks still count as intact; unloaded regions are not declared
destroyed simply because they cannot be inspected.

Ravager charges now reuse **CrookedBlock/CrookedBlockRenderer** for short ground dents and wall
impact deformation. Logs/planks remain breakable; solid stone still stops the charge. A struck
player/mob pushed against a nearby wall can receive the existing **Held** control for **40 ticks**,
with the same jump escape and movement rules as combat parries. Book/Pillager Plus and PvP
protection apply to player impacts. Terrain dents respect mobGriefing and RTS-protected regions.
The roar now applies **Ravager Stun** for **40 ticks**, reducing movement speed by **75%** instead
of applying vanilla Slowness. A client-side expanding pale pressure ring reaches the existing
10-block radius; stunned targets have a moving dazed halo. The existing animation packet carries
the ring size, avoiding per-particle network packets; charge windup has a smaller cosmetic ring.
Damage and knockback from the commanded roar still occur once.

Idle builders now defer eating when standing in a stair lane needed by an assigned colleague,
so their bread break cannot occupy the narrow route to upper floors.

Client visuals have not yet been manually inspected in a rendered Minecraft session. Headless
GameTests check game behavior, projectiles, persistence and movement, not artistic quality.

### Village victory and departure

A Seek raid still starts the village campaign, near villagers with occupied village points
of interest. **Who kills the villagers and golems no longer matters**: players, other mobs,
raid mobs, TNT, fire and environmental deaths all count. The default survey radius is 64
blocks. Keep the whole village area loaded; after five seconds with no living villagers or
iron golems in that area, the kingdom receives 150 materials and current book wearers see
VICTORY. Previously rewarded village areas cannot be farmed again. Old causal-failure flags
no longer block the victory check. Dead-victim attribution is retained only for bookkeeping.

Victory invalidates further raid waves and moves survivors into a persisted, peaceful
procession (`RaidAftermath`). Some crossbow pillagers load real offhand rockets using the
vanilla crossbow charging animation and ammunition loading, then aim upward and fire through
`CrossbowItem.shootAll`. The shot consumes the loaded projectile and damages the crossbow.
A narrowly scoped victory mixin supplies the upward aim without requiring a living target.
Rockets use dark gray, muted red and pale gray. Up to three ominous banners are placed on clear ground near the
village center, without replacing blocks or touching protected RTS structures. All surviving raiders can collect animals, including horses, cats, pigs, sheep, cows,
babies and tamed animals. Existing leads and animals currently being ridden are left alone.
Animals are assigned among carriers, which can lead several animals. A caravan-only follow goal
prevents tamed cats with an offline owner from repeatedly sitting down. Carriers wait for their
animals and reattach lost leads; player-held leads remain protected. The procession first
collects them, then all troops and livestock must rally near the village center before a shared
departure begins. Troops wait for laggards and use the same exit, rather than dispersing in random
directions. Carriers disappear together with attached livestock beyond the village radius plus
24 blocks. A four-minute cleanup bounds blocked processions;
progress and participants survive reloads. A player taking a lead keeps that animal.
Summoned vexes and remaining tagged raid TNT are cleared at victory.

### Defense areas and faction rules (2026-12-14)

With the Arch-Illager book equipped, open **P → Settlements → Defense Area**.
Left-click two opposite ground corners to confirm the rectangle. Right-click cancels.
The server checks book access, world bounds and the same size, height and reach limits
as a settlement. Up to eight defense areas can coexist with eight civilian settlements.
Overlapping defense areas merge, retaining the exact footprints and existing sentry posts.
A defense area can cover a settlement without adding population or triggering growth.
**Remove** retires the selected area's sentries, including those loaded later.

On suitable ground, the first sentry arrives at the next settlement tick. Others arrive
at five-second intervals. Each area supports two sentries plus one per 128 blocks, up to
eight. Pillagers use crossbows and Illusioners use bows. Sentries watch for visible enemies
within 12 blocks and return fire at a recent attacker up to 24 blocks away. They fire from
their posts, return there after displacement and need no bell. The saved posts count toward
the cap while chunks are unloaded. Civilian settlements still use their bell and militia.

The equipped Arch-Illager, Pillager Plus members, raiders, illagers, vexes and bound golems
are allies. RTS attacks can engage other survival or adventure players, villagers, unbound
golems and hostile mobs. Peaceful animals and pets are spared. Target checks also run at
impact for arrows and special attacks. Existing raid orders and protected terrain still apply.
Fire already burning in the world can damage creatures through ordinary Minecraft hazards.

Restored the disabled vanilla raid cleanup used by the operator's **/seekraid stop**.
Updated combat tests to use enemy targets, the victory cue test to check the current
fanfare and the four-player ward test to use the current held beam input.
All 112 Fabric GameTests passed, including live sentry fire, no pursuit, hostile distance,
allied damage protection, overlapping selections, saved posts and independent removal.
**remapJar** succeeded and the archive passed its integrity check. The menu was compiled
but has not been exercised manually in a graphical client for this change.

### Settlement life

The Settlements tab's **Via Selected Area** button starts the existing two-corner selection
flow. Residents may roam up to 24 blocks beyond the exact footprint before returning; fleeing
and pursuing residents stay near the settlement as well.

Normal resident rolls are **10% iron-sword pillager guards, 10% evokers, 30% vindicators,
50% crossbow pillagers**. A spawn cycle has an additional 1-in-200 chance of a bonus vanilla
illusioner if the population cap has room. No settlement resident can join a vanilla raid,
and settlements never receive firestarter or TNT specialist tags.

Residents must acquire a **job before trading**. A resident reserves a free, reachable
vanilla workstation within 32 blocks and settlement roaming bounds, then physically walks
to it before receiving a profession. Vanilla POI tickets prevent sharing an occupied job site
with another resident or villager. All 13 vanilla workstation professions are supported:
Composter/Farmer, Fletching Table/Fletcher, Barrel/Fisherman, Loom/Shepherd,
Blast Furnace/Armorer, Smithing Table/Toolsmith, Grindstone/Weaponsmith, Smoker/Butcher,
Cauldron/Leatherworker, Lectern/Librarian, Cartography Table/Cartographer,
Brewing Stand/Cleric and Stonecutter/Mason. Offers are a small profession-specific selection;
full vanilla merchant level progression is not implemented.

Right-click an employed peaceful resident for the vanilla **Settlement <Profession>** screen.
Unemployed residents show an English job-site message instead. Profession, claimed workstation,
paid stock and experience persist. Stock can replenish after 12,000 ticks only when the resident
returns to its workstation. Before the first trade, removing the workstation removes the job
and offers; after trading, the profession is locked, but restocking still needs a matching site.
Death/discard releases the claim; ordinary chunk unload preserves it. Existing generic traders
must acquire a job. Damage/alarm or walking away closes the trade. Normal spawned pillagers
have no trading interaction. Farmer pillagers alone render the vanilla straw hat, controlled
by a synced profession ID. No synthetic leather helmet is equipped on new residents.
The client appearance still needs manual in-game inspection.

A threat first sends a resident (preferably a guard) to a reachable bell. **Nobody acquires an
attack target until the messenger physically reaches and rings it.** Half the citizens then
mobilize, using their own crossbows/axes/spells; the rest flee. Without a reachable bell,
residents flee instead of silently switching to combat. A missing messenger is reassigned.
The actual bell-rung state persists. Peace returns after the alarm expires.

The addons are restricted to tagged settlement residents and Seek/King's commanded raids.
`addSpecialists` explicitly rejects a vanilla raid, in addition to the existing commanded-raid
check on the wave hook. The victory procession does not affect unrelated pillagers.

Commanded raid target search and follow range extend to 96 blocks (previous search: 32).
A dedicated advance goal brings distant raiders, including evokers, into combat range before
their native weapon/spell AI takes over. Commanded targeting outranks revenge, preserving
player priority and Pillager Plus/settlement protection. Normal uncommanded raids retain their
vanilla target search. Solid barriers may still prevent navigation or ranged line of sight.

Builders now prefer pause destinations on their current floor before considering lower
floors. This avoids needlessly abandoning upstairs work between assignments.

### Local build and verification

The upstream upgrade needs a **Java 21 Gradle daemon** (Loom 1.17.21, Gradle 9.5.1);
Minecraft and compiled classes still use **Java 17**. Essential and the local Porting Lib /
Kanos Config runtime dependencies are retained. Game tests are a separate source set and
must not ship in the release JAR.

Use `./gradlew runGameTest remapJar --console=plain` with Java 21. Avoid `clean` and `build`
for local verification: existing deployment finalizers target another installation.
Tests use an isolated `run/gametest` world; never stop a user's running game.

Integration and portable-book behaviour verified: the previous baseline had **39 Minecraft GameTests passed** with the upgraded dependencies;
`remapJar` succeeded and the release JAR includes RTS and the new upstream systems, without
test/dev-run classes. Client animation appearance still needs manual visual verification;
compilation and server-side GameTests do not check it. A separate development client also
initialized rendering and connected Essential as Rafiu9; no in-world visual check was made.

The first run in the original project directory timed out in the walking/climbing fixture
at 29/37 blocks. Failure messages now record worker positions, held items and assignments.
The subsequent full run passed all 30 tests; treat the earlier timeout as an intermittent
pathfinding/test-timing issue to investigate if it recurs, not as a proven fixed defect.
Previous verification log: `/tmp/cataclysm-jobs-tests.log`.
**2026-11-16 verification:** all **47 required Minecraft GameTests passed**, and `remapJar`
completed successfully in the new IntelliJ checkout. Final log:
`/tmp/cataclysm-raid-upgrade-verified.log`; report: `build/reports/gametest.xml`.
The eight new tests cover defensive rules/persistence, separate spawn positions, physical
retreat, garrison replacement/destruction, real fire-arrow impacts/protected areas, collection
of all five animal types (including tamed horses/cats) and group muster/departure, kinetic
wall pins/custom stun movement, and ranged crossbow loading plus multiple arcing volleys.
Existing roar tests now require Ravager Stun rather than Slowness, and arson tests require a
real thrown torch and collision ignition. A narrow-stair builder fixture failed intermittently
during integration; idle workers now defer eating in a colleague's stair route. Both the
walking/climbing fixture and full vanilla outpost passed the final run; this is not a claim
that every possible schematic or terrain layout is pathfindable. Visual quality still needs
manual client inspection. The source changes target `fabric+1.20.1_dev` in
`EpikParZival/cataclysm-1.20.1`. The verification JAR was built locally.
The new job test checks walking before employment, exclusive workstation claims, loss of
untraded jobs, profession locking, real worksite restocking and NBT persistence. The combat
test verifies pillager, vindicator, evoker and illusioner target acquisition, movement and
actual attacks on iron golems starting 48 blocks away. Victory tests now observe charging,
loaded firework ammunition and a real shot before testing the departing caravan. Four settlement tests
verify the roster and vanilla isolation, actual merchant payment/stock persistence, physical
bell-before-combat ordering, and fireworks/banners/leashing/walking/despawn. The three new
book tests cover item-based permissions, real survival unequip, old-book migration,
no forced re-equipping/duplicate issuance after NBT reload, command handoff, and preserving
the book during an explicit character switch.


## Scott — the Grand Vampire

`ScottCharacter` is in `character/type/`, everything else in the vampire's domain (`character/build/domain/vampire`; the Photoderm Capsules in `item/`). Everything is gated on Scott's **character**, like every other
character — he is a vampire by definition — and each part has its own switch in `powers.json`. The parts
that change Bewitchment's vampirism also need Bewitchment's vampirism, since that is what they change.

`ScottCharacter.isScott` is **not** the spell-book check every other character uses: the undead aura is
asked from `canTarget`, which every hostile mob calls many times a tick, and the book check walks the open
screen's slots and the trinket inventory. The ability tick already proves the book is on every tick, so
`isScott` is "his abilities ticked last tick" — a map read.

### Nyctophilia

Hidden Strength I, Resistance I and Speed I at night; hidden Slowness I and Weakness II by day; nothing in
a dimension without a day of its own (Nether, End). **The clock decides, not the sky** — night is 13000 to
23000, so a storm at noon is day and a cave at midnight is night. Only effects that are ours (hidden, our
amplifier) are ever removed, and an effect already stronger than ours is left alone rather than re-applied
under it every tick. The change of phase is announced on the action bar.

### Undead Aura

Every `MobEntity` whose group is `UNDEAD` — zombies of every kind, skeletons, strays, wither skeletons,
phantoms, drowned, zombified piglins, zoglins, the Wither, anything a mod adds to the group. **Players are
never counted**: Bewitchment reports its vampires as undead too.

- **Hurting one provokes only that one**, for 30 s after the last blow either side landed. Its friends do
  not join in — the opposite of piglins.
- `canTarget` says no to an unprovoked mob (`LivingEntityUndeadAuraTargetMixin`) — that is what every target
  goal, brain sensor and "keep chasing" check asks, the same root fix as Ace's aura. It is not enough on its
  own: **group revenge, zombie reinforcements and a zombified piglin's horde all hand the target over through
  `setTarget`**, and the attack goals that follow never ask `canTarget` again. `MobEntityUndeadAuraSetTargetMixin`
  refuses Scott there, by cancelling rather than nulling, so a helper busy with someone else stays on them.
- Backstop: every 10 ticks any undead still locked on to him lets go, and a melee blow from an undead he
  never provoked is cancelled. Stray arrows and Wither skulls aimed at someone else can still hit him.

### Threshold Curse

**What a threshold is.** A door or trapdoor **with an owner**: whoever placed it (`BlockItemThresholdMixin`
on `BlockItem.place` — Fabric has no block-placed event on this version) or claimed it with
`/threshold claim`. Stored per world in `ThresholdState` (a vanilla `PersistentState`, `cataclysm_thresholds`,
so it saves with every autosave), keyed by the door's lower half, with a per-chunk index. **Unowned
thresholds bar nobody** — villages, ruins, and every door built before this build, which is why old houses
need one door claimed. Records are dropped when the door is broken, and lazily whenever a look finds the
block is no longer a threshold (explosions and pistons leave no event).

**Whose home it is** (`welcomes`). A home lets Scott in when an owner of one of its thresholds has invited
him, or when **the only owned thresholds in it are his own**. Until 2026-09-21 any threshold of his made the
home his, which was **a way into any house**: hang one door of your own on a stranger's wall and the walls,
the roof and the door all stop mattering. It happened by accident first — the two accounts testing had each
placed a door of the same house, one of them Scott's, and that house quietly stopped barring him, which read
in play as "the curse is broken". An invitation still opens a home however many other people own doors of
it, because an owner saying yes is the entire point of the thing.

**What it bars.** Scott cannot open a barred threshold, cannot stand in it **while it is open**, cannot be
anywhere inside the home behind it, cannot break its blocks and cannot build inside it. Nothing he shoots or
throws gets in: an arrow or trident is turned back once and drops outside (one that comes straight back —
dropped into a yard from above — fizzles, or it would bounce on the boundary for ever), a hurled weapon is
recalled, anything else fizzles. If he is inside all the same — an ender pearl, logging in, an invitation
revoked while visiting — he is put back where he last stood outside; failing that, at the spot just outside
the door the scan found; failing that, the nearest column outside every barred home.

**Solid, on both sides** (`ThresholdBarriers`). The first build did all of this on the server alone, and the
client predicted first: the door swung open and shut, the broken wall block vanished and popped back, and a
drop into a courtyard ended in a snap back up through the air. Now the server sends Scott's client the homes
that bar him (`cataclysm:threshold_barriers`, only when the set changes, an empty list when he stops being
Scott — a character switch is caught by a sweep, since his tick stops running), and both sides use them:
each footprint column is a **solid box up to where the forbidden space ends**, each open threshold a solid
doorway (`EntityThresholdBarrierMixin`), so he stops at the door and **stands on the air over a courtyard**;
his client does not swing a barred door (the use callback answers `SUCCESS`, which Fabric turns into "send it,
do nothing locally", so the server still slams it and knocks), does not start breaking a protected block, and
does not predict a block placed inside. A box he already overlaps is left out, so someone inside can still
move — the server puts him out.

**Where the forbidden space ends** is not the top of the building. Each column keeps two heights: its top,
for "do not break", and its **barrier** — the bottom of the roof block under a roof, the walls' height over an
open yard — for "inside" and for the solid box. The first build used the top for both, which would have
counted standing on a roof of stairs or slabs (feet inside the roof block's cell) as being in the house.

**What lets him in.** Any threshold of the home being his own, or its owner having invited him. An
invitation is **to one door** (`ThresholdInvitations`, server-wide in the overworld's data): saying "come
in" at the front door opens that threshold, and so the home behind it, and nothing else that player owns.
Any invited threshold opens the whole home it belongs to, so a house with two doors is opened by either.
Breaking a door forgets the invitations to it. It was per *person* until 2026-09-21 — one "come in" opened
everything they owned, for ever, which is not what anyone means by answering the door. Saves from before
then are read as "every door of theirs", so nobody is shut out by the change.

**Asking and answering are a conversation**, so both have to be in it. An owner **too far off to hear the
knock is not home**: Scott is told so, and they are told nothing at all — a knock sent across the world could
only have been answered with the command anyway, and a chat line from a stranger at a door you cannot see is
noise. An answer, said or typed, counts only for a guest **within earshot** (Voice Chat's own distance, 48
blocks by default), and it opens **the door that guest is standing nearest**, which is the one they knocked
at unless they have moved. Two people at two different doors cannot answer each other by accident. The
command is aimed by hand and keeps no such rule: `/threshold invite <player>` opens the door of their knock,
or the one the host is looking at.

**No em dashes in anything a player reads, nor in the log** (2026-09-21, by request). Messages and log lines
use full stops, colons and commas instead. Javadoc and this document still use them.

**Suggestions must filter themselves.** A `.suggests` that calls `builder.suggest(name)` for every candidate
offers all of them however much has been typed — `/character Parzi` still listed Ace, Axel, Crow and the
rest, and `/threshold invite` did the same. `CommandSource.suggestMatching(names, builder)` keeps only what
starts with `builder.getRemaining()`, case-insensitively, which is what vanilla's own name arguments use.

**Finding the home** (`DwellingScanner`). From each side of the threshold it walks the way a player would —
along the ground, a step up of one, drops of up to three, up and down ladders, vines and water — and doors,
walls, fences and glass stop it. A walk that runs out of room (4096 places or 40 blocks) is **outside**; one
that stops by itself is **inside**. **Each side is settled by the walk that starts there**, never by where
another walk has already been — see *The walk that wandered in* below. Then it goes on through the other doors it met inside that are unowned or
the same owner's, adding every further room that is also shut in — so one claimed front door covers the rooms
behind the interior doors, while a back door, whose far side is outside, stays a door to knock at.
The walked places become **columns**, holes filled; each column reaches up to its roof but never less than
the walls around the whole footprint (the lower quarter of the wall heights, so one tower does not lift the
yard and a gate does not sink it). **That is the open-roof castle**: its yard is inside up to the
battlements, so landing in it from above is entering. Standing on a roof is outside.

Choices, each deliberate: a walk-through gap anywhere means *not a home* — only the doors bar; a drop over
three blocks is a wall, so a railing-less balcony does not open a tower; water is swum, so a moat never makes
the outside look enclosed; lava is a wall; **an unloaded chunk counts as outside**, so doubt lets Scott pass
rather than trapping him; **an enclosed yard in front of the door is part of the home** (a fenced garden with
a shut gate, a walled compound) — he knocks at its gate. A shared walled courtyard with a shut gate would
count as part of every home opening onto it. A lone trapdoor with nothing enclosed behind it cannot be
opened by him but does not bar its cell — it is a shutter or a table far more often than a way in.

**Cost.** Only Scott is checked, only against owned thresholds within 48 blocks. At most **one scan per tick
server-wide**, each kept a minute and filed under every same-owner door of the home it found, so a house is
scanned once, not once per door; a stale home is used while a rescan waits. A block built or broken by any
player forgets the homes it could have changed — one whose bounds it is in, or one with nothing enclosed yet
near its door — so building shows at once rather than a minute later. Measured on the gametest server: 3–6 ms
per scan once warm, most of it the walk that proves the outside is outside.

**Asking.** When turned away he gets **[Ask to come in]** (`/threshold ask`). Typing "can I come in" / "may I
come in" / "let me in" / "mag ik binnen(komen)" / "laat me binnen" near the door does the same. The owner
hears a knock at the door and gets **[Invite in] [Turn away]**; typing "come in" / "kom binnen" / "welkom" …
answers a pending request, and "go away" / "stay out" / "blijf buiten" … turns him away. Requests last two
minutes; asking has a 20 s cooldown per owner. All the phrases are in `ThresholdPhrases`.

**Asking out loud** (`ThresholdVoiceChatPlugin`, Simple Voice Chat's `voicechat` entrypoint, compiled
against the real `voicechat-api` 2.6.27). Voice Chat hands a plugin audio, not words, so understanding them
takes a recogniser: **Vosk**, offline, with a small model per language — **English and Dutch**. Those live in
**the speech pack**, a separate jar with no code (`cataclysm-speech-1.1.0.jar`, 102 MB, built by `speechJar`),
because Voice Chat sends everyone's audio through the server and so **only the server needs it** — no player
downloads 102 MB for it. `SpeechPack` finds the pack by mod id, unpacks the models once into
`cataclysm-speech/` in the game directory, and runs one worker thread. Without the pack, speaking at the door
is the knock, as before. **It understands Dutch; it never answers in it** — every message is English.

- **Who is listened to:** Scott within 8 blocks of a door that bars him, the owners he is waiting on, and an
  owner with a guest of theirs beside them (who can be sent out again). Nobody else's audio is even decoded.
  For them each 20 ms Opus packet is decoded (Voice Chat's decoder), filtered and cut to 16 kHz (`Decimator`)
  and fed to one recogniser **per language**; half a second with no packets, or Voice Chat's empty
  end-of-speech packet, ends an utterance.
- **What can be heard:** only `ThresholdPhrases`' phrases. Each language's recogniser is given its own list
  as a grammar plus `[unk]`, so it picks among them or hears nothing — it never transcribes anything else,
  and a small model is reliable that way. Everything heard is logged: `[Threshold] heard <player>: [Heard[…]]`.
- **What they do:** Scott's "Can I come in?" / "Mag ik binnenkomen?" / "Laat me binnen" knocks, and the
  owner's message quotes him. The owner's "come in" / "kom binnen" / "ja, kom binnen" invites him wherever
  the owner is; "go away" / "ga weg" / "blijf buiten" turns him away. With **nobody knocking**, a clear
  refusal — "get out", "ga eruit" — **withdraws an invitation** from a guest near enough to have heard it,
  which is `/threshold revoke` said out loud. **A bare "yes" / "ja" or "no" / "nee"** counts only within 30 s
  of the asking, within Voice Chat's voice distance of Scott, and only as the *whole* utterance.
- **Every language hears every voice, and they mishear each other** — English "no, go away" comes back from
  the Dutch model as "oke", which is a yes. So an utterance is weighed, not believed one language at a time
  (`ThresholdPhrases.weigh`): a **clear** phrase beats a bare yes or no whatever language either came in;
  both need a confidence (0.75 clear, **0.95** bare); and two answers of the same strength that contradict
  each other cancel out. Measured over two voices and twelve phrases: every genuine answer scored 1.00, while
  "I know, right?" came back as the Dutch "nooit" at 0.90 and as "eruit" — get out — at 0.47. That is why a
  bare word is held to 0.95, and why one-word phrases like a bare "eruit" were dropped from the lists.
- **Cost:** the models load when Scott first comes to a door (1–2 s each, on the worker, while he is still
  walking up) and unload together after 10 minutes with no one to listen to. One model in a bare test JVM was
  about 190 MB, so expect roughly twice that with both. On this machine 56 s of speech took 2.3 s through both.
- **Where it can run:** Vosk ships builds for Linux x64 and Windows x64 in the pack (macOS dropped). Anywhere
  else — or if the native library will not load — it logs one error and falls back to the knock.
- **Adding a language:** download its small model from alphacephei into `libs/`, add it to `speechModels` and
  `speechModelSha256` in `build.gradle`, and give `ThresholdPhrases` its phrases under the same language code.
  Nothing else knows how many languages there are.

**Spoken business stays out of chat** (2026-09-20). What is asked and answered aloud is said back **over the
hotbar** and nowhere else — `overBar` re-sends the line every half second so it does not fade after three —
and only what someone typed or asked for with a command is answered in chat, where the **[Invite in]**
buttons have to live anyway. While voice is understood, being turned away says "An unseen threshold holds you
back — say \"can I come in?\"" over the hotbar and drops the written offer altogether.

**Typed, the spoken words work too.** "get out" / "ga eruit" in chat is `/threshold revoke` without the
command: it sends out the guests near enough to be meant by it, and if none are near, everyone that player
has invited — typing it is deliberate in a way that saying it in a room is not.

**The walk that wandered in** (2026-09-21). A yard with steps up its wall on the outside can be walked
into — up the steps, over the wall, down the three-block drop — while from the inside that same three-block
wall is a wall. The scan used to skip a side that an earlier walk had already reached, so the walk from
outside wandered into the yard, the inside was written off as outside, and **the building stopped being a
home at all**: its walls could be broken, its open roof flown into, only the door still shut. That is the
"it's broken now" from the second play-test, and it was found by scanning the test world's own doors
headlessly — the building read as "nothing enclosed behind it", and its door's inner side was never walked.
Now every side is walked from, and the same house comes out as 89 columns, y 70 to 73. **Getting in and
getting out are not the same question.** The extra walk costs: warm, 2.3–2.9 ms for a real house, and 7.7 ms
for the worst case, a lone door in the open with three ways off it, against a budget of one scan per tick.

**`/threshold`**: `invite · revoke · refuse <player>`, `list`, `claim · unclaim · info` (the looked-at door;
`info` shows the owner, and to the owner or an operator the scanned home and how long the scan took), `ask`,
and `setowner <player>` for operators. Public buildings placed by an admin bar Scott like any home —
`/threshold unclaim` their doors.

**A player may be named by their character** — `/threshold revoke Scott` — and messages name people by
character too. Resolved as: an online player by that name, then the player who plays a character by that
name, then anyone the server has seen. **The character must come before the server's memory:** in the first
play-test `/threshold revoke Scott` went, through vanilla's profile lookup, to Mojang — which has a real
account called Scott — revoked a stranger, and answered "Scott was not invited in", leaving the real Scott
invited for another two minutes. That is what looked like "a minute where the curse did nothing"; the server
log showed no lag at all.

### Blood rework (with Bewitchment) — `GrandVampireBlood`

Asked for by Scott's player: *PvP cost blood to stay alive, which real vampires don't have*; agreed as
**blood is a boost that is gone when the blood is**. What Bewitchment 1.20-10 does, read out of the jar
(`BewitchmentCompat`'s javadoc has the detail):

| Bewitchment | For Scott now |
|---|---|
| Heals 1 point / 2 s only with blood, paid in hunger that is refilled from blood; `canFoodHeal` is false | **Free** healing, 1 point / 2 s, blood or not (`AllowVampireHeal` answers no to theirs) |
| **Death ward** (`BWDamageSources.handleVampireDamage`): a killing blow from anything not silver, vampire, werewolf, Smite or sun is shaved one point per blood until it no longer kills | **Off** (`BewitchmentBloodWardMixin`). Verified: 10 damage at 2 health cost a plain vampire 9 blood, Scott none |
| No blood: hunger drained every tick — starving | Hunger kept full; no starving |
| — | **With blood:** healing twice as fast, +2 attack damage, +10% speed; burns 1 blood / 30 s |
| Bat form drains hunger (so blood); ends at 0 blood | Bat form burns 1 blood / 2 s; still ends at 0 |

`scott.grand_vampire_blood` off gives him plain Bewitchment blood back. The ward mixin is `require = 0`
like the other compat mixins, and `BewitchmentMixinPlugin` checks after applying that the call really landed
and warns if not. Any Bewitchment method that has moved turns into a logged `LinkageError` and "not a
vampire", never a crashed tick.

### Photoderm Capsules

A plain Trinkets `TrinketItem` in `legs/belt` — the slot Artifacts' Cloud in a Bottle and Crystal Heart use —
answering Bewitchment's `AllowVampireBurn` with no while worn. Not an Artifacts class: extending one would
make Cataclysm fail to load without Artifacts. `data/trinkets/entities/cataclysm.json` gives players the belt
slot even without Artifacts. Anyone may wear them; only a vampire has a use for them; no recipe. They stop the
sun **setting him alight**, nothing more: ordinary fire still burns, and Nyctophilia's day weakness stays.

**The texture is 22×28 art centred on a transparent 32×32.** As drawn at 22×28 it cost twice over:
`item/generated` stretches any sprite to a square, so the capsules looked squashed; and a sprite whose sides
are not powers of two **lowers the mip level of the whole block/item atlas** — both clients logged
`Texture cataclysm:item/photoderm_capsules with size 22x28 limits mip level from 4 to 1`, i.e. every block in
the distance lost its mipmaps for one item. Pad any new odd-sized art the same way.

### Found and fixed on the way

**Ace was immune to every vampire player.** `PiglinAura.isPacifiedAlly` counted anything whose group is
`UNDEAD`, and Bewitchment reports vampire players as undead in human form too, so the aura's damage gate
cancelled every blow any vampire player struck at Ace. Players are now never a pacified ally.

---

## Sorcery: the casting slot (2026-10-18, user's request; played; reworked twice 2026-10-19)

`character/build/power/sorcery/`: `Sorcery` (the power, server: paying, the bolt in the hand and its throw, beam and
latch, duel, parry, bubble and its durability, networking, config), `EnergyBoltEntity`,
`client/SorceryClient` (what each caster is doing, the mouse buttons, arm poses, the server's events),
`client/SorceryVisuals` (everything drawn in the world, the bolt's empty renderer), `client/SorceryArmGlow`
(the casting arm's glow). On hotbar slot 1 (`PowerSlots.assign(BOOK_KEY, 0, …)`) for Parzival and Kjenta,
everything in their power colour (`PowerSlots.colourFor`). Planned with the user first; built while they
were away, with these answers: those two characters; the shield works with an item in hand but anything
that uses the click goes first; the beam duel is in.

| Input | Does (as of the eighth round, 2026-10-21; the twelfth's moves below the table) |
|---|---|
| hold X | a bolt **in the hand** (a small spinning cube at the fingertips, the arm crackling) while X is down; **thrown when X is let go**, with an arm swing everyone sees. Thrown with the view still it is slow (1.1 blocks a tick); thrown while swinging the view, faster (up to 3.6), harder (up to x1.75) and carrying what it hits along its flight. It **shrinks as it flies until it is gone**, doing less the further it went (down to 40%) |
| middle mouse or the wheel, holding a bolt | **charges it**: middle mouse while held, two seconds for the whole way, staying the size it got to when let go of; the wheel up or down an eighth a notch (either, since the fourteenth round) |
| Z held (or X and Z held together) | **the beam** (twentieth round, 2026-12-06; Z alone since 2026-12-12): Z held past a tap (`beamTapTicks`) brings a bolt up in the hand and charges it, as a bolt held with X is charged, or it comes at once as a long chain's finisher; 100 levels to start, drained while out; Z puts it out. Needs someone living along your look to come out on, and **stays locked on them** wherever you look; whoever it is on is **pinned** (no walking, no jumping, no knockback; a nudge back each hit). Goes out on **any kill**, the body up in the pillar, and when whom it was used on is gone or further than `beamRange`, 50 blocks (2026-12-07; 40 until 2026-12-08). Crossing another beam, reaching a clash or parried, it clashes. Since then, stun blasts no longer make or join a clash |
| Z (a tap) | a **stun blast**: no charge, three seconds between them, small and fired with a little spread; with the beam within reach (its levels, or creative) thrown when Z comes up, since Z held on is the beam (2026-12-12). What it hits is **paralysed** for 1.5 s: no walking, jumping or looking round, **held still where it was struck, in the air too** (2026-12-12; it slid on as if on ice before), **its limbs locked** as it was struck; 1 damage. **Caught flying it plummets** instead (2026-12-13: elytra, flight, flying mobs; see that round). No clash since 2026-12-06 |
| X or left-click, in a clash | **strikes** (left-click does nothing else there: no attack, no swing): circles come up round the crosshair, a ring closing on each; X as the ring meets it shoves the meeting point the way you look: perfect, good, just in time, missed (a miss jolts it back at you) |
| the view, in a clash | **heavy**: the mouse only pushes it, it glides and slows, the beam pulls it back towards the meeting point, and hauling it out away from the point gets harder the further out it is. **The tug**: each beam pushes the point on along its line as hard as it is straight; each aim drags it sideways (the shorter beam harder); out of line, the shorter beam bends more and gives way. So with the point on their side, haul your view out to one side (PULL AWAY); on yours, haul it back the other way into line (PULL BACK). Chevrons at the crosshair show which way |
| Z, in a clash | **lets go** (pressed again: Z held on from the blast that started it does nothing; not once five are in it): the other wins, and **their beam goes on into you** over 0.6 s, as hard as losing. Losing, it goes the last of the way in 4 ticks. **Unless it points off you** (2026-12-07, user's request): their beam goes on along its line, from their hand through where the beams met, and if that passes a block or more clear of your body (`letGoMissMargin`, in `sorcery.json`), it goes on past you and strikes whatever is behind: a block with a burst and nobody hurt, someone living as a clash lost (`strikesPast`, `EVENT_BEAM_STRUCK`). You are out of it unhurt. Not against an Illusioner captain, whose counter is his to win |
| right-click | the **parry, at once on the press**: 10 ticks in which an attack is cancelled (its ring jumps to where the hit struck) and a blast sent back as the parrier's. A **melee** hit parried locks you both in place for 1.5 s to **answer**, one press: **X** a blast (9, thrown far back), **Z** a stun blast (2, paralysed and thrown back as the chain's kickback throws, once the hit's pause is over, **sliding far over ground gone to ice**, 2026-12-13), or a plain hit (thrown back besides). No answer: both thrown apart |
| hold right-click | the parry turns into the **bubble** after 6 ticks (not for 3.5 s after the last was let go of): impenetrable, carrying whoever was inside (never a hostile mob or whoever you are fighting: they are thrown clear), keeping them safe from outside; those inside can still hit each other and the holder; a swing from outside that meets it, or a mob pressed up against it, strikes the bubble. The wheel resizes it (sparks out as it grows, sucked in as it shrinks). It breaks after 30 damage; **hold Z inside it to pour everything into it**: 20 a second for 3.5 experience a point (5.25 past whole), on past whole to twice as strong, nearly rooted, the view shaking; past whole drains back once Z is let go |
| jump, in the air | **a step on the air**, twice before landing, on any slot, for whoever has Sorcery: a step's lift, no boost; counts as a jump; a whole jump's lift (0.42), a square footprint of light under the foot; **costs 2 experience** (then hunger, then health), none while burnt out or with nothing to pay; taken before Cloud in a Bottle or Gale get the jump |
| X in the air, looking down | the **smash down** (at least 1.5 blocks up, 50 degrees down): a dive, spiking whatever it passes through, and a shockwave where it lands, wider and harder the further it fell (and after steps on the air), throwing everything up; no fall damage |
| hits (left-click) on the Sorcery slot | every **third in a row** is a **kickback**; **crouching**, a **launcher** (up into the air, to hang there); **after a step on the air**, a **kick** (the double-jump kick after one step, the triple-jump kick after two, which drives them down if you look down). All of it links **the chain** |
| let go of the bubble crouching | it **bursts** outward: everything round it hurt and thrown back, harder the stronger it was; it must mend after |
| Z holding a bolt (or Z within 4 ticks of a bolt, either way round) | **a firework**: the bolt and a stun blast on mirrored bows to where the bolt was going (24 blocks at most), meeting and going off there, hurting everything within 3 blocks (6 for a full bolt) but the thrower, 6 to 16 damage, nearer harder, thrown out; a link of the chain |
| a hit holding a bolt | **the bolt punch**: the bolt spent on whoever is hit, +5 damage (+14 full), thrown 1 to 2.6 along the punch; paid for and waited on as a thrown bolt |

**One power at a time:** nothing else casts while a bolt is held, the bubble is up, a parry is open, an
answer to one is owed or a clash is on, and nothing at all while paralysed. **A fizzle** (sparks at the hand, a hiss, a burnt-out
torch): a cast that cannot be paid for, or a bolt let go of by leaving the slot.

- **Experience is the mana** (2026-10-19, user's request: XP has no other use on their server, nobody
  enchants with Enchancement installed). Every cast is paid in experience points, so the vanilla XP bar
  is the mana bar and Sorcery's own energy bar is gone. With no experience, the rest is paid in
  **hunger**, as exhaustion (1 a point; 4 is a food or saturation point); with no food, in **health**,
  0.35 a point, never below half a heart: there the cast fails and the caster burns out for 1.5 s, and
  nothing casts until they have something to pay with. Fractions of a point are carried until they make
  a whole one. **Nothing comes back by itself**: experience is what killing and mining give. Won back: a
  landed bolt 1, a landed melee hit 0.5, times the combo (+0.15 per hit landed within 3 s of the last, up
  to x2); the beam builds the combo but wins nothing; a parry 4. (Level 5 is 55 points, level 10 is 160,
  level 30 is 1,395.) **Creative: free**, never burns out.
- **Costs and damage (defaults, in points):** bolt 3, 4 damage, up to 10 and 12 damage at full size with
  a 2.5-block burst at half damage; one every half second (vanilla's hurt time would eat a faster second
  hit); a bolt fades after 64 blocks however fast it goes. Beam 6 a second, 3 damage every 10 ticks, 30%
  slower; duel 9 a second each; bubble 4 a second (and 1 per projectile turned; nothing per damage, which
  its durability takes now), 40% slower; parry 1.
- **The throw** comes out hard: a large firework blast and the illusioner's cast, an explosion from
  size 0.4, the warden's sonic boom from 0.75, a sweep and a strong attack for a swing; on every client a
  ring of light thrown off where it left, a flash, bits sprayed after it, and for the thrower of a big or
  hard one a jolt of the view (`CataclysmScreenShakeClient`). **The swing** is measured on the server,
  from where the player looked at the end of each of the last three ticks (`Caster.looks`): the fastest
  turn among them, in degrees a tick, over `fullSwingDegreesPerTick` (25). The client's own measure is
  never asked for.
- **The beam comes out hard** too: a crack of trident thunder and a firework blast under the guardian's
  hum, a ring of light off the hand along the look, a spray of bits.
- **Input plumbing (all powers):** `CharacterPower` has `onPrimaryDown`, `onSecondaryUp`, `onUse`,
  `onMiddle` and `onScroll`; `PowerNetworking` buttons 2 to 9; `PowerKeybindHandler` sends X going down
  and Z coming up (a press and release inside one tick is released at once, and Sorcery takes a release
  without a press as a tap). Default no-ops, so Shapeshift, Chaos Morph and Scorched Earth are unchanged.
  Spell Engine still casts the slot's spell on X for the icon, and `PowerSpellCasting` still calls
  `onPrimary(player)`, which Sorcery leaves empty.
- **Mouse** (`MinecraftClientSorceryMixin`): right-click at the TAIL of `doItemUse`, which returns the
  moment an entity, a block or an item takes the click, so its end is reached only when nothing did;
  released when right-click is let go, the slot changes or a screen opens. `doItemPick` cancelled at HEAD
  only while a bolt is held on the Sorcery slot (middle mouse charges it then). The wheel:
  `MouseSorceryMixin`, a `@WrapWithCondition` on `scrollInHotbar` in `onMouseScroll`, kept from the hotbar
  while a bolt is held (where it does nothing) or the bubble is up (where it resizes it). Middle mouse is
  sent to the server, down and up, only while a bolt is held.
- **Damage types:** `cataclysm:sorcery` (bolts, stun blasts, a parry's answer) and `cataclysm:grand_sorcery`
  (losing a clash, or caught in one going off; the burning hurt sound), both tagged `c:is_magic` so gods
  take half, neither bypassing armour; bolts are `minecraft:is_projectile`. Death messages "blasted
  apart", "obliterated by … sorcery". `cataclysm:sorcery_beam` was removed in the sixth round: nothing
  had dealt it since the beam became the clash's alone (its file, its `c:is_magic` entry and the
  `minecraft:no_knockback` tag that only held it are gone).
  Paying with health is `setHealth`, not damage: no hurt time to swallow it, and it cannot kill.
- **Only attacks are parried or soaked:** something struck them (a mob, a player, a projectile), not a
  fall, fire, drowning or the void. The beam cannot be parried (it would refund forever); the bubble
  takes it.
- **The clash** (reworked 2026-10-19, user's request: "easier to manifest… from the side too", only when
  both fire at roughly the same time, connecting like lightning with a great light, a hard timing game,
  25 damage to lose, its own damage type). The server keeps each beam's segment each tick (about the
  hand to where it ends: its target's middle, the block, or its reaching tip, from `aim`). Two beams
  **formed within `duelWindowTicks` (30) of each other** whose segments come within `clashDistance`
  (1 block) lock where they meet (`closest`, the closest points of two segments), head on or from the
  side; fired further apart they simply cross. Locked (`Duel`, shared by the pair), neither hurts
  anything and both pay 9 a second. The meeting point lies along the line between their hands, as far
  as `clash` (0 at one hand, 1 at the other) has got, off it by the bend they met with, which
  straightens out as it is driven into either of them (`pointOf`); the server sends it every tick and
  both beams end there. It drifts slightly towards whoever has more left to pay with (`duelPush` 0.004,
  square roots of the reserves) and wobbles; **the strikes decide it**: green +0.1 towards the other,
  yellow +0.035, red 0.05 back, then 8 ticks before the next (14 after a red). The game is judged on the
  striker's own screen (`SorceryClient.clashHud`, on the frame X goes down, the marker crossing the bar
  in 18 ticks at first and 9 after six seconds; green is the middle tenth either way, yellow to 0.32) and
  sent as green, yellow or red (`BUTTON_STRIKE`, `onStrike`); the server only limits how often. A bar
  above it shows who is winning, in both colours, and a word rises for each strike (PERFECT, GOOD, MISS).
  Driven past 95% into someone: **25 damage as `cataclysm:grand_sorcery`**, armour taking its share (so
  without any it kills), thrown back, burnt out; the winner's beam goes on.
- **Seen by everyone:** `sorcery_state` (flags: charging, beam, bubble, parry, a bolt in the hand, Z held
  with no beam; colour, beam range and reach a tick, bubble radius, who the beam is locked with, how far
  the clash has got from this caster's side and where the beams meet, the bolt's size, what the beam is
  on, what the bubble can still take, and whether it forms as a sweep) to the caster and everyone
  tracking them, on change (every tick in a clash) and once a second while casting (for someone who
  starts watching mid-cast); `sorcery_event` (parried, bubble hit, shattered, burnt out, clash, the
  three strikes, clash lost, obliterated, impact), with two points (where, and where from: a lost clash
  breaks from the meeting point into the loser), to everyone within 96 blocks. A beam's end is worked out on each client: on
  whoever the server says it is on, otherwise from the caster's look, as the server aims it.
- **Arms** (`BipedEntityModelSorceryMixin`, at the end of `setAngles`): the casting arm along the look
  while a bolt is held, a beam is out or sputtering, both up in front while parrying or in the bubble.
  Players only; a player model copies its sleeves afterwards, so they follow. Thrown, the arm swings
  (`swingHand` from the server, to everyone and the thrower).
- **Icons:** `sorcery.png` (a radiant bolt), generated greyscale in Shapeshift's frame and tinted per
  character like the others. Since the sixth round every power is one container with only X on it; Z
  is the hidden second half (`sorcery_beam.png` and the `secondaryIcon` idea are gone).
- **Config:** `config/cataclysm/sorcery.json`, every number above, re-read while the game runs. Version
  4 (2 paid in experience, 3 gave the bubble durability and stopped its per-damage cost, 4 made the clash
  a game): an older file is replaced with the defaults rather than read.

### The visuals, in pixels (2026-10-19, user's requests)

Played: "really cool", but it needed more to it, and the bubble in particular looked uncanny, a smooth
sphere in a blocky world. Asked for: a 3D beam two pixels square with a transparent second layer, a
pulse running down it, plasma slithering off it, and reaching out rather than appearing, "gelatinous
lightning, but pretty thin"; the bolt a small cube by the same rules, with a trail like the hurled
weapon's in place of most of its particles; the bubble made pixelly; and on everything an overlay of
pixels flashing softly, "so it's more alive". Then ("looks phenomenal"): the bolt a bit too big, the beam
more like lightning, sticking to what it is on and crawling like a spider, branches near its end. Then
(with screenshots): players, some mobs, water and clouds not drawn behind the effects; a big hard
square of glow in first person; the bolt held on X and thrown on release, middle mouse only charging a
held one; the arm swinging and glowing as if it fed the cast; a BAM rather than a pew; the beam going
out rather than vanishing, and not forming at the sky; the mischief bubble sweeping front to back; the
parry only on a click; nicer fades; a breaking animation and 30 damage.

**Drawn last, writing no depth** (the fix for things vanishing behind it). Everything is drawn at
`WorldRenderEvents.LAST` through `LateWorldDraw` (scene depth put back under Fabulous, its own buffer
under a shader pack), on Sorcery's own layer: position and colour, lightning's blending (`SRC_ALPHA,
ONE`), **colour only**, culled; under a shader pack the eyes program with a white texture, like the
transformation's seam light. Every vertex goes through `put()`, one call that fills either format. It
used to be drawn with the entities on vanilla's lightning layer, which writes depth: a player's skin
(players draw on a translucent layer), water and clouds, all drawn after, found its depth and were not
drawn where they were behind it. The bolts are drawn here too; their entity renderer draws nothing. Known
limit, shared with the trail and the transformation's glow: translucent water writes depth, so an effect
seen through a water surface is hidden by it.

**Soft glows.** The glows were hard-edged translucent squares, which read as a big square in first
person (the screenshot). They are soft round fans now, bright in the middle and gone at the edge, and the
wide glow strips along the beam and the trail are soft-edged. What sits at your own first-person hand
(the bolt in it, the beam's start, the sputter, the parry ring) is drawn at 0.6 size.

All in `SorceryVisuals`. Every piece is built one way: a bright core, a translucent second layer a pixel
or two out, single pixels on that layer flashing on and off softly each in its own cycle (`sparkle`), a
soft glow round it, and bits of plasma coming off. Solid faces are wound to face out (`SimWinding` in the
scratchpad checked the cube, the bent tube and the bubble faces offline).

- **Beam:** a square tube 2 px across (the core, white-hot) inside one 4 px across (the layer). Bright
  pulses run down both from the hand, 0.8 blocks a tick; the layer's pixels ride a slower current, 0.3 a
  tick, flashing as they go. Its tip follows the aim 0.05 s late and the beam is a curve leaving the hand
  along the look, so swinging it bends it. **Lightning:** it zig-zags between kinks every 0.6 blocks, up
  to 0.13 either way, thrown anew every 2 ticks with its brightness flickering with them, pinned at both
  ends; slow waves besides. It **reaches out** as the server lets it hit; **on someone** (the server's
  latch) its end crawls over their body, a new spot every 4 ticks; **on a block** it holds where it
  touched and steps there once the aim has moved half a block (more further off). **Branches:** three
  small jagged forks from its last third, holding on to spots on the target's body, or to the surfaces
  round where it touches, or in the air two short forks; each lets go and grabs again every 3 to 7 ticks,
  with a spark and falling bits where it holds. **Goes out** (let go, or with nothing to be on): what is
  left of it breaks into pieces that sag, drift apart and fade over 8 ticks, bits dropping off it.
  **Sputters** while Z is held with nothing to be on: a flickering glow and small forks at the hand.
- **The bolt in the hand:** a small spinning cube that grows with the charge, a soft glow, lines thrown
  off it once it is charging or charged, bits drawn in while it grows; full, it drips.
- **The arm** that holds a bolt or drives a beam crackles (`SorceryArmGlow`): the charged creeper's
  energy swirl in the caster's colour over the sleeve, scrolling and jumping every two ticks, brighter as
  the bolt grows, on the body as a feature of the player renderer and on your own first-person arm
  through `PlayerEntityRendererSorceryMixin` (at the end of `renderArm`); both arms faintly in the bubble.
  Seen from outside, a soft glow down the arm and small arcs between points on it.
- **Bolt:** a spinning cube, 2 px with a 4 px layer, 4 px with a 7 px layer fully charged, inside a small
  soft glow, spinning faster the harder it was thrown. Its trail: a soft ribbon in its colour with a white
  heart, narrowing and fading behind it, brighter and wider the harder it was thrown; when the bolt is
  gone it draws in to where it ended. Thrown: a ring of light, a flash, bits (above). A few bits shed as it
  flies; a flash and a spray of bits where it lands, bigger for a bigger or harder-thrown one.
- **Bubble:** a ball of 2 px cubes (`VOXEL`), only the faces with air outside them: 3144 at the default
  radius, worked out once per radius (`Shell`). Each face shaded as Minecraft shades a block's, faint
  where you look straight through and bright at the rim, the far side fainter; from inside, in your own
  view, all of it fainter. Pixels flash on it and a slow band of light climbs it. **Forms over 6 ticks and
  goes over 8: as the caster's style forms things: a sweep from its front (the caster's look) to
  its back plainly, pixel by pixel at random for a style that forms things in pixels** (`PowerStyle.formation`;
  `PIXELS` nobody's since 2026-12-08, Kjenta's through the Chaos God before; until 2026-12-07 the server sent it, from
  the transformations' character map). Each pixel fades and drifts in from, or out to, a little way off
  the ball, flashing as it comes or goes, so the edge of the sweep glows. A hit sends a **ripple** over it
  from where it struck. **What it has taken shows:** holes first, then cracks flickering, more of both the
  closer it is to breaking, and under a third left the whole of it unsteady. **Broken:** it flies apart
  where it broke, each pixel thrown out and falling, white-hot for the first moments and going one by one
  over 14 ticks, a flash and about a hundred bits besides.
- **Parry:** a ring of pixels facing the look, its middle flickering faintly, growing as it comes up; at
  the end its pixels go out one by one, each drifting outward as it fades, over 12 ticks in all. Shown
  only for a click, since only a click parries.
- **Bits** (`Bit`): a pixel of light with a two-tick streak, white-hot at first and cooling to the
  colour, falling and swaying from side to side; one that meets a block stops and goes out. At most 500.
- **Cost:** a 20-block beam is about 6,000 vertices a frame, a bubble about 12,600, a breaking one the
  same for 14 ticks; bits at most 500.

### Fourth round (2026-10-19, user's requests): the green, the arm feeding it, the clash, light

Played ("a masterpiece… really happy"). Asked for: the arm glow was much greener than the rest, and they
liked that green, so the rest of Parzival's powers should have it; the energy seen travelling down the
arm, with particles; a charge drawing on the arm rather than the air; particles pouring into the beam;
a constant screen shake while beaming, "demanding, energy draining"; the clash easier to make, from the
side too, only when both fire at about the same time, connecting like lightning with a great light in
the middle, a lens flare; light given off; a hard timing game deciding the clash; 25 damage to lose, its
own damage type; a cool effect for losing, above all a death.

- **The green.** The arm's glow was the charged creeper's swirl, which is pale blue, multiplied by
  Parzival's lime `0xC4EE3A`: on screen about `#52C258` (sampled from the screenshot, hue about 124°).
  Parzival's colour is now **`0x62EB69`**, that hue made bright (`ParzivalCharacter`), so his icons, his
  Sorcery and its arm are that green. Mischief's transition went the same way: rim `#62EB69`, rays
  `#C6FFC0`, with `morph_sway.json` going to **version 16**, which moves a mischief still on the old
  defaults (`#BFFF00`, `#FFFF00`) and leaves a colour set by hand alone (the Reality Libratum profile's
  white stays white).
- **The arm.** `SorceryArmGlow` now draws its own texture (`textures/entity/sorcery_arm_energy.png`,
  64×64 greyscale, generated): streams of light down each pair of columns, a sharp front and a tail
  behind it, each at its own point in an 8-pixel cycle, a faint glow everywhere and scattered crackle
  pixels. Greyscale, so the glow is exactly the power's colour. Scrolled backwards in V, the arm's side
  faces taking the skin's columns shoulder to hand, so the streams run **down the arm**, an arm's length
  in about five ticks, jumping sideways every two ticks so they crackle. **Particles come down the arm**
  (`armOf`: in your own first person from the bottom corner of the view to the hand, at half size;
  otherwise shoulder to hand): a trickle while a bolt is held, a stream while it grows (no longer bits
  drawn in from the air), and while a beam is out four a tick into the hand and four a tick running on
  along the beam.
- **The beam shakes the view** of whoever holds it, every tick it is out (0.12, three ticks at a time
  through `CataclysmScreenShakeClient`), 0.3 in a clash, and a clash shakes everyone within 16 blocks.
- **The clash, drawn** (once a pair): a blinding white heart inside glows in both colours, swelling and
  flickering, a spinning white cube in it, eight arcs thrown off it every tick in both colours, a ring
  rolling out of it every 8 ticks (alternating colours), a burst, flash and shake when it locks, and a
  **lens flare**: a long thin streak across the view through it and five ghosts along the line from it
  through the middle of the view. The flare is drawn 1.5 blocks in front of the eye and scaled to look
  the same, so nothing in between hides it, fades as the light leaves the middle of the view, and is not
  drawn at all when a block is between (a raycast). Strikes: green a blast, ring and shake; yellow a
  jolt; red a grey fizzle. **Lost**: lightning in the winner's colour breaks from the meeting point into
  the loser (three thick jagged bolts, thrown anew each tick, for ten), a blinding flash, a ring, a great
  spray of bits and a hard shake for everyone near, vanilla's large explosion. **Killed by it**
  (`EVENT_OBLITERATED`): a pillar of light where they stood, rising thirty blocks and thinning over a
  second and a half, their body going up in about 160 pixels, a flash, the hardest shake.
- **Light** (`compat/SorceryDynamicLights`, a second `lambdynlights:initializer` beside
  `MorphDynamicLights`; LambDynamicLights 4.4.0 is in Reality Libratum and Test): `SorceryVisuals`
  reports up to 24 lights each tick, nearest first (`lights()`): a bolt in the hand 6 to 12, bolts in
  flight 10 to 14, a beam 10 every four blocks and 13 at a tip on something, the sputter 5, the bubble 8,
  a clash's meeting point 15, flashes while they last, the pillar 15. A pool of the API's line lights
  with both ends at one point, each told only when it has moved half a block or changed brightness;
  unused ones turned down to nothing. Compiles against the stubs in `src/stubs`, as the morph lights do.

### Fifth round (2026-10-20, user's requests): testing, colours, the stun blast, the bubble, the parry

Asked for: a status effect granting Sorcery without the book, for testing (and a way to test a clash
alone); each character's colours (a list of pairs); the beam only in a clash, made by two blasts crossing,
and Z a stun blast instead that paralyses, slides as on ice and turns on its own, unique-looking, no charge,
a longer cooldown; fizzles; the bolt shrinking as it flies; charging by the wheel only, slower; the bubble
impenetrable, carrying those inside, resizable with a moment where only hostile mobs are held; the parry
holding who it struck, five jumps to break it; 40 damage to lose a clash, more the longer it went, more
knockback; stuck in a clash until Z is pressed again; blasts colliding in the air with their own sounds;
wind off a clash pushing things away and turning blasts back; one power at a time; more space between the
arm particles; a harder beam shake; the arm glow missing in the Modrinth client; attention to sound.

- **`cataclysm:sorcery`** (`SorceryEffects`): Sorcery on hotbar slot 1 for whoever has it, book or no
  book, through a new hook in `PowerSlots` (`Grant`, asked before the book, slot by slot: `resolve`,
  `owns`, `spellSlotsFor` and the icon colour all see it). Applying it syncs the slots at once.
  `/effect give @s cataclysm:sorcery infinite`. Two more effects: **`cataclysm:stunned`** (movement speed
  to nothing; `KeyboardInputSorceryMixin` takes walking, jumping and sneaking, `EntitySorceryMixin` the
  mouse's turning, `LivingEntitySorceryMixin` makes the ground ice in `travel`) and **`cataclysm:held`**
  (movement speed to nothing, full knockback resistance; jumping still allowed). Icons generated.
- **Colours** (`Sorcery.PALETTES`, by book key; sent with the state, carried by blasts): Rafiu (`illager`)
  dark green and gold, Kjenta purple and red, Valtr purple and blue, Parzival green and lime, Scott deep
  blue, Katya red and yellow, Grand red, Axel purple, Ace red and gold, Mackenzie folly red and black;
  Yurehhh, Lucina and the rest the default violet. The second colour is the accent: the flashing pixels,
  sparks, arcs, the stun blast's ring. Black cannot be added as light, so an accent darker than a quarter
  is drawn on a second layer with ordinary blending that darkens (`SorceryVisuals.pick`, `DARK`); the
  visuals have their own buffers for the two layers now.
- **The stun blast** is the same entity as the bolt with a kind (`EnergyBoltEntity.KIND_STUN`), smaller
  dimensions, its own look: a spinning broken ring of pixels in the accent with a smaller one inside
  turning the other way, lightning across it every tick, a jagged lightning trail. What it paralyses
  crackles with lightning in the accent and has a broken ring turning round its middle. Mobs turn on the
  server (`Sorcery.STUNS`), players on their own client from the side the blow struck (the event carries
  the way it flew).
- **Collisions** (`EnergyBoltEntity.meetsAnother`, closest approach over the tick so fast ones cannot pass
  through each other, the lower id deciding): two stun blasts from two casters fired within
  `duelWindowTicks` of each other, both free → the clash where they met; otherwise both go off: two bolts
  a dragon fireball's boom, a firework twinkle and breaking amethyst; a bolt and a stun blast lightning's
  crack, breaking glass and a freeze; two stun blasts that could not clash a respawn anchor's depletion
  and an illusioner's shimmer. Visuals in both casters' colours.
- **The clash** now only comes from that, and lasts until one of them presses Z again (or one dies, or
  cannot pay); X still strikes. Losing: `cataclysm:grand_sorcery` **40, +1.5 a second the clash went on,
  up to 80**; knockback 1.6 + 0.08 a second, up to 4. **Wind**: everything within 2.5 blocks of either beam
  that is not in it is pushed away from the beam, and projectiles near it turned back off it; bits blow
  off the beams. The beam's own shake 0.5. The old beam on Z (aiming, latching, reaching out, sputtering)
  is gone from the server; a clash's beams run from each hand to the meeting point.
- **The bubble**: per caster radius (`bubbleRadius` 1.6, `bubbleMinRadius` 1.2 to `bubbleMaxRadius` 4,
  `bubbleResizeStep` 0.4, `bubbleResizeWindowTicks` 15). Each tick (`keepBubble`): guests are moved by
  what the holder moved (mobs set, players given that velocity) and pulled back inside; everyone else is
  pushed out to its edge; during a resize only `Monster`s are held either way, and when it settles, who is
  inside becomes who it carries. Hits on guests from outside wear the bubble instead
  (`Sorcery.GUEST_OF`); blasts hitting a guest from outside are turned off it. Guests' and the holder's
  own projectiles go out freely. Bigger bubbles are built of bigger cubes (three pixels from 2 blocks,
  four from 3) so a 4-block one is still about 5,000 faces; while resizing it shimmers and throws sparks.
- **The parry's hold**: on a melee attacker, `cataclysm:held` for `holdTicks` (40); `Sorcery.HOLDS`
  counts the player's jump statistic from when it began and lets them go at `holdJumpsToEscape` (5),
  breaking chains; mobs are pinned and their pathing stopped. Shown as three broken rings of the parrier's
  colour round legs, waist and chest, closing in as it takes.
- **Charging** (`chargeTarget`, `chargeTicks` 40): the charging flag, and its bits drawn down the arm, while
  the bolt grows towards the size set. By the wheel from this round to the twelfth (`sizeSteps` 8); by middle
  mouse held in the thirteenth (`Sorcery.onMiddle`, `doItemPick` cancelled again while a bolt is held); by
  either since the fourteenth.
- **The bolt shrinks** with how far through its life it is (sent: `LIFE_TICKS`), cube, glow and trail
  together, to nothing; its damage falls to `fadedDamageShare` (0.4), its burst with it.
- **Arm particles**: start anywhere within about half a block of the arm and draw together at the hand,
  rather than along one line.
- **The arm glow in the Modrinth client**: 3D Skin Layers replaces each sleeve with a mesh of only the
  skin's own sleeve pixels, and draws that whatever is drawn on the sleeve, so a skin without sleeves gave
  the glow nothing to be on (vanilla, in the dev runs, draws the whole sleeve). `SorceryArmGlow` now draws
  on cuboids of its own, the arm's shape half a pixel larger, posed from the model's arm.
- **Sound**, layered from vanilla's: the stun blast (a shulker's shot, a beacon going down, a lightning
  crack), its hit (a freeze, glass, a guardian), the clash (an elder guardian's curse, trident thunder, an
  explosion, a warden's charging), strikes (lightning and a crit and an iron golem's blow; amethyst; a
  hiss and a burnt-out torch), the hold (a chain placed, a respawn anchor set; a chain and a shield
  breaking when jumped free), the bubble (a beacon and an amethyst cluster going up, a beacon going down,
  a zombie villager's cure under the glass when it breaks; resizing an amethyst resonance pitched by size),
  the charge (a chime a notch, pitched by size), the fizzle.
- **The sparring echo** (`SorceryEcho`, `/sorcery spar`, operators): an invulnerable armour stand with
  arms, named, ten blocks in front, facing you, in embers and gold. It throws a stun blast at you every
  2.5 to 4 seconds; meet it with yours and it clashes, striking every 9 to 16 ticks by dice (22% green,
  53% yellow, 25% red). Beaten, it goes up in light; it beats you, you take the loss. Gone after two
  minutes, when you leave, or on `/sorcery spar` again. A caster like any other to `Sorcery` (the duel and
  its client side take any living thing now), paying for nothing.
- **Config version 5** (an older file is replaced). Mixins: three more (`LivingEntitySorceryMixin` common,
  `KeyboardInputSorceryMixin` and `EntitySorceryMixin` client).

### Sixth round (2026-10-20, user's requests): a clash with weight, the parry answered, the hand, the sound

Asked for: the bolt in first person at the arm whatever the field of view; the arm glow missing in the
Modrinth client, and the offhand and spell slots there; the unused beam damage type gone; the clash's
game as Osu!'s circles, faster and faster; the view in a clash slow, heavy, gliding, worth moving (pulling
the meeting point off the other's line, pulling it back), with WASD; thrown apart and sliding as it
starts, a brighter flash, the shake growing with the struggle; the stun without the spin, limbs locked;
deaths by bolt and by stun blast with effects of their own; blasts meeting each other or arrows as
fireworks in both colours; the parry immediate, a melee parry locking both in place for an answer
(a charged blast punched or let go, or a plain hit, with plenty of knockback), and pushed apart without
one; immaculate sound for the clash and a cinematic score not on the music slider; one hotbar container
per power, X only; a third and fourth joining a clash, a fifth setting it off; mending the bubble with Z,
arms up and out, two beams into it; resize sparks sucked in when it shrinks; those inside the bubble able
to hit the holder; mobs no longer pushed into blocks by it; the parry's ring where the hit lands; all of
it testable alone, and a command for the fifth.

- **The hand** (`SorceryHand`): the arm in first person is drawn through a fixed 70 degree view, the
  world through yours (110 in both clients here, more when flying or sprinting), so the bolt, placed a
  fixed way from the camera, floated well inside the arm in the Modrinth client. Now
  `PlayerEntityRendererSorceryMixin` reads where the fingertips are from the matrix the arm is drawn
  with and its pose, the view bob taken out (it is in the arm's matrix and the world's projection both),
  and the point is put into the world at the same depth with its distance from the middle of the view
  scaled by the two lenses' half-angle tangents (`GameRenderer.getFov`, both ways), so it lands on the
  same pixel; the screen shake is undone for it (`CataclysmScreenShakeClient.unshaken`). Sizes drawn at
  the hand scale the same way. With something held in the hand (no arm drawn), a stand-in point through
  the same lens. The beam's root and the power fed down the arm use it too.
- **The arm glow in the Modrinth client** was the shader pack: that profile runs Solas, the dev client
  has shaders off, and a pack draws nothing of the energy swirl program. Under a pack it is now drawn on
  the eyes layer, the scroll written into the texture coordinates (`SorceryArmGlow.Shifted`). (The
  fifth round's own cuboids stay: they also keep 3D Skin Layers out of it.)
- **The offhand and spell slots in Modrinth:** the two profiles' Spell Engine HUD settings are the same
  (Modrinth's file just names Vec2f's fields by their intermediary names, as a production game writes
  them) and nothing in the log points at it; with one container per power the bar is a slot narrower.
  Not reproduced: needs a screenshot if it is still wrong.
- **One container per power** (`SpellHotbarPowerKeysMixin`): the spell's own icon with X only; Z still
  fires, undrawn. `CharacterPower.secondaryIcon` and its two overrides removed; Shapeshift and Chaos Morph
  show the morph icon, not the form picker's.
- **The clash** (`Sorcery.Clash`, two to five members): the meeting point has a velocity, damped (0.86 a
  tick), capped (0.45). Each tick each beam drags it towards the nearest point of its caster's aim ray,
  weighted by one over the beam's length (`clashAimPull` 0.05, `clashLeverage` 1), so whoever it is
  nearest can swing it about most and the other has to pull back; a small drift towards the poorer of
  two, a tremble. It is kept inside the ball whose middle is the middle of their hands and whose edge
  reaches the farthest of them, so pushed at someone it slides round to them. Strikes shove it along the
  striker's look (perfect 0.14, good 0.08, just in time 0.035, a miss 0.05 back at them, scaled by how
  far apart the first two were, one a 5 ticks); within 1.5 blocks of a hand, that one loses, after a
  second's grace from the start or a join. Losing as before (40, +1.5 a second, up to 80; knockback),
  credited to whoever struck last; with two left it goes on. Started too near someone's hand, the point
  is moved in towards the middle. **Joining**: a stun blast from someone free to cast within 1.6 blocks
  of the point or any beam (`intoClash`, every tick of every blast); anything else reaching it is
  swallowed in a burst. **Five**: no more pushing or leaving; it is pulled to the middle and swells for
  3.5 s, then goes off (`blast`): members 16 and thrown hard, everything living within 24 blocks up to 30
  by distance, echoes up in light. `sorcery_clash` every tick to everyone within 160 blocks: members, the
  point, how hard it is fought (`struggle`, from how fast their views turn and the point moves), the
  overload's progress.
- **Your side of it** (`SorceryClient`): the view heavy (`look`, from `EntitySorceryMixin`, every frame:
  the mouse adds speed, 0.45 deg/s per degree asked, damped 2.4/s, at most 40 deg/s; the beam pulls it
  back, 1.6/s² per degree off). The ground slick (`Sorcery.slipperiness` through `clientSlip`; 0.975 for
  the first 1.5 s, 0.91 after, so you slide when thrown apart and walk heavily after); the point's swing
  across your beam drags you (0.3 of it); the shake every tick from 0.2 up with the struggle, to 1.8 more
  as it swells. Thrown apart at the start (0.95, on your own client, which moves you), a white flash.
- **The circles** (`SorceryClashGame`): rings close on circles round the crosshair (46 to 82 pixels out,
  a jump of at least 34 from the last); each closes in 1.1 s at first, down to 0.45 s after about
  55 s, each 0.7 to 1.3 of that; the next comes 45 to 75% of the way through. X judged on the frame:
  perfect within 55 ms, good 110, just in time 170, a press more than 250 ms early not counted, a circle
  left alone missed. Numbered 1 to 4, the newest drawn underneath, a burst and a word on each. Above:
  who is nearest losing, a bar split between everyone as wide as the point is far from them, yours
  outlined; the keys; your run. With five in it: UNSTABLE, and the bar filling white. Textures
  generated (`textures/gui/sorcery`).
- **The stun** no longer turns anyone (`Sorcery.STUNS` keeps a mob as it was struck); limbs locked by
  `LivingEntityRendererSorceryMixin` (new, client): the limbs' speed and swing, age, arm swing, body and
  head yaw held at their first stunned frame's values while the mark lasts.
- **Deaths** (`ServerLivingEntityEvents.AFTER_DEATH`, `cataclysm:sorcery` only): by a bolt or a parry's
  answer the body is hidden and its shape in pixels blown apart along the blast; by a stun blast it
  stands frozen in the accent for 16 ticks, frost creeping up it, lightning crawling over it, then
  shatters and falls. Hidden while dead, so a respawn under the same id shows.
- **Fireworks**: blasts meeting each other, and a blast meeting any projectile in flight, burst in every
  colour of both (each caster's two; an arrow's pale wood, a fireball's orange): stars that slow and fall,
  some crackling, a core, a ring for two stun blasts, the crackle heard a moment later. Only what is
  spent anyway is destroyed (arrows, fireballs, thrown items, spit, bullets, rockets, Spell Engine's);
  a trident, a hurled weapon or a thrown scythe is knocked out of the air instead of lost.
- **The parry**: on the press now (the release made it a click's length late, like a shield's delay), 10
  ticks; held on, it becomes the bubble with no wait owed. Its ring jumps to where what it stopped
  struck, facing it. A melee hit parried: the attacker held 32 ticks, the parrier rooted, 30 ticks to
  answer: X grows a bolt by itself (full in a second); let go, or left-click (`BUTTON_PUNCH`, from
  `MinecraftClientSorceryMixin` at the head of `doAttack`), punches it: 4 + 8 by charge, knockback 1.4 +
  2.2; a plain hit lands as it would and throws them 1.6 besides, the tick after. No answer: both thrown
  apart (0.9). A tether of lightning and a closing ring show it.
- **The bubble**: hits from inside it (one it carries, anything within it) reach the holder; mobs are
  moved with `move(SELF)` now, stopped by blocks (setting their position pushed them into walls), and one
  a wall has left well outside is let go; a teleport is not dragged after. **Mending**: Z held inside it
  while it is not whole, 20 a second for 2.5 experience a point; arms up then out to the sides, a beam
  from each hand into it, a chorus.
- **Sound** (`SorcerySounds`, `SorceryAudio`; thirteen synthesised OGGs in `sounds/sorcery`, made with
  numpy and written in chunks, the loops rendered twice over and checked for clicks at the seam): the
  **score**, a 24 s cinematic bed (D minor, Dm Dm B♭ C Dm Dm Gm A, drums, low strings, glass, crackle),
  everywhere at once on the players' volume for anyone in or near a clash, music stopped meanwhile; an
  endless **Shepard riser** under it as loud as the clash is fought; the meeting point's **hum**; a
  braam for the beams locking, a breaking impact for a loss, a swell and a blast for five; Osu!-style
  hits; the answer's punch; the mending chorus; vanilla layers kept round all of them.
- **Tests alone** (`SorceryEcho`): `/sorcery spar` (stun blasts at you), `/sorcery spar bolts` (bolts of
  every size, for parrying, the bubble and fireworks), `/sorcery brawl [2-4]` (echoes already clashing in
  a ring; join as the third to fifth), `/sorcery dismiss`. In a clash an echo aims at the others with a
  slow swing off them (not off the point: that dragged it round and round), and strikes by dice.
- **Config version 6** (an older file is replaced). Mixins: one more (`LivingEntityRendererSorceryMixin`,
  client).

### Seventh round (2026-10-20, user's requests): tweaks, the answer in one press, a step on the air

Played: "incredibly peak". Asked for: the pushing in a clash minimal (it spun them in circles); holding Z
on after a clash starts not breaking it; the circles in Sorcery's own style, in each character's colours,
fewer; the parry's answer one press, X a blast and Z a stun blast (knocked back and stunned), no charging,
left-click a plain hit; slimes killed by sorcery not splitting, leaving slime or magma cream; the hand still
wrong in freecam and crawling, the beam following the camera rather than the body; the bolt more towards
the middle, the bigger part in the hand; the mending constant, past whole, costlier and more cinematic,
nothing of it out through the shell; a new ability, a double step in the air, before Cloud in a Bottle
and Gale.

- **Spun in circles:** an echo aimed at its opponent as they were each tick, the meeting point followed its
  aim, the player was dragged after the point (0.3 of its swing) and the view pulled after it (1.6/s²):
  round and round. Now the echo aims at where the others stood as the clash began (`SorceryEcho.aim`, its
  swing down to 16 degrees, 10 in a brawl), the drag is 0.04, the pull on the view 0.5, the opening shove
  0.45 (0.3 joining; the echoes' 0.45), the ground 0.93 slick as it starts and 0.8 after.
- **Z held:** a held key repeats, and every repeat came through `wasPressed()` as another press of Z: held
  on from the stun blast that started a clash, it broke it straight off. `PowerKeybindHandler` now sends
  Z only on a fresh press; and the server only breaks a clash off on a Z pressed after it began
  (`Caster.zFresh`, set from whether Z was down as it began, made true when Z comes up).
- **The sigils** (`SorceryClashGame`, rewritten): drawn in pixels (two HUD pixels each) in your colours: a
  disc with a lighter rim, a darker heart with a rune in it (four, in turn), your accent flickering over it;
  the closing ring a broken ring of the accent turning, its leading ends white, lightning snapping in to
  the disc as it nears; struck, a ring going out and pixels bursting in your colours (the accent for a
  perfect), missed, it goes grey and its pixels fall. Fewer: each closes in 1.3 s at first, 0.6 s after a
  minute, and the next comes 80 to 110% of the way through it. The circle textures are gone.
- **The answer** (`Sorcery.punch`): X a blast (9, knockback 2.4, the full bolt's cost), Z a stun blast (2,
  knockback 1.6, then paralysed, so they slide on away; the stun's cooldown starts), at once, one press;
  a hint under the crosshair while it is owed. The left-click punch is gone (`BUTTON_PUNCH`,
  `CharacterPower.onPunch` and the `doAttack` injection removed).
- **Slimes** (and magma cubes) killed by sorcery or a clash are set to size one before they are removed, so
  they do not split, and leave slime balls (their size) or magma cream (half their size, plus one).
- **The hand:** first person only when the camera is really at you (`SorceryVisuals.firstPerson`: also
  `getCameraEntity() == player`), so in freecam your hand is your body's. Seen from outside, the hand's
  height follows the body's (three quarters of it), so crawling it is low. In first person the held point
  is in the hand (8.5 pixels down the arm, not 11) and drawn 14% in towards the middle of the view.
- **Pouring everything into the bubble** (`Sorcery.mend`): for as long as Z is held, on past whole to
  `bubbleOvercharge` (2) times its health, 3.5 experience a point and half as much again past whole,
  the caster 70% slower; past whole drains back at 3 a second once Z is let go, and is lost when it is
  lowered. Sounds every few ticks (chimes, resonance, the beacon, a heartbeat for the strain, an anchor
  charging as it passes whole); the caster's view shakes all the while. The beams stop short of the shell
  (86% of its radius) and nothing of it goes out; the bubble glints and throbs brighter past whole.
- **The step on the air** (`SorceryStep`, client; `Sorcery.STEP`, `stepped`): for whoever has Sorcery, on
  any slot. In the air, jump again: a step, twice before landing (on the ground, in water, on a ladder,
  riding, flying or gliding they come back). Up by a step's lift (0.32 upward speed, about half a block),
  along the way you are walking at the pace you were going (or a walking pace, 0.12, from still); the
  fall forgotten. The server counts it as a jump (statistic, hunger), so it breaks a hold, and shows it to
  everyone else: a small ring of light under the feet, an amethyst and wool step. **First**: Cloud in a
  Bottle reads the input's `jumping` at the end of each client tick, once let go since leaving the ground;
  Gale reads the player's `jumping` (the input's) whenever it is held and ready. So while steps are left,
  and while the key is still held from the last, `SorceryStep` clears `input.jumping` just after the keys
  are read: neither sees a press until both steps are taken. In creative the jump is not held back (a
  quick double tap still starts flying; the steps still come). None with an elytra on (it opens instead).
- **Config version 7** (an older file is replaced): `riposteStunDamage`, `riposteStunKnockback`,
  `bubbleOvercharge`, `overchargeDrainPerSecond`, `mendSlow`, `airSteps`; the charge fields gone. Mixins:
  no new classes.

### Eighth round (2026-10-21, user's requests): the tug of war, the chain, the step paid for

Played: "super awesome". Asked for: the moving about in a clash more epic (it does feel heavy) with more
shake at the heavy parts; the system they described for the view ("if the middle point is over your half,
the other player has to pull away to make more progress, and you have to pull back, and the other way
around") made to work, and the clash explained; a whole combo system for Sorcery, satisfying, more damage
for attacks after one another, double- and triple-jump attacks, kickbacks, smash downs; the steps on the
air paid for in experience, hunger and health.

- **Why the view did nothing:** each aim dragged the meeting point towards itself, weighted one over the
  beam's length, which at rest bends both beams by the same angle, and nothing depended on bending. With the
  beam pulling every view back onto the point, there was never a reason to move it.
- **The tug** (`Sorcery.step`, `strength`): each beam pushes the point on along its line (from the hand
  through the middle of them all) as hard as it is straight: full in line, falling to 0.15 at
  `clashBuckleDegrees` (35) out of line as seen from the hand, and weaker for a beam longer than 14 blocks
  (so walking off does not win). Each aim drags it sideways, weighted one over the length squared
  (`clashLeverage` 2, so near your hand you have most of the say), and the beams draw it back into line a
  little (`clashStraighten`). In the middle a lean does nothing (both beams bend alike); off the middle the
  shorter beam bends more for the same sideways pull and gives way. Simulated before it was played
  (scratchpad `p92_tug.py`): with the point 3 blocks from you and the other leaning 20 degrees, doing nothing
  loses in about six seconds; pulling back a quarter to a third as far the other way holds it. The first
  version dragged the point towards the nearest point of the aim, which also drew it along the line towards
  whoever leaned, so leaning lost; the drag is now only ever sideways (towards where the aim crosses the
  point's cross-section of the line), and no harder than a 45-degree lean.
- **Shown:** chevrons run out from the crosshair the way to haul your view, PULL BACK (red, into line) on
  your side, PULL AWAY (your accent, out the way it leans) on theirs, nothing in the middle
  (`SorceryClashGame.tug`); each beam's part of the bar dims as it bends and flickers as it buckles; a bent
  beam gutters, zig-zags wildly and throws arcs (`SorceryVisuals.beam`). The clash packet carries each
  member's strength.
- **The view** (`SorceryClient.look`): the beam's pull back 0.3 (from 0.5), and hauling it out from the
  point resisted the further out it is (halved at 14 degrees). **Shake** (`feel`): more for the struggle,
  your own beam's bend, how near the point is to you (squared) and how far you are leaning; with the point
  on your side a heartbeat (the warden's), quicker as it nears, each beat a thump; every strike in your
  clash a jolt, a perfect one hardest.
- **The echoes play it** (`SorceryEcho.aim`): following the others' hands slowly; winning, leaning 12 to 28
  degrees to one side and now and then swinging across; losing, pulling back against where it last saw the
  point dragged, a moment late and a little off, so a quick swing beats it.
- **The chain** (`Sorcery.amplify`/`landed`/`link`, through `LivingEntitySorceryMixin` round `damage`): every
  Sorcery hit within 2.5 s of the last links it; each link makes the next hit 8% harder, 16% for a different
  move from the last, to twice the damage. One swing or blast hitting several is one link. Getting hit
  breaks it. A little experience back each link, times the chain. Worked out as the hit begins (so the
  parry and the bubble see the harder hit; Fabric's `ALLOW_DAMAGE` runs after, at `isSleeping`), counted and
  paid for only once it landed. The moves:
  - **Bolt, stun blast** as ever; a bolt thrown after one step on the air is the double-jump bolt (x1.25),
    after two the triple-jump bolt (x1.5, and it bursts like a half-charged one).
  - **Hits on the Sorcery slot**: a string of them (6 to 30 ticks apart); the third is a **kickback** (2
    more damage, thrown 1.7 away, 2 experience). **Crouching**, a **launcher** (1 more, thrown up at 0.8,
    3 experience, two seconds between). **After a step on the air**, a kick: the **double-jump kick** (x1.3,
    kicked away and up) and the **triple-jump kick** (x1.6, kicked along the look, down into the ground if
    you look down), 2 experience each.
  - **The smash down** (`smash`/`diving`/`land`): X in the air, looking at least 50 degrees down, 1.5
    blocks or more up: a dive at 1.6 blocks a tick, spiking whatever it passes through (3, driven down
    ahead), and a shockwave on landing, 2.5 blocks plus a quarter a block fallen (to 6) and 4 plus 0.6 a
    block (to 14), x1.3 or x1.6 after one or two steps, everything thrown out and up; no fall damage; 6
    experience, 1.5 s between. Smaller in water.
  - **Shatter**: anything paralysed, hit with anything of Sorcery's, takes half as much again and the
    stun is over (ice bursting off it; killed so, it is frozen and shattered).
  - **Juggling**: whatever a launcher, a kick or a smash throws up hangs (a mob falls at half speed) and
    every hit while it is up pops it up again, a little less each time, for 2 s after the last.
  - **Counter** (a parry's answer, or a sent-back bolt landing), **parry** (a link of its own) and
    **burst** (let go of the bubble crouching: it breaks, everything outside within 2.5 of its edge takes 4
    and is thrown 1.5, times how strong it was).
  - **The HUD** (`SorceryCombo`): from the second hit, right of the crosshair, the count in big pixel digits
    of your colour, popping on each link, the accent flickering through it as it climbs; HITS and the
    next hit's multiplier; the move's name (your accent for a different move); a bar running down; ranks
    at 3, 6, 10 and 15 (SPARK, SURGE, TEMPEST, CATACLYSM). Broken, it goes grey, cracks and falls; run out,
    it rises and fades. A chime each link, higher as it grows. Each move has its own light in the world
    (`SorceryVisuals.move`, `smashDive`, `smashLand`, `burstOut`).
- **The step paid for** (`Sorcery.stepped`): 2 experience a step, then hunger, then health; none while
  burnt out or with nothing left (the client asks `Sorcery.canAfford`, and the jump goes to Cloud in a
  Bottle or Gale instead); none while diving. New flags `BURNT` and `SMASHING` in the state.
- **`/sorcery dummy [1-3]`** (`SorceryEcho`): husks with every goal taken away (`MobEntityGoalsAccessor`:
  a mob with no AI does not move even when hit), a pumpkin on, never dying, healing once left alone 4 s,
  showing in pixel digits over their heads what each Sorcery hit did. Five minutes, or `/sorcery dismiss`.
- **Config version 8** (an older file is replaced): `clashBeamPush`, `clashBuckleDegrees`,
  `clashStraighten`, `clashBeamReach`, `clashBeamFalloff`, `clashLeverage` 2; `stepCost`; `chain*`,
  `string*`, `kickback*`, `launcher*`, `kick*`, `*BoltBonus`, `shatterBonus`, `juggle*`, `smash*`,
  `spikeDamage`, `bubbleBurst`, `burst*`; the `combo*` fields gone. Mixins: one more class (the accessor),
  133; `LivingEntitySorceryMixin` now also wraps `damage`.

### Ninth round (2026-10-21, user's requests): curves, spin shots, weight, the beam coming in

Played: "really good so far". Asked for: three bolts landed in a row giving the next the swung throw's
speed; bolts curving as they fly, still arriving where aimed, gliding past walls rather than into them; the
chain not lost going into a clash; the chain's hits felt; the step on the air a jump, not a hop, with
square footprints; the bolt in the hand further towards the middle; the arm showing the magic briefly on
every cast, a power-filled punch too; the tug's chevrons clearer against all the light (were red and white
for walking and looking? Both are for the view: red PULL BACK, the other PULL AWAY); a combo sound of its
own, simple, not obnoxious; letting go of a clash making the other the winner with a moment to shield
(half damage, the damage already scaled by how long it went on and the winner's chain), and losing one
the same with about five ticks.

- **Curving bolts** (`EnergyBoltEntity.bend`): to where the aim meets the first block or body (or as far as
  it goes), bowed out by up to 12% of the way (1.8 blocks at most, less for a swung throw), any way round,
  as a sine along the line, so it arrives where it was aimed. The bow is checked along its length against
  blocks: one that would meet a wall first is turned a quarter round, up to four times, then halved and
  tried again; none clear, straight. Past the end it flies straight on. The server steps it along the curve
  each tick and sends position and velocity every tick (`trackedUpdateRate` 1). Parried or turned by a
  bubble, it goes straight back. Not the stun blast: two have to meet to clash.
- **Spin shots** (`Caster.boltStreak`): three bolts landed in a row in the chain (a parry or a strike in a
  clash between them does not break the run, anything else does) and every bolt after goes as if thrown
  with a full swing, as fast, as hard and throwing as far: SPIN SHOT!, a riptide's whoosh, and SPIN SHOTS
  READY under the chain's bar.
- **The chain through a clash:** in one, it does not run out (the HUD's bar holds full), and every strike
  that lands is a link (BEAM); winning a clash is one too.
- **Felt** (`Push.at`, `impact`): the big moves (kickback, launcher, the kicks) hold whoever they hit still for
  two to four ticks before they send them; a synthesised low punch (`sorcery.impact`) under each, deeper and
  louder the longer the chain, and a shatter's; hit by one, your own view jars and flashes faintly; landing
  one, the faintest flash.
- **The step on the air** (`SorceryStep`): a jump's lift (0.42, plus Jump Boost), still no boost forward;
  a footstep's sound on something hard (glass, amethyst, stone); under the foot that pushed off, left then
  right, a square of seven by seven pixels of light turned the way you face, flashing white as it is trodden,
  pressed down, coming apart from the middle out, its pieces falling (`SorceryVisuals.airStep`, `pads`).
- **The hand:** the held point 24% in towards the middle of the view (from 14%).
- **The arm flares** (`Seen.flare`, `SorceryClient.flare`): for eight ticks, the casting arm glows and power
  runs down it as a bolt or stun blast is thrown, a move of the chain lands (a kick or a punch on the Sorcery
  slot too), a parry is answered or the smash begins; both arms for a parry, a burst and a smash.
- **The tug, clearer:** the chevrons outlined dark, red to pull back and your main colour (not the accent,
  which can be white) to pull away, the centre pixel a lighter shade, the word on a faint dark band. Both
  are for the view; walking is yours to do. The tug a little stronger (`clashBeamPush` 0.04, buckle 30).
- **The chain's sound** (`sorcery.combo`, `combo_rank`, `combo_break`, synthesised: scratchpad
  `p88_sounds.py`): a soft mallet pluck each link from the second, a little higher each time; two rising
  notes and a shimmer for a rank; a soft falling note when one of three or more is broken. The amethyst
  chime, the orb and the glass are gone from it.
- **The beam comes in** (`Sorcery.lash`, `lashes`, `strikeHome`): let go of a clash (Z), and whoever wins it
  (the last to strike, or the farthest) sends their beam in at you in `breakEvadeTicks` (14); lose one, in
  `lossEvadeTicks` (5). As hard as a clash lost (40, plus 1.5 a second it went on, to 80) and harder by half
  of what the winner's chain adds to a hit. A shield up when it lands (a parry open, the bubble, or
  right-click pressed since it set out and still held, becoming the bubble) takes half of it and of the
  knockback; the parry is spent, the bubble takes the half it kept off. Then thrown back, burnt out, the
  winner's chain a link. Letting go no longer burns you out at once (you could not have parried). Seen: the
  winner's beam surging on from where they met, slow then all at once, a ring tightening round you; on you,
  SHIELD and the right-click key over a bar running out and the screen's edges reddening; HALF BLOCKED if
  it took half. An echo that loses goes up in light at once, as before.
- **Config version 9** (an older file is replaced): `spinStreak`, `hitPauseTicks`, `breakEvadeTicks`,
  `lossEvadeTicks`, `lashShieldShare`, `clashComboShare`, `boltCurve`, `boltCurveShare`, `boltCurveMax`;
  `clashBeamPush` 0.04, `clashBuckleDegrees` 30. Mixins: none new.

### Tenth round (2026-10-21, user's requests): the beam goes on in, the chain beside the hotbar

Played the ninth. Asked for: no shield after all, when you let go of a clash or lose one; instead the
opponent's own beam just goes on into you (not the lightning strike they saw); the chain's panel moved off
the middle of the screen, beside the hotbar, with the bar, the count, the multiplier and the move;
left-click striking the sigils as X does, with no attack or swing in a clash; no UNSTABLE word with five in
a clash; and terrain damage fitting a clash of five going off.

- **The beam goes on in** (`Sorcery.driveIn`, `finishing`, `beamLands`): with two in it, whoever lets go (Z)
  or loses is taken out of the clash, but the clash is kept: the winner's beam stays out and its meeting
  point runs on from where it was into the loser's middle, slowly then all at once (`breakBeamTicks` 12 for
  letting go, `lossBeamTicks` 4 for the last of the way when lost), the clash's light with it. There it
  lands as a clash lost (40, more the longer it went on, and half of what the winner's chain adds), thrown
  back, burnt out, the winner's chain a link; the clash is over. An echo goes up in light the same way.
  With three or more it goes on without them, and the winner's beam surges in on its own (`lash`). No
  shield: the SHIELD prompt, HALF BLOCKED, the reddened edges and `lashShieldShare` are gone. The loser's
  burst of light is no longer lightning from the meeting point (`SorceryVisuals.lost`).
- **The chain's panel** (`SorceryCombo.render`): right of the hotbar, past the attack indicator (past the
  off-hand slot for the left-handed), moved in if the screen is narrow: a dark band edged in your colour;
  the count in pixel digits, HITS and the multiplier beside it; the move; the bar running down (full while a
  clash holds it); the rank over its left and SPIN SHOTS READY over its right.
- **Left-click in a clash** (`SorceryClashGame`, `MinecraftClientSorceryMixin`): strikes as X does, each
  press; `doAttack` and `handleBlockBreaking` are cancelled while you are in one, so no attack, no swing, no
  block broken. Nothing to strike once the other has let go or lost.
- **Five in a clash:** the UNSTABLE word is gone (the bar still fills with white).
- **The ground** (`Sorcery.tear`, `crater`, `scorch`; `overloadTerrain`, `overloadCraterRadius` 4): while it
  swells, every few ticks (more often as it swells) lightning from the light into the ground round it,
  further out as it grows (`EVENT_SCORCH`: the bolt, a ring, the ground's own dust): grass and dirt burnt to
  coarse dirt, sand fused to glass, leaves and plants burnt off, now and then fire; or the block torn up as a
  falling block and drawn up to swirl round the light, forty at most. Going off, those are flung out (they
  land as blocks) and a crater opens where it was, ragged, about four blocks across the middle, a fifth of
  it thrown out whole and the rest gone in the light (no drops), its rim scorched. Never anything that cannot
  be broken, is tough (hardness 20, blast resistance 100 or more), holds anything (no block entities) or is
  liquid. No claims or spawn protection are asked: turn `overloadTerrain` off where that matters.
- **Config version 10** (an older file is replaced): `breakBeamTicks`, `lossBeamTicks`, `overloadTerrain`,
  `overloadCraterRadius`; `breakEvadeTicks`, `lossEvadeTicks`, `lashShieldShare` gone. Mixins: none new
  (two injections more in `MinecraftClientSorceryMixin`).

### Eleventh round (2026-10-21, user's requests): every third bolt, the waits, the formation

Played the tenth (screenshots: the panel beside the hotbar, Arsenal's back slot next to it). Asked for: the
fast bolts every third bolt that lands, not every bolt after three; the panel moved further right when
Arsenal's back slot is showing; waits on the new moves ("none of them really have cooldowns, a bit more
would be nice") and, left of the spell slot, a list of every wait running (the shield broken, the parry,
the attacks); the clash of five longer, in layers, more epic than an explosion with blocks round it,
"maybe some glowing formation"; its debris as the mod's spinning block rather than vanilla's falling block,
and that entity and its renderer gone over (written with an older assistant).

- **Spin shots** (`Caster.spinReady`): every third bolt that lands in the chain readies one spin shot, the
  run starting again; the next bolt goes as if swung and uses it. SPIN SHOT READY over the panel while one
  is. Lost with the chain.
- **The panel** (`SorceryCombo`): 14 more to the right while Arsenal draws its back slot (something on your
  back, asked of Arsenal's `BackWeaponComponent.getBackWeapon` by reflection: Arsenal is no dependency).
- **Waits** (config): the kickback 2 s and the kicks 1.2 s (their own; a hit that would be one on its wait
  is a plain hit), the launcher 3 s (from 2), the smash down 3 s (from 1.5), the bubble 5 s after a burst
  (3 after breaking).
- **The list** (`SorceryCooldowns`, `Sorcery.COOLDOWNS`, `syncWaits`): to the left of the spell slot, where
  Spell Engine last drew it (`HudRenderHelper.SpellHotBarWidget.lastRendered`; left of the hotbar if it has
  not), stacked up from its bottom: the bolt, the stun blast, the parry (after a missed one), the shield
  (broken or burst), the smash down, the launcher, the kickback, the kicks, burnt out. Each a band with the
  name, the seconds left and a bar in your colour filling; READY in white a moment as it ends. Told when any
  starts or changes.
- **The clash of five** (`Sorcery.tear`, `crater`, `formation`, `spire`; `clashOverloadTicks` 200, ten
  seconds): the ground answers (lightning, scorching, blocks torn up to tumble and swirl round the light);
  crystal (the lightning quicker and further out, crystals of their colours with a glowing root growing out
  of the ground in a ring, leaning out); the pull (lightning as fast as it comes, the swirl tighter and
  faster); the breath (the last 7%: quiet, the swirl pulled into its heart, the light drawn in on itself and
  light sucked in from all round, the shaking dropping away). Going off: the debris flung out tumbling, a
  crater 4.5 across its middle with its floor and walls glazed (crying obsidian, glass of their colours,
  blackstone) and its rim scorched, and out of it the formation: a heart spire nine to twelve tall straight
  up and four to eight more leaning out round it, stained glass of their colours (the nearest dye) thinning
  to a point, sea lanterns glowing up the middle of each, an amethyst cluster at each tip, lightning into each
  as it grows. Nothing is grown into anyone standing there, nor through anything the light could not tear.
  The swell's sound is ten seconds now, with the breath at its end (`sorcery/overload_charge.ogg`).
- **The debris** is `FallingSpinningBlockEntity` (`tearUp`): no gravity while it swirls, set never to drop
  anything (it crumbles), nine hundred ticks before it gives up; flung, it lands as a block where it can.
- **`FallingSpinningBlockEntity`, gone over:** a second tick counter shadowing the entity's own removed; its
  bounding box no longer set by hand every tick (its dimensions give the same box); no velocity packet every
  tick for every charging block; the spin no longer pushed to clients every tick while landing; landing
  pulled out into `land`; `hasNoGravity` respected; new `setBreaksIntoItems` and `setMaxAge` (saved). Same
  behaviour for the Cataclysm Block.
- **`FallingSpinningBlockRenderer`, gone over:** its own model cache (stale after a resource reload) gone;
  the block's rendering seed passed where the seed goes (it had been passed the light, so random texture
  variants came from the light level); the light the entity renderer is given used for block-entity and
  fluid blocks instead of one worked out with no sky light wherever the sky was not straight overhead.
- **The sound script** (scratchpad `p88_sounds.py`) lost `overload_blast`, `beam_hum`, `mend` and `clap` to a
  bad edit; recovered from the session's transcript. The chain's `impact()` shadowed the helper of the same
  name: renamed `combo_impact()`. The sounds already made were never touched.
- **Config version 11** (an older file is replaced): `kickbackCooldownTicks`, `kickCooldownTicks`,
  `burstCooldownTicks`, `overloadDebrisMax`, `overloadFormation`; `clashOverloadTicks` 200,
  `overloadCraterRadius` 4.5, `launcherCooldownTicks` 60, `smashCooldownTicks` 60. Mixins: none new.

### Twelfth round (2026-10-21, user's requests): the crystal drawn, the bolt's combos, the floor

Played the eleventh (screenshot: the formation of blocks, "a bit goofy"). Asked for: a crystal of its own,
no terrain damage and no flying blocks, growing from inside the great light in hard hits, as if shooting out
its spikes; after going off, two seconds pulsing, then imploding, then bursting outwards and ten seconds of
magic raining; waits shorter the longer the chain; a missed bolt waiting 1.5 s, not 0.5; bolt, stun, bolt a
knockback combo; the spin shot every two bolts that land, and the stun blast able to take it (bolt, bolt,
stun: a longer stun); the stun blast curved like the bolt; a firework of a bolt and a stun blast thrown at
the same moment, bigger for a bigger bolt, and an attack; a bolt in the hand punched into what is hit, harder
for a bigger one; all of it comboable; later: air combos harder (you or them in the air); the clash's beam
never nearer the ground than a block, and the tug's chevrons never pointing the view down except to pull
back; the rings speeding up sooner, the sound more intense with them; and, with screenshots of the Test
client, the spell slot moved into the middle of the hotbar, the bubble and the clash's light cutting into
the ground in first person, and the two clients looking different.

- **The crystal** (`SorceryCrystal`, client only; `Sorcery.tear`, `crater`, `formation`, `spire` and the
  debris gone, `EVENT_SCORCH` gone): grown from the clash's number, the same for everyone. Fourteen hard hits
  over the swell, quicker as it goes, each shooting out one to three hexagonal spikes at once (out past their
  length, settling back), in their colours, longer later, from the fifth some branching off earlier ones,
  the last six long ones; the heart a bipyramid growing a little each hit; each hit a crack of amethyst and
  glass, a flash, a ring, lightning to the new tips, crystal dust. Faces lit by where they face and brighter
  edge on, bright edges, a white heart up each, glints. The great light holds its white back as it swells so
  the crystal shows. Gone off, it pulsed two seconds, imploded and burst into ten seconds of magic raining;
  the thirteenth round made that a longer finale (see there). The blast's own white-out is shorter so the
  pulse shows. No blocks, no entities: `overloadTerrain`, `overloadCraterRadius`, `overloadDebrisMax`,
  `overloadFormation` gone.
- **The spin shot** every second bolt that lands (`spinStreak` 2); the next bolt goes as if swung, or the next
  stun blast instead (`MOVE_SPUN_STUN`): 1.6 times as fast and holding them 3 s (`spunStunTicks` 60).
- **The blowout** (`MOVE_BLOWOUT`): a bolt (thrown or punched) landing on something paralysed when the last two
  links were a stun blast and before it a bolt: x1.25 on the shatter, the stun burst, and them thrown 2.6 out
  and up 0.55 after the hit's pause. Bolt, bolt, spun stun, bolt is the whole of it.
- **The firework** (`Sorcery.firework`, `EnergyBoltEntity.pair`, `EVENT_FIREWORK`, `MOVE_FIREWORK`): Z while a
  bolt is held throws both (both must be ready); or a bolt and a stun blast thrown within 4 ticks of each other.
  They set off again on mirrored bows (1.6 apart at most, a wall turns them up or flat) to where the bolt was
  going, 24 blocks at most, the stun blast as fast as it must be to arrive at the same moment; the first there
  waits for the other up to 15 ticks; touching anything on the way, it goes off there. Hurts everything within
  3 blocks (6 for a full bolt) but the thrower, 6 to 16, nearer harder, thrown out; a link. Drawn as a real
  firework: a ball of stars, a ring of the stun blast's accent, a willow, lightning, twinkles after.
- **The bolt punch** (`MOVE_BOLT_PUNCH`): a hit on the Sorcery slot while a bolt is held and ready: the bolt
  spent on them, +5 to +14 by its size, thrown 1 to 2.6 along the punch, paid for and waited on as a thrown
  bolt; a bolt for the spin shots and the blowout. Drawn as the bolt bursting along the punch.
- **Waits** (`wait`, `waitShare`, `comboCooldownStep` 0.04, `comboCooldownMost` 0.5): every wait a move starts
  (bolt, stun, launcher, kickback, kicks, smash) is 4% shorter for each link of the chain, at most half; the
  bolt's never below the half second of vanilla's hurt time. The HUD's bars are told the real length, and the
  chain's panel shows CD -n%.
- **A miss** (`Sorcery.missed`): a bolt that lands on nothing living (its burst catching nobody either) or
  fades: the next bolt waits until 1.5 s after it was thrown, at least the half second after the miss.
- **Air hits** (`airComboBonus` 1.15, `airComboBothBonus` 1.3): a hit of the chain with you or them off the
  ground (not swimming, climbing or riding) lands harder; both, harder still. AIR on the panel.
- **The stun blast curves** (`stunCurveShare` 0.08, `stunCurveMax` 1.2), and two that could clash draw
  together within 3.5 blocks (`stunSeekRange`, `EnergyBoltEntity.seek`), so they still meet.
- **The clash's floor** (`clashFloor` 1, `Sorcery.floorUnder`): the meeting point never nearer the ground than
  a block; inside a block it rises out. **The tug** never points the view down to pull away; sideways instead.
- **The rings** close from 1.3 s to half a second in about twenty seconds (it took a minute), and the score
  with them (`SorceryClashGame.pace`): the bed and the rise louder and higher, and for whoever is in it a drum
  coming in after three seconds, quicker and harder, a snare past halfway, a hat near the fastest.
- **Out of the ground:** a ring of light where the bubble meets the ground (what was below the ground was left
  out too, and put back in the thirteenth round: the clipping meant was the parry ring's); the clash's light
  and the big flashes squash above the ground under them rather than being cut off by it
  (`SorceryVisuals.floorUnder`, `glow` with a floor).
- **The cooldown list** goes left of the hotbar when the spell slot is over it.
- **The two clients:** the same mods and `options.txt`; what differed was Spell Engine's
  `config/spell_engine/hud_config.json`. Spell Engine 0.15 writes Minecraft's `Vec2f` with Gson, so in the dev
  client the offsets are `x`/`y` and in a real install `field_1343`/`field_1342`: a file copied from one to the
  other loses every offset, and the slot lands in the middle of the hotbar. The Test profile's file was written
  again with the dev client's numbers under the real install's names (the broken one kept beside it,
  `.broken-2026-10-21.bak`). Never copy that file between them. `spell_power/attributes.json` also differs (the
  Test profile has one UUID for all four effects); left be. Fabric API was 0.92.12 there, 0.92.7 in dev, at the time.
- **Config version 12** (an older file is replaced): `spinStreak` 2; `spunStunSpeed`, `spunStunTicks`,
  `boltMissCooldownTicks`, `comboCooldownStep`, `comboCooldownMost`, `airComboBonus`, `airComboBothBonus`,
  `boltPunch*`, `blowout*`, `fireworks`, `firework*`, `stunCurveShare`, `stunCurveMax`, `stunSeekRange`,
  `clashFloor`; the overload's terrain settings gone. Mixins: none new.


### The environment (2026-10-21, user's request): Spell Engine 1.10, Gradle 9, dependencies cleaned up

Asked for, consulted on, then: "Go for it yeah. spell engine 1.10.10 and spell power 1.6.1", along with the
other dependencies, removing what is not needed (Arsenal and Ratatouille, maybe Lodestone) while staying
compatible with Arsenal, to make testing easier.

- **Spell Engine 1.10.10 and Spell Power 1.6.1** (both still 1.20.1, Sept/Oct 2026; Spell Engine's rewrite
  ported back). What changed for us:
  - spells are a game registry now, `data/cataclysm/spell/*.json` (was `spells/`), in the new format
    (`active.cast`, `target.type CASTER`, `cost.cooldown.duration`, schools `spell_power:arcane`/`fire`,
    particles as `id` + `batch`); every power spell `durability: 0` and `hosting_item: false`, because a cast
    otherwise wears durability off whatever is held and puts an item cooldown on it. `spell_pools/` and the
    empty `spell_assignments/` are gone.
  - the server decides what a player can cast and checks they have it: `PowerSpellSource` (new) and
    `SpellContainerSourcePowerMixin` (new, common) replace `SpellContainerSlotPowerMixin` and the merge in
    `ClientPowerSlots` (see Increment 4's notes).
  - `SpellHotbarPowerBindingMixin` now fixes the finished bar at `update`'s return (the use key's place is
    only looked at on a right-click, so a power left there would never fire on X).
  - `SpellTooltipCharacterBookMixin` targets `addSpellLines`; the cast event is `SpellEvents.SPELL_CAST`
    (`PowerSpellCasting`); cooldowns are by registry entry (`PowerSpellSource.coolingDown`/`cooldown`, used by
    Sorcery, Shapeshift, Chaos Morph); `SpellCasterEntity` is deprecated, `SpellCaster.Entity` used instead.
  - books: `SpellBooks.createAndRegister` is gone; ours are `SpellBookTrinketItem`s under the old ids, in
    the `spell_engine:spell_books` tag; the book slot is `spell/book` (was `charm/spell_book`). Trinkets is
    now a declared dependency (the books are trinket items).
  - Spell Engine and Spell Power bring TinyConfig 3.1.0 nested in their jars; our `include` of TinyConfig
    2.3.2 (never used by our code) is gone. A dev run does not read nested jars of dependencies, so the dev
    runs get it from `modLocalRuntime "maven.modrinth:tiny-config:3.1.0+1.20.1-fabric"` (first launch after
    the update: `NoClassDefFoundError: net/tiny_config/ConfigManager` in `SpellPowerMod`).
  - **Fabric Loader 0.19.5 at least, everywhere** (`fabricloader >=0.19.5` and dev `loader_version=0.19.5` then; both 0.20.1 since 2026-12-08).
    Spell Engine 1.10.10's `KeyBindingGuiScopeMixin` has its `@Redirect`'s `at` written as an array, which
    MixinExtras 0.5.4 (in Loader 0.19.3) casts to a single annotation: `ClassCastException: ArrayList cannot be
    cast to AnnotationNode` in `FactoryRedirectWrapperMixinTransformer`, "Mixin transformation of
    net.minecraft.class_304 failed", on start. Loader 0.19.5 has MixinExtras 0.5.5, which reads it as a list.
    Our own jar's redirects are single values and would run on either. The loader of a Modrinth profile is set
    in the app (the profile's settings, Installation). Its `hud_config.json` still writes `Vec2f` through Gson: the dev/real-install naming trap of the
    twelfth round still applies.
  - Only Cataclysm depends on Spell Engine in the Test and Reality Libratum profiles, so nothing else breaks.
- **Build:** Spell Engine's jars were built with Loom 1.17, and Loom refuses a dependency built with a newer
  minor version, so Loom 1.9.2 became **1.17.21**, which needs **Gradle 9.5.1** (wrapper regenerated) and a
  **Java 21 Gradle daemon** (`gradle/gradle-daemon-jvm.properties`; the game still compiles and runs on 17).
  The Kotlin plugin and stdlib were removed (no Kotlin in the project); the foojay resolver is 1.0.0. Our
  mixins are now remapped statically at build time (no refmap), as Spell Engine's are. In IntelliJ, the
  Gradle JVM must be a Java 21.
- **Dependencies:**
  - **Arsenal: optional** (`suggests`). Everything that names it is `compat/arsenal/ArsenalBridge` (the back
    slot, the weapons, the creative tab) behind `ArsenalBackSlotCompat.present()`, and
    `cataclysm.arsenal.mixins.json` (its four mixins, applied by `ArsenalMixinPlugin` only with Arsenal). The
    hurling and loyalty helpers and the Sorcery chain's panel ask `ArsenalBackSlotCompat`. Without Arsenal the
    scythes and the Spear of Divinity are the vanilla tools Arsenal builds them on (`CataclysmWeapons`: a
    hoe-like tool, a pickaxe), same damage and speed, none of Arsenal's reach, sweeps or throws; the Maligold
    Scythe keeps its touch. `BasicScytheItem` (unused) is gone.
  - **Ratatouille:** not required (it was listed and nothing used it); still compiled against because
    Arsenal's scythe is built on it, and still needed in a pack that has Arsenal.
  - **Malum: optional** (`suggests`): only a `@Pseudo` compat mixin and tag entries (all `required: false`).
  - **Lodestone: still required.** It draws Scorched Earth's charge, Bloodspark's lightning and the hurling
    trails, and holds the block forms' multiblocks; dropping it means redoing those.
  - Dev classpath: `datasync`, `reach-entity-attributes` (both nested in Arsenal's own jar) and
    `terraform-wood-api` (nothing used it) removed; Arsenal and Ratatouille are compile-only, so the dev runs
    test the no-Arsenal path (put them in `run/*/mods` to test with them); Malum only from `run/client/mods`.
- **The Test profile:** `spell_engine-0.15.12` and `spell_power-0.12.0` moved to `mods-backup-2026-10-21/`,
  `spell_engine-fabric-1.10.10+1.20.1` and `spell_power-fabric-1.6.1+1.20.1` put in their place (from Modrinth);
  Arsenal, Ratatouille, Malum and Lodestone stay there, to test with Arsenal. **Reality Libratum was not
  touched**: this build needs Fabric Loader 0.19.5 or newer, Spell Engine 1.10.10, Spell Power 1.6.1 and Trinkets
  wherever it goes.

### Thirteenth round (2026-10-21, user's requests): weapons' spells, combos for everyone, the crystal's finale

Played after the environment update ("all the tests worked"). Asked for, with screenshots: weapons showing
spells of their own on the bar ("goofy"); a weapon's ability cast with its slot's number or that slot's key
instead; nothing on the bar for an item with no ability (a steak); for sorcerers only, their weapon's spell
effects in their colours with a little pizazz, and the held weapon lighting up with the arm whenever they
cast; the parry ring clipping into things in first person (the bubble's clipping put back, its outline on the
ground kept); no bolt at all during its wait (one was held and thrown by itself when the wait ended); the
mending beams starting out of nowhere and short of the edge of a big bubble; a big bubble never struck,
since nobody could reach who was in it; enemies never inside a bubble as it goes up; the combo system for
everyone (black flashes, weaker smash downs; most of Sorcery's moves its own; Sorcery's a child of it; HUD in
the character's colours, the effects not); middle mouse to charge again, not the wheel; the crystal growing on
after going off, overlays closing in faster and faster, everyone near drawn in with their colours streaming
off them, then imploding and exploding into magic raining from high up for ten seconds, with music, light and
sound. Then: sword and shield parries for everyone on right-click; the weapon glowing on a power too; and the
Test client still unlike dev, with no first-person arm glow and the bolt in the wrong place.

- **The Test client's arm** (`PlayerEntityRendererSorceryMixin`): Entity Texture Features draws the
  first-person arm itself and cancels `renderArm` at its `setAngles` whenever the skin has ETF features, so
  the hook at its end never ran on a real account: no glow, no hand captured, the bolt at a guessed place.
  Dev's offline skin has none. The hook is now at the end of `renderRightArm`/`renderLeftArm`, reached
  however the arm was drawn, posing the arm as vanilla does first; the glow must come after the arm (drawn
  first, the arm paints over it).
- **Weapons' spells** (`SpellHotbarPowerBindingMixin`): Spell Engine numbers the bar's spells 1, 2, 3 on the
  hotbar's number keys, so a sword's ability took 2 from slot 2. Now the held weapon's first ability (its own
  container, or the main-hand source) is cast with the number of its own slot, the one key that does nothing
  while it is held; a second with right-click if free. A number that picked the slot casts nothing until let
  go (Spell Engine's own guard). The held item's plain use (a steak) gets no slot; whether the bar changed is
  counted on what is shown, or item use would wait four ticks every tick.
- **A sorcerer's weapon** (`SorceryWeaponGlow`, `HeldItemRendererSorceryMixin`): lit with the arm, as strongly
  as it glows (every cast and hit, steady while a bolt is held or the beam is out); first person and on the
  body (held to `LAST` in the world, since items draw on a fixed layer after anything drawn in between); not
  for an item with a renderer of its own. Drawn over again on the eyes layer this round, which lit its clear
  pixels too; a pixelated glint since the fourteenth (see there). Their spells' particles (`ParticleHelperSorceryMixin` on Spell Engine's `emit`, a copy
  of the look tinted; `BuffParticleSpawnerSorceryMixin` leaves status effects' alone): anything they cast,
  swing, or own (a projectile, a cloud). **The flourish** (`Sorcery.flair`, `EVENT_FLAIR`, from
  `PowerSpellCasting` for any spell not ours): a flash in the hand, a ring ahead, a fan of light swept across
  in both colours, the arm and weapon flaring, an amethyst resonance. Who has Sorcery, to a client: you by the
  effect, others by having been seen casting.
- **First person, unclipped** (`SorceryVisuals.LAYER_NEAR`, `DARK_NEAR`): the bolt in your hand and the parry's
  ring drawn with no depth test in your own view, so a wall or the ground they are pushed into no longer cuts
  them. **The bubble** goes below the ground again; the contact ring stays.
- **No bolt during its wait** (`onPrimaryDown`): refused (a fizzle since the fourteenth round); nothing held,
  nothing thrown later. **Charging** on middle mouse, held (`onMiddle`, `BUTTON_MIDDLE_DOWN`/`UP`, pick-block off
  meanwhile); the wheel charging again too since the fourteenth.
- **Mending** (`SorceryVisuals.mendHand`, `MEND_SHORT` 0.12): the beams reach to just inside the shell however
  big. Where they start was still off (above the hands on the body, and in first person from where only one
  empty hand was drawn); the fourteenth round takes it from the arms as drawn.
- **The bubble struck** (`Sorcery.BUBBLE_STRIKE`, `struckBubble`, `strikeShell`): a left-click whose aim meets
  someone else's bubble from outside, within reach (3, creative 5) and before anything else, strikes it with
  the swing's damage (as charged as it was), checked on the server (eye within 4 blocks of the shell); a mob
  after someone in it, pressed against it, strikes it once a second for its attack damage (not ranged mobs or
  creepers). Paid for and worn as any hit on it. **Kept out** (`opponent`): going up (or settling after a
  resize), it takes in no hostile mob, no mob after the holder, and nobody either of them struck in the last
  five seconds; one caught well inside is thrown out at once.
- **Combos for everyone** (`parzival.cataclysm.combat.Combo`, its own `config/cataclysm/combos.json`, the
  chain's numbers moved there from `sorcery.json`): every player's chain, linked by hits, the HUD the same
  panel and cooldown list as Sorcery's (`Combo.CHAIN`, `Combo.COOLDOWNS`, both carrying the player's own
  character colours; `SorceryCombo`, `SorceryCooldowns`). This round's moves (a black flash, a launcher and a
  smash down for everyone, drawn in Sorcery's effects in white) were reworked in the fourteenth: see there.
  **Sorcery's is a child of it**: `Sorcery.Caster` extends `Combo.Chain`,
  adopted as the player's chain, so one chain whatever links it; the link, the string, the multiplier, the
  break, the run-out and the packet are Combo's, Sorcery's runs of bolts and the clash's hold its hooks. Hits
  Sorcery does not claim are Combo's (`Sorcery.claims`, `LivingEntitySorceryMixin`).
- **The crystal's finale** (`SorceryCrystal`, `Sorcery.finales`, `FINALE_GROW_TICKS` 60,
  `FINALE_CONVERGE_TICKS` 90, `FINALE_IMPLODE_TICKS` 10; **shelved in the fourteenth round**, behind
  `Sorcery.FINALE`, off, the code kept): gone off, it grows on 30% over three seconds,
  beating; then shells of light in all its colours close in on its heart from 10 blocks out, every 14 ticks at
  first and every tick at the end, each quicker, its heart beating faster, lightning to its tips, the ground
  shaking harder; every player within 28 blocks is drawn in (the server sets their speed towards it, up to
  0.6 a tick, never nearer than 3), streams of their own colours pulled off them into it; it implodes in half
  a second, bursts (shards, waves, flash) and shoots a fountain of 420 stars about 25 blocks up, throwing
  everyone near clear, unhurt; then ten seconds of magic raining from 12 to 28 blocks up over 22 blocks round.
  **Its music** (`SorcerySounds.FINALE`, `FINALE_RAIN`, synthesised by `p120_finale_sounds.py` with
  `p88_sounds`' tools): eight seconds from the blast, a low crystalline drone growing, then a climbing tone,
  pulses from two a second to forty, ticking bells, drums closing up and the air drawn in, cut at the burst;
  then ten seconds of bells falling in A lydian over a soft pad, fading with the rain. Lights through
  LambDynamicLights up the fountain and over the rain.
- **Config:** `combos.json` version 1 (new); `sorcery.json`'s `chainWindowTicks`, `chainStep`, `chainMax`,
  `stringWindowTicks` and `stringMinTicks` are read by nothing now. Mixins: four new (the held item's glow, the
  particle tint, the status effects' exception, the swing's timing), 137.

### Fourteenth round (2026-10-21, user's requests): calculated combos, the duel by ear, the crystal set aside

Played the thirteenth ("looks really good, especially the crystal"; screenshots of the bubble and of mending
in first person). Asked for: the crystal kept thirty seconds and then just gone, nothing fancy, its finale put
aside for later; a longer wait on the shield, "very spammable"; combos in PvP "very hard to keep... spammy
even though it should be more calculated", made more doable; the bubble's ground ring floating off an edge, to
lie on the ground always; the bolt's refusal in its wait as the failed-spell effect; charging by middle mouse
or the wheel, either; the mending beams still not from the hands, and in first person two beams near the
middle of the view and one arm not even raised; a hit on a shield, even a projectile bounced, not resetting
the combo; the non-sorcery combos with far less of Sorcery's effects, no smash down for them, the crouching
hit an uppercut; Sorcery's own combos physically more powerful and far more magical, not just coloured; no
black flash (it was meant as a backstab: a hit from behind harder, especially in a combo); Parzival's combos
off the Sorcery slot white, not green and lime (on the morph slot green with white); the item glow a
pixelated enchanting glint, not a glowing square; the sword's parry in the old blocking pose, swinging into
it; sword and shield parries freezing the attacker to be hit back, knockback by damage; the duel too long (two
minutes), a sound cue to time strikes by ear, a beam bent too far snapping the clash for a lot of experience,
the view counting for more, clearer chevrons, PULL BACK/AWAY above the bar; and a missed bolt's longer wait
only when a combo was failed.

- **The crystal** (`Sorcery.FINALE` false, `CRYSTAL_HOLD_TICKS` 600): gone off, it beats twice and stands,
  still, thirty seconds, fading out over its last second. The finale (growth, overlays, the pull, the implosion,
  the fountain, the rain, its music) is all still there behind the flag.
- **The bubble**: a 3.5 s wait after it is let go of (`bubbleCooldownTicks` 70, WAIT_SHIELD on the list,
  shorter in a chain). **Its ground line** (`SorceryVisuals.groundRing`): round the shell, the ground under each
  point found and the point moved to where the shell meets it, three times over and checked; where it meets no
  ground (over a drop, into a wall) there is none. Pixels along it, flat on the ground, both ways round.
- **The bolt**: in its wait, a fizzle (sparks, hiss, burnt-out torch); charged by middle mouse held or the wheel
  a step a notch; a miss waits 1.5 s only while a chain is going (`Sorcery.missed`): no combo, nothing failed.
- **Mending's hands** (`SorceryHand.captureBody`, `bodyHand`, `view`): on a body, where the posed arm's palm is,
  from the matrix the model is drawn with (captured by `SorceryArmGlow` as it draws) taken back through the
  world's view matrix (captured before the entities); in first person (`SorceryMendingArms`,
  `HeldItemRendererSorceryAccessor`) both arms drawn as vanilla's empty arm, raised over the moment the arms go
  up, up and out from the lower corners, instead of whatever the hands hold, the beams leaving their hands
  (`SorceryHand.hand`, not drawn in towards the aim).
- **Combos, calculated** (`Combo`, `combos.json` version 2, an older file replaced):
  - only a **charged** swing (the attack indicator at 0.85, measured as `attack` begins,
    `PlayerEntityComboMixin`) is a move, links, or breaks the chain of whoever it lands on; a flail is a plain
    hit. A chain lasts 3.5 s (was 2.5), a string's hits 2 s apart.
  - a hit **blocked** (a shield, a parry, a bubble, a strike on one, a bolt turned back off it) keeps the
    striker's chain going (`Combo.keepGoing`); a bolt turned back breaks nobody's (`EnergyBoltEntity.deflected`).
  - **the backstab** (`MOVE_BACKSTAB` 21, replacing the black flash): a hit within 60 degrees of straight behind
    them, x1.2 and 0.05 more for each link, at most x1.6; on everyone's hits, Sorcery's too.
  - without Sorcery, plain moves in vanilla's particles (crits, a sweep, a puff), no Sorcery effects at all:
    **strike**, **backstab**, **kickback** (third of a string, +1.5, thrown 0.9 times how hard it was),
    **uppercut** (`MOVE_UPPERCUT` 22, crouching on the ground: +1, popped up 0.42, 3 s), **parry** and
    **counter**; no smash down, no launcher. A chain of them tops out at x1.35.
  - **the parry** (sword, right-click, 6 ticks; a shield in its first 6 ticks up; 1.5 s wait after one, 2 s
    after a miss, the shield's too now, so raising it over and over earns nothing): a hit from in front turned
    aside, a melee attacker **held** where they stand 1.25 s (`Sorcery.holdFor`, Sorcery's hold, in white) to
    be **countered** (`MOVE_COUNTER`: x1.4, thrown 0.15 a point of damage, 0.5 to 2.2; the hold let go).
    **The sword's old blocking pose** (`ComboClient`, `HeldItemRendererComboMixin`, `Combo.BLOCKING`): it swings,
    comes up across the body as before 1.9 for the parry and a moment after, and goes down; first person the
    item turned as 1.8 turned it, on the body the arm held as a shield's.
- **A sorcerer's combos** are Sorcery's on **every slot** (`Sorcery.amplify` asks whether they have it, not
  whether it is selected): in their colours, so Parzival's are green and lime on the morph slot too. Harder
  (`sorcery.json` version 13, an older file replaced): a strike +1 (`jabDamage`), kickback +3.5 thrown 2.0,
  launcher +2.5 up 0.9, the kicks x1.45 and x1.8, thrown 1.3 and 2.1; a chain of them to x2.5. More magic
  (`SorceryVisuals.sigil`): where each lands a sigil of their colours, two rings of pixels and a turning
  six-pointed star, motes spiralling off it, bigger for the bigger moves.
- **The weapon's light** (`SorceryWeaponGlow`): vanilla's held-item glint program, an equal depth test (only
  what the item drew), added as light, with **the arm's own streams** (`sorcery_arm_energy.png`), unblurred, its
  texture matrix laying one texel on each pixel of the item's sprite, running them up to its tip at the arm's
  pace and jumping them sideways every two ticks, a whole pixel at a time; tinted their colour at one of eight
  strengths (a layer each, made once). `RenderPhase.Texturing` opened in the access widener. (A pixelated band
  glint first, played: "a bit funky, and not that magical"; it and its texture are gone.)
- **Parzival's transformation, green and lime** (`MorphSwayConfig` version 17, played: "still just green and
  white"): mischief's light rays and plate lime (`#C4EE3A`, at 0.6, were a near-white pale green at 0.2), and
  its line shading from green in the middle into lime at the top and bottom instead of white (`rimEdgeColor`,
  `BandVertexConsumer`'s edge colour); chaos keeps a white edge. A file on the old defaults moves with them.
- **The duel** (`Sorcery.step`, `SorceryClashGame`):
  - its **fervour** (`clashFervour*`): after 10 s everything in it (the beams' push, the aim's pull, strikes,
    the top speed) pushes 6% harder each second, to x4.
  - the view counts for more (`clashAimPull` 0.11, was 0.05; `clashStraighten` 0.018).
  - **snapped** (`snap`): a beam bent past 50 degrees for half a second, or two minutes gone: nobody wins,
    everyone in it loses 160 experience (all they have, if less), thrown back.
  - **by ear** (`countIn`): every sigil counts itself in, two hat ticks a beat apart and a bell on its moment.
  - the chevrons bigger, four of them, lighting white and running faster while your view turns their way;
    PULL BACK / PULL AWAY above the bar.
- **Mixins**: two new (the arms' invoker, the sword's first-person turn), 139.

### Fifteenth round (2026-10-22, user's requests): character themes, more combos, a tough duel

Played the fourteenth ("everything seems to work fine"). Asked for: the transformation's rays in the
character's accent and its line in both their colours (every character with stated colours having two; the
others as they are); more combos, more satisfying, Sorcery's with them; the old spin attack as a combo in
quarter turns, each harder; the duel unpredictable still but tough, the view shaking as it is hauled; Sorcery
seen as a template for per-character themes to come; the sigil not on every hit, every third or on a hard one.

- **Themes** (`SorceryTheme`, `SorceryThemes`): each character's two colours (Rafiu, Kjenta, Valtr, Parzival,
  Scott, Katya, Grand, Axel, Ace, Mackenzie; nobody else has stated any), and the place a character's deeper
  theme will go (a subclass registered in its place). Sorcery's palettes are read from it (`paletteOf`); its
  violet is `SorceryTheme.DEFAULT`.
- **The transformation in their colours** (`MorphTransition.coloured`, sent with it; `MorphManager` from the
  changer's theme; `MorphSway.tint`/`edge`; `MorphSwayConfig.Style.lightRayRgb(int)`): the line's middle in the
  main colour shading into the accent at its edges, the rays and the plate in the accent (at the look's own
  strengths). A character without a theme keeps the look's colours (mischief's green and lime, chaos's).
- **More combos, everyone's and Sorcery's** (`Combo`, `combos.json` version 3; `Sorcery.meleeMove`,
  `sorcery.json` version 14; both files replaced): **the spin** (`MOVE_SPIN` to `MOVE_SPIN_360`, 23 to 26): turning
  on the spot one way, at least 6° a tick, counted in quarter turns (turning back starts again, so a wiggle is
  nothing; half a second still ends it), a charged hit within that a spin of 90, 180, 270 or 360, each adding more
  (1/2/3.5/5, a sorcerer's 2/3.5/5.5/8) and throwing further (0.6 to 1.7 times how hard it was; a sorcerer's 0.9
  to 2.4), a whole one throwing everyone round you as well; **the lunge** (27): a charged hit at a sprint, +1.5
  (+2.5), thrown the way you ran; **the plunge** (28): one falling on them, +1 (+2.5), driven down; **the
  juggle** (29): one on something the chain has in the air (an uppercut now leaves them hanging a moment, as
  the launcher does), kept up, less each time. Order: counter, spin, juggle, plunge, uppercut, lunge,
  kickback, strike. Plain ones in vanilla's particles and Sorcery's low impact under the big ones; a
  sorcerer's in their light (a whirl, a streak, a bolt from above, sparks thrown up). Your own big hits jolt
  your view. `quirks.SpinKnockbackHandler` is gone.
- **The sigil** only on every third link of the chain and on the hard hits (kickback, launcher, the kicks,
  shatter, counter, blowout, bolt punch, the spins of 270 and 360, plunge): the server says which
  (`Sorcery.hard`, the move event's fifth number).
- **The duel, tough** (`SorceryClient.look`): the mouse pushes the view less (0.32, was 0.45), out from the
  meeting point it resists sooner (10°, was 14), the beam pulls it back harder (0.45, was 0.3); and hauled, it
  trembles off its course as hard as it turns (up to 0.9° a frame), the screen shaking with the effort.

### Sixteenth round (2026-10-22, user's request): telekinesis, kinetic damage, the icons

Asked for: a new power, telekinesis, beside Sorcery and on the combo chain, lifting things living and blocks,
offensive and defensive, "it needs to feel powerful"; the wheel pulling what it holds closer or pushing it
away; a new kinetic damage, whoever is thrown or knocked into a wall hurt by it (any knockback, not only the
elytra's), a temporary dent for a hard one, through the wall for a harder one with the blocks round the hole
left crooked until broken and put back; soft glows on the arm and on what it holds; on Parzival's and
Kjenta's second ability slot. And the power icons redrawn in Spell Engine's style, on clear backgrounds.

- **Telekinesis** (`character.build.power.telekinesis.Telekinesis`, `telekinesis.json` version 1): Parzival's and Kjenta's
  hotbar slot index 1, after Sorcery at 0 (`PowerSlots.assign(BOOK_KEY, 1, ...)`).

  | Input, on its slot | Does |
  |---|---|
  | hold X | takes hold of what you look at within `reach` 24: anything living up to 300 max health (not the dragon or the wither; a player not in creative, `grabPlayers`), an item, TNT, a falling block, a minecart, a boat; else the block looked at, lifted out of the world (no block entity, no fluid, breakable, up to obsidian's hardness, `maxLiftHardness`; where you may build). Held where you look as far off as it was, drawn there on a spring (`spring` 0.45, fastest `followSpeed` 2.8 a tick over the square root of its size, a player 1, at most a third again; both raised in the seventeenth so a sweep can throw through a wall) |
  | let go of X | it goes on as it was going (since the seventeenth; it was a flick of the view, scaled): 0.3 a tick or more (`releaseMin`) is a throw, slower it drops. A throw links `MOVE_TK_THROW` |
  | the wheel, holding | closer or further, a block a notch (`scrollStep`), from 1.8 to the reach |
  | Z, holding | hurled the way you look: 2.6 a tick over the square root of its size, a block 3.0 (`MOVE_TK_HURL`) |
  | middle mouse, holding | slammed down at 2.6 a tick (`MOVE_TK_SLAM`) |
  | Z, holding nothing | the push: everything within 8 blocks and 50 degrees of your look thrown away (harder nearer, lighter things further), projectiles turned back as yours; a 1.5 s wait (`MOVE_TK_PUSH` if anything living was) |
  | hold right-click | the barrier: projectiles coming at you within 6 blocks and 60 degrees stopped dead in the air (gravity and a fireball's drive held), anyone rushing you slowed; let go and everything stopped is flung back the way you look at 2.2 a tick, as yours |

  Whatever is swung fast (0.8 a tick) into anyone else strikes them, 4 for each block a tick, times the
  chain (`MOVE_TK_CRASH`); a held thing counts as in the air for everyone's juggles (`Sorcery.juggled`). A held
  player struggles free (the seventeenth's minigame; it was four jumps) and is let go after 8 s anyway. Off its
  slot (to Sorcery, to blast what is held) it stays held 3 s (`offSlotTicks`). Paid in experience, then hunger
  (food above 6), never health: in bars of the experience bar since the seventeenth (it was points; see there).
  The sword's right-click parry is not on its slot.
- **A lifted block** (`LiftedBlockEntity`, `cataclysm:lifted_block`, tracked every tick): held, weightless,
  in its lifter's colour; thrown, it falls, tumbling. Into anything living at 0.5 a tick it strikes (kinetic,
  4 plus the block's hardness for each block a tick, times the thrower's chain) and throws them on; into a
  wall it dents it or goes through as a body does and bounces off what stands (since the seventeenth; it
  shattered into its drops), glass shattering; come to rest, it is the block again where it lies, or its
  drops. Read back from a save, it falls. Its physics and drawing were redone in the seventeenth (see there).
- **Kinetic damage** (`combat.kinetic.Kinetics`, `kinetics.json` version 1, damage type `cataclysm:kinetic`,
  armour counts): anything living sent flying (knockback, `LivingEntityKineticMixin`; Sorcery's throws;
  telekinesis), within 2 s, and stopped dead by a wall or ceiling (or the ground, only when telekinesis threw
  it) at 0.6 a tick or more: 7 for each block a tick past that, at most 24, times the sender's chain,
  credited to them (`MOVE_KINETIC_IMPACT`, "WALL SPLAT!"). Seen round every move (`EntityKineticMixin`): the
  server sees its mobs; a player's own client sees them, tells the server (`kinetic_impact`, at most 5 a
  tick), and the server takes it only from someone it knows was sent flying. The elytra's own is vanilla's.
  One hurt per body per 6 ticks. Never kills a god (`GodAbility.modifyKineticDamage`, since the seventeenth:
  at half a heart, nothing at all; asked for). Since the seventeenth a paralysed body shatters against it
  (Sorcery's shatter, as much harder), and one filled with power goes off.
- **The wall** (`Kinetics.terrain`; `terrain` false turns all of it off): from 1.1 a tick, **a dent**: the
  blocks struck pushed in and tilted, the ring round them a little, for 8 s, then back (`CrookedBlock`, a
  block entity holding the original, drawn by `CrookedBlockRenderer`; a dent struck again goes deeper). From
  2.1 a tick, where everything struck is no harder than 3 (`breakHardness`, deepslate): **through**, the body
  carried on, and round the hole crooked for good. (The seventeenth made the dent wider and ragged, through only a
  wall one block thick, and the blocks knocked out flying on as blocks instead of dropping: see there.) A
  crooked block breaks as the block it was, drops what it would (with the right tool), picks as it, and only
  what is put back in its place is on the grid again. Only whole solid cubes without a block entity are
  crooked, up to obsidian (`crookHardness`).
- **Drawn** (`TelekinesisVisuals`, in Sorcery's pass at `WorldRenderEvents.LAST`; `TelekinesisClient` keeps
  everyone's state from `telekinesis_state`, told again every 2 s for whoever comes near, and draws the
  moments from `telekinesis_event`): in voxels and pixels since the seventeenth (see there; it was waving
  strands of light and a soft glow); the barrier a rippling disc before you; a flash where
  something is taken hold of, rings thrown off a throw, a streak for a hurl, a strike down for a slam, rings
  rolling out along the push with sparks in a cone. The arm glows softly (`SorceryArmGlow`, the brighter of
  Sorcery's and telekinesis's, telekinesis breathing rather than crackling); on the body the holding arm
  reaches out trembling, both palms out behind the barrier (Sorcery's pose wins over it). A lifted block
  sways held and tumbles thrown (`LiftedBlockRenderer`). Your own impacts jolt your view.
- **Input**: right-click is taken on its slot as on Sorcery's (`SorceryClient.claimsUse`) and let go on a
  change of slot; the wheel and middle mouse only while holding something on its slot.
- **Sounds** (`sounds/kinetic`, synthesised by `p160_kinetic_sounds.py` with the Sorcery tools): three body
  impacts, the grab, a 3 s hold loop (following what is held, its pitch with its speed), the throw, the push.
- **The icons** (`textures/spell/*.png`, painted by `p161_icons.py` and `p162_paint.py`): Sorcery's bolt, the
  new telekinesis (a stone held in brackets of force over its shadow), Shapeshift's split head, Chaos Morph's
  body coming apart, the form selector's four heads; 16 by 16 now (they were 18, drawn into the bar's 16),
  clear round the subject, no square behind it, a rim of the darkest shade instead of a black line, lit from
  the top left, in greys on `PowerIconColour`'s ramp (0.62 the character's colour). Scorched Earth had no icon
  at all (a missing texture on Grand's bar): its own now (`p164_scorched.py`), flames rising off scorched,
  cracked ground, baked in fire's colours, as Grand's slot has no colour to tint it with.
- **Mixins**: two new, common (`combat.EntityKineticMixin`, `combat.LivingEntityKineticMixin`), 141.

### Seventeenth round (2026-10-23, user's requests): telekinesis played and taken further, combos of combos

Played the sixteenth. Asked for: the crooked pattern more random and wider; let go of, what telekinesis holds
going on as fast as it was swept ("possibly launching through" a wall); the visuals more Minecraft-like and
pixelly, as Sorcery's are; the blocks' physics better ("they like to glide over the ground"), and their shading
("the shadows on the blocks look a bit weird"); a wall two blocks thick or more dented deeper rather than broken;
telekinesis and Sorcery together ("having both powers simultaneously activates extra abilities or combos");
combos made of combos. Answers: the slot is right; walls never kill gods; broken-through blocks become physics
blocks, not drops; escaping a hold harder, "maybe a mini minigame"; the experience to go down smoothly, and "the
more xp you have" the more it takes, "so no matter what level, your xp goes down the same"; Grand later (his own
theme).

- **Let go, it goes on** (`Telekinesis.onPrimary`): the velocity it has (0.3 a tick or more a throw); held
  things follow faster (`followSpeed` 2.8, `spring` 0.45, lighter things at most a third faster again), so a
  hard sweep throws through a one-block wall.
- **Experience by the bar** (`Telekinesis.pay`, `telekinesis.json` version 2, the old file replaced): every cost a
  share of the experience bar, a bar being a level's worth of points at your level (more points the higher you
  are, so the bar falls as fast at any level), taken a little every tick for holding (0.2 a second) and the
  barrier (0.25 a second, 0.1 to raise), 0.1 to take hold, 0.25 a hurl, slam or push; on down through the levels
  as each runs out, the bar sent at once; with none, hunger (`hungerPerBar` 6 of exhaustion), above six food.
- **The struggle** (`TelekinesisStruggle`, client; `telekinesis_struggle` C2S): held, BREAK FREE! under the
  crosshair, a key shown (forward, back, left, right or jump, as bound) and a bar of 12 segments in the captor's
  colour; the right key a step and the next key, the wrong one a step back and half a second locked out, red
  and shaking; the hold wears 2 a second off. The server counts the right keys (no closer than 2 ticks) and lets
  go at 12 (`struggleNeeded`, `struggleDecayPerSecond`); 8 s at most (`playerHoldTicks`). Freed, a burst.
- **With Sorcery** (`Telekinesis.fuse`, from `Sorcery.landed`; `boltStruck` from `EnergyBoltEntity`), on what
  your telekinesis holds (it stays held 3 s off its slot) or a block lying loose:
  - a bolt into it: **INFUSE** (`MOVE_TKS_INFUSE`, 36), filled with your power for 6 s, up to three bolts; it
    goes off the next time it strikes anything (a wall, the ground thrown, someone swung into, a block's blow):
    **DETONATE** (37), 8 times 1.5 for each bolt more and the chain, 3.5 blocks round (more filled, wider),
    everything thrown out and up, you spared, a lifted block thrown up whole;
  - a stun blast into it: **SUSPEND** (38), let go and hung in the air where it is for 3 s, bobbing (in the air
    for juggles); taken hold of again, it is yours;
  - any other Sorcery hit on it, held or hung: **HOME RUN** (39), out of the grip, far, the way you look (2.6 a
    tick over the square root of its size), thrown (walls and the ground hurt).
  The four are hard moves (a sigil each). Its marks (`telekinesis_mark`) are shown as an aura since the
  nineteenth: filled, it glows and fogs in the infuser's colours, brighter for each bolt, sparks crackling off it;
  hung, the same (there were a field, whirling cubes and pixel rings).
- **Combos made of combos** (`Combo.FINISHERS`, everyone's): the chain remembers its last six moves; when the
  last few are one of these, in order with nothing between, it is a **finisher**: a burst where its last link
  landed (`finisherDamage` 5 times its weight and the chain, 3 blocks round, half to the others there, all thrown
  out and up; kinetic), the chain a good deal harder after (`finisherPower` 0.5), its name in a banner over the
  chain's panel with a chord and a jolt, and everyone near shown a flash, rings, a strike of light, a sigil and a
  spray of pixels (`combo_finisher`). Then the next is made of the links after it. In `combos.json` (new values,
  the file kept).

  | Finisher | Links, in order | Weight |
  |---|---|---|
  | SKYFALL | launcher or uppercut; a juggle, air bolt, rising kick, throw or suspend; a smash, plunge, slam, sky kick or sky bolt | 1.2 |
  | PINBALL | a throw of any kind (a telekinetic throw or hurl, home run, kickback, lunge, the big spins, counter, blowout, bolt punch, push, crash); a wall; again a throw; again a wall | 1.4 |
  | METEOR | infuse; a hurl, slam, throw or home run; a wall or crash, or not; detonate | 1.5 |
  | GRAND SLAM | suspend; home run; a wall | 1.5 |
  | ICEBREAKER | a stun blast; a hurl, throw, slam, kickback, lunge, shatter or big spin; a wall | 1.3 |
  | RICOCHET | a throw, hurl, kickback, lunge or home run; a wall; a bolt of any kind | 1.2 |
  | AMBUSH | a backstab; a throw of any kind; a wall | 1.2 |
  | JUGGLER | three juggles | 1.0 |
  | WHIRLWIND | a spin of 270 or 360; another, or the push | 1.0 |
  | PAYBACK | a parry; the counter | 0.8 |

  Non-sorcerers have SKYFALL, PINBALL, AMBUSH, JUGGLER and PAYBACK from the moves anyone has. A link now says
  what it landed on (`Combo.aim`, `Combo.link(chain, move, victim)`) for the burst to go off there.
- **The wall** (`Kinetics.terrain`, `kinetics.json` version 2, the old file replaced): a dent is a ragged patch,
  wider the harder (1.3 to 3.4 blocks, `dentRadiusMin`/`Max`), every block in it pushed in less and tilted less
  the further out, each its own way and a little sideways, not every one taken; only blocks with open air in
  front. A wall with a whole solid block behind the one struck never gives: it is dented deeper (up to half a
  block, `thickDentDepth`). Through (one block thick): the blocks struck knocked out with the crack of them and
  flung on as blocks of their own (`LiftedBlockEntity.debris`: no drops; they do not strike the body that broke
  them out), the edge round the hole ragged (1.6 to 3.2 blocks) and crooked for good, a few of its blocks
  knocked loose and flung too (`looseChance`).
- **The blocks' physics** (`LiftedBlockEntity`): gravity 0.04 and air drag 0.98 as a falling block's; on the
  ground half its slide gone each tick, so it grinds to a stop; a bounce off a wall it struck (0.3) and off the
  ground it fell onto hard (0.28), with the block's own hit and fall sounds; at rest 8 ticks it is the block again,
  where it lies or just above, waiting while anyone stands there. Into a wall hard it dents it or goes through as
  a body does (glass shatters). Punched, knocked the way it was punched; the push and explosions throw it; held,
  its holder's swing strikes for it (it no longer strikes twice). Tracked `SUSPENDED` beside `HELD`.
- **The blocks drawn** (`LiftedBlockRenderer`): lit as entities are, one light and faces shaded by which way they
  look, with `renderBlockAsEntity` (it was the terrain's shading of the place it passed through, the world's
  shadows on it); turned by the client's own tumble (`pitch`, `roll`): in the air end over end as fast as it
  goes, each its own way; held or at rest it steadies and turns upright, so it lies as the block it becomes.
- **In pixels** (`TelekinesisVisuals`): drawn so until the nineteenth round, which replaced it with an aura and a
  fog (see there): a stream of little cubes from the hand to what was held, cubes circling it, a box of light round
  it (out in the eighteenth), a turning cube at the hand, the barrier a disc of pixels with cubes round its rim, the
  moments in pixel rings and bits.
- **Gods** (`GodAbility.modifyKineticDamage`): kinetic damage never takes them below half a heart, however often.
- **Mixins**: none new, 141.

### Eighteenth round (2026-11-06, user's report): a crash, the box, blocks set aside

Played the seventeenth on the dev client: it crashed; telekinesis "feels powerful", though the user is not sure
of its look; "the big box around a lifted entity is a bit much"; "the block telekinesis still feels very wonky",
to be put aside and built again on the user's Sable backport.

- **The crash** (both crash reports of 2026-10-23, the server's tick): something filled with power whose time ran
  out had its entry read after it was taken out of the map (`Telekinesis.infusions`; an `IdentityHashMap`'s entry
  is dead once removed). Read before removing now.
- **No box**: the field round what is held is gone, and from what is filled with power and what hangs in the air;
  what is held has a few pixels drifting up off it instead, beside the cubes circling it (both gone in the
  nineteenth). `SorceryVisuals.field` went with it.
- **Blocks set aside**: `liftBlocks` (`telekinesis.json`, off; a new value, the file kept): X on a block does
  nothing, and blocks flying loose cannot be taken hold of. The blocks a wall broken through throws still fly.
  The spell's description no longer offers blocks.

### Nineteenth round (2026-11-06, user's request): felt, not seen

"Keep the wall debris for now, and for the telekinesis, you shouldn't have to see a line between persons, the
telekinesis shouldn't be overly visual, but it should be felt, for the opponent and yourself. Obviously the wrist
should still glow, and maybe the opponent affected should also have a similar glow, and a sort of magic fog around
them, like it's not really the object itself, but the aura of the entity you're picking up."

- **No line**: the stream of cubes from the hand, the cubes circling what is held, the pixels off it and the cube at
  the hand are gone. The holding arm glows as it did.
- **The aura** (`TelekinesisVisuals.Aura`): anything held, hung in the air or filled with power has one, in its
  holder's colours (filled, the infuser's, brighter for each bolt); up quickly, flaring as it is taken hold of, and
  dying away slowly once let go.
  - **Its glow** (`TelekinesisAura`, a feature of every living thing's renderer): its own model drawn again a little
    bigger (1.06, round its middle) in the arm's streams of light (`SorceryArmGlow.swirl`, the arm's buffer for
    anything), lit by itself, breathing slowly. Under a shader pack, on the eyes layer as the arm's is. Its streams
    run on down the same columns, calm, unless its holder's style has lightning (2026-12-13: "teleknisis still has
    some lighting too"), when they jump about as they did; hung in the air or filled with power, it is always calm.
  - **Its fog**: wisps shed round it each tick (more for something bigger), stirred round it slowly, rising a
    little, loose in the world so they trail behind it as it is swung; each a camera-facing puff cut into pixels
    two of a block's across, thickest in the middle, each cell churning in its own time; faint alone, thick where
    many overlap. None right in your eyes (your own, held, in first person). At most 700.
  - Filled with power, Sorcery's sparks still crackle off it.
- **The barrier**: a haze of the same fog standing before you, rippling out from its middle (the disc of pixels and
  the cubes round it gone); fainter from behind your own eyes.
- **Its moments in fog**: taking hold draws the fog in onto it; a throw sheds it behind; a hurl is a gust going with
  it; a slam drives it down and out; the push a gust rolling out ahead, widening; hanging in the air spreads it
  round, slowly; breaking free tears it off. Sorcery's own (filling with power, going off, the home run) keep
  Sorcery's light.
- **Felt** (`TelekinesisFeel`, new): holding, taking hold jolts you and narrows the view a moment; a tremor of strain
  while you hold, worse for something heavier; the view a little narrowed (2.5%); a thin haze of your colour in the
  corners of your sight; a hurl, slam, push or fling kicks back, the view punching out. Held: the grab jolts you hard
  and the view closes in; a fog of your captor's colour creeps in round the edges of your sight in pixels (the
  HUD's, 8 across), churning; the world trembles; your heart pounds (the warden's heartbeat, quiet), faster the
  longer you are held, the view throbbing with each beat; let go, it clears; thrown, the view stretches with how fast
  you fly (up to a fifth wider). Pushed, a jolt; near something going off, a jolt, less further away.
- **The view** (`AbstractClientPlayerMorphMixin`, a new handler on the existing mixin): telekinesis's multiplier put
  into `getFovMultiplier` as it goes into vanilla's last step, so the "FOV effects" setting scales it as it does the
  game's own; not at a return, for the reason written there (Camera Utils).
- **Mixins**: none new.

### Twentieth round (2026-12-06, user's requests): the beam of one's own, levels as strength, clashes of beams

Asked for: another way to the beam than a clash, and a hard one: X and Z held together to charge it ("you can let go
of the buttons, pressing z still cancels it"), and also as the finisher of a long chain; "needs 100 levels instead,
then drain. it can go down to zero. the lower your levels the weaker your powers are"; a beam parried becomes a beam
clash, without charging one of your own; X and Z join a clash, up to four, and "a 5th makes it go wrong"; "people from
outside shouldn't be able to touch you during such a duel"; Z only the stun blast. Built the same day and
compile-checked outside Gradle (javac against the project's classpath); not run in a client.

- **The keys** (`Sorcery.beamKeys`, `fireworkNow`): X holds a bolt as before. Z with it no longer throws the firework
  at once: either key let go of within `beamTapTicks` (6), and it is the firework as before, a tap's worth later; both
  held on past that, and the bolt in the hand becomes the beam's charge, `beamChargeTicks` (40) long, the bolt
  swelling, the caster all but rooted (`beamChargeSlow` 0.9), a beacon and the warden's charge rising. Either key let
  go of, a hit taken, a stun or a burnout breaks the charge: a fizzle, and that bolt is gone. Z first and X after
  works too (its stun blast has gone by then). With a chain of `beamChainLinks` (10) or more going, the beam comes out
  at once with no charge: the chain's finisher.
- **What it costs**: `beamLevels` (100) levels to start (none in creative). Short of them, a fizzle and "The beam takes
  100 levels" over the hotbar, and the bolt stays in the hand. Out, it drains `beamLevelsPerSecond` (5) levels a
  second at what a level is worth where you are (`drainLevels`), so a hundred last twenty seconds, weaker as they go;
  at nothing it goes out and you burn out. Never paid in hunger or health.
- **The beam** (`startBeam`, `beamStep`): a clash of one (`Clash.solo`), its point the beam's tip, so every client
  draws it as a clash's beam already is (with a smaller light where it strikes, `SorceryVisuals.clashLight` 0.4 the
  size). It reaches out `beamReachPerTick` (4) blocks a tick up to `beamRange` (50; 40 until 2026-12-08), to the first block or living
  thing in its way, its tip a moment behind the aim (`beamFollow` 0.6). Every `beamHitTicks` (10) it hurts what it is
  on, `beamDamage` 5 as `cataclysm:sorcery` (through `amplify`, so the chain and your levels count, and each hit is a
  link, `MOVE_BEAM`), and pushes it along (`beamPush` 0.25; since 2026-12-07 locked on whom it was used on, pinning
  them, a 0.06 nudge: see that day's section). Once out, the keys can be let go of; Z pressed again puts
  it out (`breakOff`). It is aimed freely (locked on since 2026-12-07): the heavy view, the slick ground and the drag are a clash's only
  (`SorceryClient.look`, `slip`, `feel`, a steady shake instead). You are slowed as in a clash (`beamSlow`), and
  nothing else of Sorcery casts while it is out.
- **Clashes are made of beams** (`meets`, `parriedInto`): two beams passing within `beamClashDistance` (1) of each
  other lock in a clash where they cross; a beam reaching a clash (its light, or any of its beams, within
  `clashJoinRange`) joins it, the fifth setting it off as before; a beam striking someone with a parry open
  (right-click), on Sorcery and free, locks the two in a clash `beamParryMeet` (0.6) of the way from the beam's caster
  to them, with no charge and no levels needed. From there it is the clash as it was: its cost in points, the tug,
  the strikes, Z to let go, the winner's beam going on into whoever lets go or loses.
- **Z is the stun blast, and only that**: two stun blasts no longer clash, and one thrown into a clash no longer
  joins it; `stunBlastsClash` (off) brings both back. It no longer reaches the raid captains: they answer beams only
  (2026-12-08, "Make it beams only").
- **Nobody outside a duel can touch you** (`allowDamage`): in a clash of two or more, no attack lands on you from
  anyone not in it (mobs, players, their projectiles); those in it can still hit each other.
- **The lower your levels, the weaker your powers** (`PowerStrength`, new, in `character/build/power`, with its own
  `config/cataclysm/power_strength.json`): full strength at `fullStrengthLevel` (100) and above, down to
  `strengthAtZero` (0.5) with no levels, square-rooted so the first levels count most (level 10 is 0.66, 30 is 0.77,
  60 is 0.89). In Sorcery: everything it deals as its own damage, in `amplify` (bolts, stun blasts, the beam, the
  smash, the burst, the counter); of a sorcerer's hit only what Sorcery adds to it; how hard each beam pushes in a
  clash, and each strike; a clash's beam landing. Echoes and mobs are always at full strength.
- **The echoes**: `/sorcery spar` throws its beam one shot in three now, for `echoBeamTicks` (60), `echoBeamDamage`
  2, kept on you: parry it or answer it with your own to clash. `/sorcery brawl`: join it with your beam.
- **Config**: new values, the file kept: `stunBlastsClash`, `beamTapTicks`, `beamChargeTicks`, `beamChargeSlow`,
  `beamChainLinks`, `beamLevels`, `beamLevelsPerSecond`, `beamRange`, `beamReachPerTick`, `beamFollow`,
  `beamHitTicks`, `beamDamage`, `beamPush`, `echoBeamDamage`, `echoBeamTicks`, `beamClashDistance`, `beamParryMeet`.
  Mixins: none new.

### 2026-12-07 (user's requests): the beam on someone, locked on and pinning, its kills, letting go of a clash; Sorcery made plain

Built the same day, in two rounds; compile-checked, not played.

- **It needs someone living to strike** ("for the beam, there has to be a living entity to use it on, if that entity
  dies the beam does too"; asked which beam: "the sorcery one"). When the charge begins and again when the beam comes
  out, the first living thing along your look within `beamRange` (`Sorcery.beamTarget`: from the eyes, short of any
  block, each thing counted `beamAimMargin` (0.5) bigger all round; not a spectator, not an armour stand unless it is
  an echo). Nobody when the charge would begin: a fizzle and "The beam needs someone to strike" over the hotbar, and
  the bolt stays in the hand. Nobody when it would come out: the same, and the charged bolt is gone. If your look
  slipped off them while it charged, it still comes out on whom it began on, if they are alive, in range and in
  sight. An echo's beam is on whoever it faces (one that came out on nobody follows its look, as before).
- **Locked on, and pinning** ("lock it onto the target and have the target be stuck in palce so theres no knockback,
  just push them abck ever so slightly"): once out it goes to whom it was used on (`Clash.target`) wherever you look,
  stopping at a block or anyone in between. Whatever living thing it is on is **pinned** (`SorceryEffects.PINNED`,
  `cataclysm:pinned`, renewed every few ticks while it is on them, gone 6 ticks after): movement speed to nothing,
  knockback resistance full, and on a player's own client no walking and no jumping (`SorceryClient.lockInput`); free to
  look round, sneak and fight back, so a parry still turns it into a clash. A mob stops where it was going. Each hit
  nudges them back along the beam by `beamPush` (0.06 blocks a tick of speed, level; it was a 0.25 shove up). It goes
  out when whom it was used on is gone or further than `beamRange` (50) from your hand.
- **Its kills go up in the pillar** ("give your own beam the pillar on a kill. like when any of the beams kill"):
  anyone your own beam kills gets `EVENT_OBLITERATED` (the pillar, the body to pixels, in your colours) and the
  clash-loss sounds a little softer, as a clash's beam's kills do. **Any kill ends the beam** ("any kill should end
  it"), whoever it was.
- **Sorcery made plain** ("make the current sorcery style pretty basic, right now it has like the sigils, or the star
  symbol, try to remove that for now since its not really lore fitting, and doesnt fit any character right now"): the
  sigil on hard hits of the chain and on a combo's finisher (two rings of pixels and a six-pointed star), the sigil on
  a telekinesis detonation, and the runes at the heart of the clash's circles are off, kept as a style's trait
  (`PowerStyle.sigils`) nobody has yet. The circles themselves stay: they are the clash's game.
- **Letting go of a clash** with the winner's beam pointed a block or more off you strikes past you (`strikesPast`,
  `letGoMissMargin`): see the "Z, in a clash" row above.
- **Reach 50** (2026-12-08: "make it 50 blocks instead", of 40): how far it comes out, how far it reaches and how far
  whom it is on can get before it goes out.
- **Sounds in the style of whose power they are** (2026-12-08: "make them follow their hitter"): `Sorcery.play(whose,
  at, ...)` and `Sorcery.sound(whose, world, at, ...)` play at a person or a point in whose style's voice. A hit's
  sounds (the chain's moves, their impact, a shatter, a parry answered), a hold, a stun, a kill, the beam, a clash's
  beam landing on whoever lost, a landing from a smash, a dive's spike, a bubble's burst, a bolt's burst, its firework,
  a bolt meeting a projectile: the hitter's, caster's or thrower's, wherever heard. A wall shattering someone
  paralysed: whoever paralysed them (`STUNNED_BY`). What a clash itself makes (forming, its struggle, breaking off, its
  blast) and two bolts meeting are more than one sorcerer's, so nobody's: as they are.
- **The charge follows theirs** (2026-12-08: "if someone is readying their beam.clash or tries to attack yoi with one,
  ur cool down should follow that of the enemy, so the beams clash and activate at the same time"): charging a beam
  at someone charging theirs at you, yours counts from whichever of you began first (`Sorcery.follow`;
  `Caster.beamFollowing`, `beamOwnStart`), so both are full on the same tick, go out together and clash. Aimed away
  from them, yours counts from your own start again; two following each other cannot happen (one leads). Charging at
  someone whose beam is already out on you, yours goes out at once (`beamOn`) and meets it. The Illusioner Captain
  readies his along with yours and answers it, and the Duskbinder's ward takes it into its channel (see the Illager
  RTS section).
- Config: `beamAimMargin`, new; version 15 (`beamPush` 0.25 to 0.06), version 16 (2026-12-08, `beamRange` 40 to
  50), an older file replaced ("u can do new config versions, the mod isnt being used anyway, and its better for
  testing"). A status effect, `cataclysm:pinned` (icon
  `textures/mob_effect/pinned.png`, a beam pinning down onto a line; "Pinned"). Mixins: none new.

### 2026-12-12 (user's requests): the stun holds them still, the beam on Z alone, Sorcery without lightning

Asked after testing Sorcery: "whilst testing sorcery, inoticed that the stunning of an entity doesnt remove falling,
like it shoudl lock them in place, even the camera, so u can do like air combos. cause shift hitting somthing launches
it in the air, throw a stun blast, and then a energy blast, and u have a relaly nice unqiue combo. also try to remove
as much of the lighting or electricity effects on the default sorcery effects, i feel as if they dont entirely fit.
also for the beam attack, make it that u only have to hold Z instead of X and Z." Built the same day; compiled,
deployed, checked in the probe client (below); not played.

- **The stun holds them still** (`Sorcery.heldStill`, from `LivingEntitySorceryMixin` at the head of `travel`, in its
  place, wherever the body is moved: the server for mobs, a player's own client for them). Paralysed, nothing pulls
  them down, and whatever was moving them keeps only `STUN_DRAG` (0.4) of itself each tick, so a launcher's lift or a
  blow's shove dies away within a few ticks (a shove of a block a tick carries them a block and two-thirds in all).
  Launched by a crouching hit and then stunned, they hang where the stun caught them until it runs out (1.5 s, 3 s for
  a spun stun blast), then fall; a Sorcery hit on them shatters the stun as before and throws them on. The view was
  locked already (a player's mouse turns nothing while stunned, `SorceryClient.look`; a mob is kept turned as it was
  struck, `Sorcery.stuns`). The ice is gone: `Sorcery.slipperiness` no longer makes a paralysed body's ground ice, so
  the parry's stun answer throws them back a little way and holds them there instead of sliding them on (until
  2026-12-13, when that answer slides them far again; and a flier plummets: see that round). The chain's
  juggle no longer lifts a paralysed mob it has in the air. **A player hanging stunned is not flying**:
  `ServerPlayNetworkHandlerSorceryMixin` (new) clears vanilla's floating mark after each move they send while
  stunned, so a server without flight allowed does not kick them after four seconds off the ground (a launcher's rise
  and a spun stun come near it).
- **The beam on Z alone.** Able to bring the beam out (`beamLevels`, 100, or creative; not paralysed, burnt out or
  diving), Z down waits (`Caster.zPending`): let go of within `beamTapTicks` (6 ticks), it was a tap, and the stun
  blast goes then (`stunOnZ`); held on past it, `Sorcery.beamFromZ` brings a bolt up in the hand and charges it into
  the beam exactly as X and Z together did (rooted, the charge following theirs, the chain's finisher at once), and
  letting go of Z breaks the charge. X has no say in a charge Z began alone (`Caster.beamByZ`). Held with nobody along
  the look to strike: "The beam needs someone to strike" over the hotbar, and the stun blast it would have been. Not
  able to (too few levels), Z is the stun blast on the press, as before. X and Z held together still works, and Z
  pressed while a bolt is held is still the firework if either comes up at once; X pressed while Z waits counts as Z
  having come with the bolt. The spell's description says so (`en_us.json`, which also no longer says two stun blasts
  make a clash). `CaptainBeamIntegrationGameTest.stunBlastsAndCaptainsBehindCoverNeverDuel` presses and lets go of Z
  now, its caster having 400 levels.
- **Sorcery without lightning.** A style's trait, `PowerStyle.lightning`, off plainly, and nobody's style sets it (see
  the traits table under Power styles). Whose an effect is decides: `SorceryVisuals.electric(id)` for what is drawn
  every frame (a beam, an arm, a tether, a bolt and its trail by its thrower, a clash by anyone in it, a lash by its
  winner), and for what a moment the server tells of makes (strikes, the stun's mark, a statue), whoever it is of or
  the other in it, set round `SorceryClient.event` (`SorceryVisuals.forMoment`, `electricNow`). Drawn calm, plainly:
  - the beam waves smoothly with no zig-zag, glows steadily, and its thread winds slowly round it as a helix; buckling
    in the tug, it dims and throws no arcs; its branches near the tip are soft wisps (`SorceryVisuals.wisp`) that hold
    on for 12 to 23 ticks rather than 3 to 7;
  - the parry's answer owed is a tether of two wisps; the mending beams keep their glow and white heart, no forks;
  - the casting arm: no arcs along it; its glow (`SorceryArmGlow`) no longer jumps columns every two ticks or flickers
    every tick, it runs on down the same columns and breathes;
  - a clash's light: no arcs thrown off it, no lightning at the ground as it swells, no lightning from a joiner's or
    striker's hand or into the loser (the lash keeps its glow), and the crystal of five sends none to its tips;
  - the stun blast: no lightning across it, and a thin ribbon behind it instead of a crackle; the paralysed have seven
    motes of light hanging still round them, glinting, inside the turning broken ring, instead of forks crawling over
    them; a body a stun blast killed freezes and shatters with no lightning over it;
  - the strikes every other moment threw (fireworks, kills, the parry's answers, the chain's moves, a smash's
    landing, an overload) are left out; their flashes, rings, waves and bits stay.
  What other powers make with Sorcery's strokes (`SorceryStrokes`: the Illagers' Duskbinder and Beast moments) and the
  Duskbinder ward's beams (`drawAnchoredBeams`) are drawn as they were; so are Telekinesis's arm glow and aura (its
  aura calm since 2026-12-13). The sounds were unchanged, lightning's crack and thunder among them (gone since
  2026-12-13).
- **Checked in the probe client** (`run/claude-visual`, ETF 7.2.8, at night, two runs; no errors from the mod): a
  zombie thrown up and stunned four blocks up, already falling at 0.36 a tick, came to rest 0.6 blocks lower within
  12 ticks and hung there until the stun ran out, then fell. At 400 levels Z held past 6 ticks became the charge
  (`beamByZ`), and the beam came out on the zombie 40 ticks later and stayed on it with the view turned 62 degrees off
  it; letting go of Z then left it on, as with X and Z. A 2-tick tap of Z threw the stun blast as Z came up, and it
  paralysed the zombie 6 ticks later. Seen side-on, the beam is smooth, its thread winding slowly round it, no forks;
  the paralysed zombie has its ring and still motes, nothing crawling over it.
- Config: unchanged. Mixins: one new, `ServerPlayNetworkHandlerSorceryMixin` (common), and `LivingEntitySorceryMixin`
  gained the `travel` hook: 191 (see the Mixin Count Summary).

### 2026-12-13 (user's requests): fliers plummet and crash, the riposte's slide, no lightning sounds

Asked after the round before: "yes remove the sounds too, also teleknisis still has some lighting too i noticed, also
i wanted to ask what the right click action on the telekenisis power does, cause right now its just a sort of barrier
that doesnt act like a barrier. and instead that the flying mobs get stuck in the air, make them when theyere stunned
plummet towards the ground in the time that their stunned, also do thsi for players flying with an elytra for example,
and even some do a barrel rol compat with that, it needs to feel and look dramatic for both parties when a flyer
crashes into the ground, or plummet." And of the last round's choices: "4. make it the combo pus hback, so they slide
a long way. 6. fix the message". Built the same day; compiled, deployed, checked in the probe client (below); not
played.

- **How a stun holds, its effect's amplifier** (`Sorcery.STUN_HOLD` 0, `STUN_SLIDE` 1, `STUN_PLUMMET` 2), so a
  player's own client, which moves them, knows it too. `Sorcery.stun(target, by, direction, ticks, how)` sets the
  effect outright (`setStatusEffect`, so a stun of one kind does not wait behind another), as long as the longer of
  the old and the new. A flier, or something still plummeting, plummets whatever was asked.
- **Fliers plummet** (`Sorcery.flier`, decided as the stun lands): a player gliding on an elytra or flying, and, off
  the ground and not in water or riding, a ghast or phantom (`FlyingEntity`), a bat, a blaze, and any mob that steers
  through the air (`FlightMoveControl` or `BirdNavigation`: bees, parrots, allays, the wither). Not a vex (it goes
  through walls), not the dragon (it moves itself), not something launched into the air by the chain, which is still
  held there for the next blow. A player's elytra folds (`stopFallFlying`) and flight stops (`abilities.flying`,
  sent); a jump once the stun is over opens the elytra again.
- **The fall** (`Sorcery.plummet`, in `travel`'s place as the hold is): pulled down `plummetGravity` (0.12) faster each
  tick up to `plummetMaxSpeed` (2 blocks a tick), keeping `plummetGlide` (0.97) of its way across each tick, so it
  arcs on the way it was flying. Nothing it does itself holds it up: it falls at least as fast as it was last sent
  (`FALLING`; a blaze's hover, a wither's), and a mob does not think on the way down (its `tickNewAi` skipped, so a
  phantom's or ghast's steering cannot fly it). In water or lava, or once down, it is held as the stun holds. The
  ground struck at 0.6 a tick or more is a crash. If the stun runs out (or a hit shatters it) in the air, it flies
  again. Hooked round `tickMovement`'s call of `travel` as well as at its head, since ghasts, phantoms and allays have
  a `travel` of their own that never reaches `LivingEntity`'s (which is why the last round's hold froze them in the
  air rather than holding them).
- **The crash is a throw into the ground** (`Sorcery.plummets`, each server tick while it falls): `Kinetics.launched(
  victim, stunner, thrown)`, so the ground hurts as a wall does, `(speed - 0.6) * 7` (about 10 from the full 2), half
  as much again for the stun it shatters, more along the stunner's chain, which it links (`MOVE_KINETIC_IMPACT`); the
  ground dents from 1.1 a tick. A wall struck on the way down is a crash too. No fall damage: `fallDistance` kept at
  nothing while it falls, and `handleFallDamage` refused for a moment after (`Sorcery.spareFall`, from
  `LivingEntitySorceryMixin`; a player's landing is on their client, their fall on the server). A player's crash is
  their own client's to tell (`Kinetics.clientImpacts`), taken because the server knows they were thrown.
  `Kinetics.impact` then calls `Sorcery.crashed`: `EVENT_CRASH` and the crash's sounds (an explosion, an anvil, the
  chain's impact).
- **Seen, heard and felt** (`client/SorceryFall`, from `EVENT_PLUMMET` and `EVENT_CRASH`):
  - falling, everyone sees the body tumble, rigid (its limbs locked by the stun), spinning about its length faster and
    faster (9 degrees a tick, 0.8 more each tick) and turning over a third as fast, about its middle
    (`LivingEntityRendererSorceryMixin` at `setupTransforms`), with its stunner's colours streaming off it and torn
    cloud behind (`SorceryVisuals.plummetTrail`), and hears the wind tear past it, louder and higher the faster it
    falls (the elytra's wind, following it). As it is knocked out of the air: a phantom's swoop and a dragon's
    wingbeat;
  - your own fall: the view barrel-rolls with it, three quarters as fast (`GameRendererSorceryMixin`, the world's view
    only, right after the hurt tilt; the hand stays put), is dragged round to look at the ground, and shudders harder
    the faster you fall; a white flash as it begins;
  - **with Do a Barrel Roll** (`compat/DoABarrelRollCompat`): the roll goes on from however far you were banked, the
    way you were banking, and its own roll is taken off while you fall (it eases its bank back level once the elytra
    folds, which would otherwise be added on top);
  - the crash (`SorceryVisuals.crash`): into the ground, a smash landing's ring of the ground thrown up, rings,
    flashes and bits as big as the fall was fast, and a column of dust; into a wall, the same across its face. For
    whoever fell, the screen white and shaking hard, a heavy thud and a ring in the ears; for whoever stunned them,
    a shake and a faint flash wherever they are, and a boom from far off if they are; for anyone near, the ground
    shaking. The spin then eases back level in 8 ticks.
- **The parry's stun answer slides them far again** ("make it the combo pus hback, so they slide a long way"):
  stunned `STUN_SLIDE`, whose ground is ice (0.98, `Sorcery.slipperiness`, as every stun's was until 2026-12-12) with
  `travel` as ever, and thrown as the chain's kickback throws (`Sorcery.shove`, after the hit's pause), along the
  ground at `riposteStunKnockback` (1.6) and up 0.25.
- **No lightning sounds** ("yes remove the sounds too"): part of the style's `lightning` trait now (see the traits
  table). Without it, `PowerStyle.voiced` plays lightning's crack as a shulker bullet's hit, its thunder as a dragon
  fireball's blast and a trident's thunder as its riptide's rush, with the same loudness and pitch, unless the style
  voices them itself; nobody's sounds (a clash's) in the plain style's voice. The two the client plays itself, a
  stun-killed body's crack and the crystal's, go the same way (`SorceryVisuals.voiced`, `PowerStyle.calm`).
- **Telekinesis's hold is calm** ("teleknisis still has some lighting too"): what it holds glowed in the arm's
  streams jumping columns, whoever held it; now they run on down the same columns unless its holder's style has
  lightning (`TelekinesisVisuals.Aura.electric`, `SorceryArmGlow.swirl(..., jumps)`). Its fog had none.
- **The spar's message** says what sparring is now: the echo throws stun blasts and now and then its beam; parry the
  beam or answer it with yours (hold Z) and the two clash; strike with X or left-click as the rings close
  (`command.cataclysm.sorcery.spar.called`; it said to throw a stun blast into one to clash, which has not made a clash
  since 2026-12-06). `SorceryEcho`'s comment said X and Z.
- **Telekinesis's right-click**, asked about, unchanged: the barrier (`Telekinesis.barrier`). While held, other
  people's projectiles within 6 blocks and 60 degrees of your look (a cone 120 degrees across) stop dead in the air
  (no gravity; a fireball's push gone), and anything living within 3 blocks in that cone and coming at you keeps 0.3
  of its speed each tick; `barrierCost` (0.1) to raise and `barrierCostPerSecond` (0.25) held; let go, and everything
  it stopped is flung the way you look at `flingSpeed` (2.2), as yours. Nothing is blocked: a blow, a mob already at
  you or behind you, a beam, all get through, which is why it does not feel like a wall.
- **Checked in the probe client** (2026-12-13): a player gliding on an elytra, stunned, folds at once, keeps Do a
  Barrel Roll's 40-degree bank as the start of the spin, falls to 2 blocks a tick, and crashes (100 to 92.4 health,
  the flash and the ring); a stunned phantom plummets 20 blocks, but at first did not crash: Kinetics counted only
  what was left of the last tick's move, so `Kinetics.moved` now takes a plummeting body's whole falling speed, and
  re-run, it crashes (20 to 5.3 health, the stun shattered). The riposte's Z answer, through the real parry (a zombie's
  own hit parried after a jab, so the payback finisher goes off too) and the real Z handler, slides the zombie 16 blocks
  (z -13 to 3: 3 ticks of the hit's pause, then 1.6 and the ice). In game it was reported (2026-12-13) as giving no
  knockback: not seen in the probe; which mob and how, asked.
- Config: `sorcery.json` version 17 (`plummetGravity`, `plummetMaxSpeed`, `plummetGlide`), replacing an older file.
  Mixins: one new, `GameRendererSorceryMixin` (client); `LivingEntitySorceryMixin` gained the calls of `travel` and
  `tickNewAi` in `tickMovement` and `handleFallDamage`, `LivingEntityRendererSorceryMixin` the tumble: 192 (see the
  Mixin Count Summary).

# Other systems

## Cataclysm Block (Explosion System)

A redstone-activated multi-stage directional explosion that lifts, spins, and launches every block in a spherical radius.

### Activation

Placing a Cataclysm Block (one of seven elemental variants: Default, Earth, Fire, Gravity, Ice, Lava, Water) and powering it with redstone:

1. The block checks for a redstone signal in `neighborUpdate()` / `onBlockAdded()`.
2. When triggered, it spawns a `CataclysmEntity` at the block's center using the block's `FACING` direction, then immediately replaces itself with air.

### Charge Phase (`CataclysmEntity`)

The entity is invisible and floats in place for `chargeTicks` ticks:

- On the first tick, it builds a sorted list of all non-air blocks within the explosion radius, ordered by distance from center.
- Each tick it advances `chargeAge`. As `chargeAge / chargeTicks` approaches 1.0, it progressively converts blocks from the queue: each block is spawned as a `FallingSpinningBlockEntity` with zero velocity, and a barrier placeholder is set in its world position. The spinning entities vibrate in sync with the charge progress.
- A charge sound plays pitched to finish exactly when `chargeAge` reaches `chargeTicks`.
- When fully charged, all barrier placeholders are cleared and `CataclysmExplosion.launchChargedExplosion()` fires.

### Launch Phase (`CataclysmExplosion`)

`launchChargedExplosion()` enqueues a `LaunchSequence` which spreads launches over `LAUNCH_SPREAD_TICKS = 4` ticks. `FallingSpinningBlockEntity` instances receive:

- A launch velocity blending radial direction (away from center) with the directional bias vector at a 1.0 : 1.65 ratio horizontally, 1.0 : 1.25 vertically.
- Distance-scaled speed with random noise.
- Vertical biases based on `FACING` direction.
- Full spin.

Living entities and other entities in the blast area also receive physics. Blocks produce matching particle trails (lava splash, soul flame, ash, etc.). Torches and lanterns convert to fire particles and spawn fire on landing.

Two custom explosion sounds + a screen shake packet are sent to nearby players.

### Subtypes

Each elemental block/entity/explosion subtype (`Fire`, `Earth`, `Ice`, `Lava`, `Water`, `Gravity`) uses the same pipeline with element-specific parameters.

---

## Loyalty System

Extends vanilla Loyalty tridents (and any item in the `cataclysm:loyalty_returning_items` tag) to return to the **exact slot** they were thrown from — hotbar slot, off-hand, or Arsenal back slot — rather than just landing in the player's inventory generically.

### How It Works

**On throw** (`LoyaltyThrowingItemMixin` on `TridentItem`):
- The original stack in the throw slot is mutated into a **placeholder**: it keeps its appearance but is tagged `CataclysmLoyaltyThrown=true` and gets a random `CataclysmLoyaltyThrowId` UUID.
- The thrown projectile entity gets `CataclysmLoyaltyProjectile=true` with the same UUID and the original slot index (`CataclysmLoyaltyReturnSlot`: `-3` = back slot, `-2` = off-hand, `0+` = hotbar).
- The Arsenal back slot is also placeholder-marked if it was the source.
- Durability damage is applied **server-side only** (matching vanilla).

**Mid-air recall** (right-clicking a placeholder):
- Searches for a matching `TridentEntity` within 256 blocks by UUID and calls `forceLoyaltyReturn()` on it.

**On return** (`LoyaltyReturningProjectileMixin`):
- Restores the item to the exact original slot (back slot, off-hand, or main inventory), removing any duplicates.

**On death** (`LoyaltyDeathHandler`, Fabric `ALLOW_DEATH` event — no mixin):
- Placeholder markers are stripped so stacks appear normal. In-flight projectiles are discarded.

### Drop Protection

Three mixins (`LoyaltyCreativeDropProtectionMixin`, `LoyaltyScreenDropProtectionMixin`, `LoyaltyThrownDropProtectionMixin`) ensure placeholder stacks can never be dropped, shifted out, or otherwise lost — they are display-only.

### Client Rendering

| Mixin | Effect |
|---|---|
| `HiddenLoyaltyPlaceholderItemRendererMixin` | Renders placeholder as empty hand |
| `HiddenLoyaltyBackWeaponFeatureRendererMixin` | Hides Arsenal back-slot render for placeholder |
| `LoyaltyFirstPersonPlaceholderHandMixin` | Empty first-person hand while holding placeholder |
| `ReturningLoyaltyPlayerModelPoseMixin` | Sets arm to "recall" pose when item is returning |

---

## Hurling System (`parzival.cataclysm.hurling`)

Any item in the `cataclysm:hurling_weapons` tag with the `Hurling` enchantment (levels 1–3) can be hurled. The system is weapon-agnostic (renamed from the old "scythe" naming — see changelog); the entity is `HurledWeaponEntity`. Registry id remains `cataclysm:thrown_scythe` and NBT markers remain `CataclysmScythe*` for world/config compatibility.

### Throwing (`TaggedHurlingWeaponMixin` on `Item`)

- Holding a hurling weapon gives it `UseAction.SPEAR`. Release after **1 tick** throws (near-instant).
- The original slot stack is marked as a disabled placeholder with a UUID and source slot index; a `HurledWeaponEntity` spawns. Throw damage = melee attribute damage (incl. modded damage attributes) + enchantment damage + 1.
- **Aim assist at throw**: the living entity angularly closest to the crosshair is target-locked — 8° base cone widening +15° inside 12 blocks, apparent-size forgiveness, line-of-sight required, 64-block range, players weighted 25% closer. Locked targets are tracked for the whole flight regardless of distance/LOS.
- Right-clicking a placeholder recalls all owned weapons. Releasing right-click while the item is on cooldown does **not** throw (see changelog).

### Flight

Three flight regimes, all server-steered with per-tick position+velocity sync:

1. **Locked-target homing**: curved intercept — aims at a lead-predicted point (movement clamped to sprint speed to ignore knockback spikes), approach offset up to 40° on the curve side tapering to dead-on inside 3 blocks, eased proportional steering (turn = 45% of remaining error, capped 25°/tick rising to 40°/tick inside 8 blocks). Inside 6 blocks it switches to **close-quarters direct pursuit**: no curve/lead, hard turning, 15%/tick braking on overshoot.
2. **Teardrop boomerang** (no lock): outbound arc whose turn tightens 3°→8°/tick, climbing above the throw line, banking deeper into the turnaround (lay-over to ~50°), drift-turn speed scrub at the apex then re-acceleration, gravity-sag on the return leg, hover-back ease near the catch, delivered straight to the hand (no recall-state switch). Curve side follows the throwing arm.
3. **Recall**: brakes the current flight to a near-stop, then accelerates home along a slight curve; spin winds down onto a flat handle-first rest pose; front faces away from the player; recoils off (and half-damages) entities it clips; delivers with pickup sound.

During locked homing and returns the weapon **never sticks into blocks** — it skids along surfaces (heading deflection with ground-skip hop) and bails to recall if wedged. Free throws stick normally and auto-recall after 1 second (Loyalty-style). In-flight failsafe recall after 20 seconds.

**Foliage** never stops the weapon: any block in the `cataclysm:hurling_pass_through` block tag (leaves, vines, crops, grass, cobweb, kelp, snow layers, …) is cut straight through, in both the raycast hit and vanilla's silent position latch. The tag is a data file, so it's editable without code.

**Water**: vanilla's arrow water drag (0.6 = ~40% speed lost *per tick*) stopped the weapon dead a block into any pond. `getDragInWater()` is overridden to the in-air 0.99, and instead a single one-off 20% speed penalty is applied on entering the water — so it flies underwater at ~80% pace rather than decaying to a standstill.

### Tip Trails

White contrails stream from the weapon's tips in flight. Only Lodestone's **ribbon geometry helper** is borrowed (`VFXBuilders.renderTrail`); the actual draw is a plain vanilla `RenderLayer` through the entity's own immediate buffer (see changelog #28 for why the Lodestone deferred path was abandoned):

- **Where the tips are** comes from the item's own texture (`HurlingTipLocator`). A generated item model is its sprite on a plane, so an opaque pixel at (u, v) maps to a known model-space point (`x = u/w − 0.5`, `y = 0.5 − v/h`; texture rows run downwards, model space is centred with +Y up). The two tips are the **middle of the topmost opaque row** and the **middle of the bottommost opaque row** — the high and low ends of the artwork, each centred horizontally on the pixels actually in that row. If the art doesn't reach the texture edge, the outermost row that *does* have pixels is used; if that row's pixels are off-centre or split into two blobs, the anchor **snaps to the nearest opaque pixel** so it never lands in empty space. (This replaced "farthest pixels from the centre of mass", which returned diagonal corners — see changelog #31 — and it generalises across weapon models.) **Animated sprites work because `SpriteContents.getWidth()/getHeight()` are the *frame* dimensions** (copied from `SpriteDimensions`) while the `NativeImage` is the whole strip — several Arsenal scythes are 32×128 strips of 32×32 frames, and scanning the full strip would put the low tip a whole texture away. Verified offline against all 14 Arsenal scythe textures: every one yields a sensible top/bottom anchor, including `scythe_gilded`, whose art starts at row 3 (the scan falls back to the first row that *has* pixels). Cached per item; needs `SpriteContentsAccessor` since `SpriteContents.image` is private.
- **Scan the model that actually renders.** `getTips(stack, model)` takes the model from `HurledWeaponRenderer.resolveRenderedModel(...)`, which resolves the `<item>_pawheld` variant that `ItemRendererMixin` substitutes for non-GUI/GROUND render modes. The pawheld models are different artwork *and* carry a very different display transform (scale 1.7 + 90° rotation vs `item/generated`'s 0.55), so scanning the plain model put the anchors on the wrong drawing at the wrong scale — changelog #32.
- **Where the tips are in the world**: sampled with the exact matrix the item renders with — `HurledWeaponRenderer` captures the composed model matrix off the stack, and `HurlingTrailManager` walks the tip through the model's display transform too (that is applied *inside* `renderItem`, after the matrix the renderer holds). The result is camera-relative, so the camera position is added back to get a world point the trail keeps as the weapon flies on. Trails therefore inherit the bank, lay-over and spin wind-down for free.
- **History is sampled per entity tick**, not per frame, so streak length doesn't vary with framerate — but the ribbon's **head is recomputed every frame** from the interpolated tip position and appended live, so it stays glued to the blade instead of lagging a tick behind it (which at flight speed is a several-block gap; see changelog #29). Trails drain rather than freeze when the weapon sticks or pins.
- **Rendering** is split from sampling: `HurledWeaponRenderer` calls `sampleTrails(...)` during the entity pass (that's where the item transforms are), which advances history and **queues** each trail's world-space points. `CataclysmClient` registers `WorldRenderEvents.LAST`, which calls `renderQueued(...)` after translucent water and clouds so the streak draws **in front** of them (changelog #30). Since the shader-pack fix it draws through `LateWorldDraw.consumers()` rather than the context's buffer, after `LateWorldDraw.prepareDepth()` — see *Morph › Fabulous, Sodium, Iris and shader packs*. The ribbon geometry comes from **Lodestone's `VFXBuilders.renderTrail`** (`submitTrail`); the builder's vertex consumer is overridden to the world's immediate buffer (`consumers.getBuffer(TRAIL)`) so the draw lands in this pass instead of Lodestone's deferred VFX buffer. `HurlingTrailRenderTypes.TRAIL` is a vanilla `RenderLayer` (`RenderLayer.of`), so it needs **no** `RenderHandler.addRenderType` registration. Points are camera-relative (`worldPoint − camera.getPos()`).
- **Tip anchoring:** `tipWorld` uses the tip's X and Y as returned by the locator — safe now that those are *row middlepoints* sitting on the artwork, rather than the diagonal sprite corners whose X used to shove the anchor off the weapon (changelog #31). `TIP_SCALE` (1.0) trims the reach along the length only, if an anchor overshoots the visible tip; `HEAD_NUDGE` (0) would push it back out.
- **`DEBUG_TIP_MARKERS`** (default off) draws a red `renderSphere` at each computed anchor — the fastest way to tell an anchor bug from a ribbon/fade bug if the trail ever looks detached again.
- The vertex format must be `POSITION_COLOR_TEXTURE_LIGHT` (what the shader expects); the `renderTrail` list must have ≥2 points or it early-returns.
- Blending is `TRANSLUCENT_TRANSPARENCY`, **not** additive — additive adds light to the background and is all but invisible in daylight. Colour is silver-white (`0.97, 0.97, 1.0`) at a low `~0.28` peak alpha (the head fades below that via the texture), set with **`setColorRaw(...).setAlpha(...)`** — **never `setColor`**, which divides RGB by 255 and turns 0–1 values into near-black (changelog #28). The shader is vanilla's `POSITION_COLOR_TEXTURE_LIGHTMAP_PROGRAM`, whose fragment stage is just `texture * vertexColor * ColorModulator` with an alpha discard at `0.1` — **no lightmap sample and no fog** (despite the name). The draw is flushed synchronously with `ColorModulator` pinned to `(1,1,1,1)`.
- **All** blade-to-tail shaping is the **width function's** job; the texture carries no gradient. Lodestone maps texture **U across the width** and **V along the length** (verified from decompiled `renderPoints`), but the ribbon is too thin to carry a cross-width alpha feather — its edges take `u=0/u=1`, so any transparent edge dominates the thin streak and swallows it. Keep the texture flat and opaque.
- **Trail state lives in a map in the client-only manager**, never on the entity — the common entity class must not reference Lodestone or client classes or a dedicated server would crash loading it. It's a **strong** map rather than a `WeakHashMap` so a streak outlives its weapon: when the weapon is caught or recalled the entity is removed, and `tickTrails` (client tick) drains the orphaned trail one point per tick — the same rate it was laid down — so it **finishes** instead of vanishing mid-air, dropping the state once empty. `MIN_TRAIL_POINTS` is 2 (Lodestone's own floor) so the drain runs all the way out rather than popping. `tickTrails(false)` clears everything on leaving a world.
- Texture: `assets/cataclysm/textures/vfx/hurling_trail.png` — pure-white RGB (8×32). Its **alpha runs as a V gradient along the trail's length**: full for the tail/middle, fading to 0 at the head, so the streak **fades in (opacity) as it's born at the blade**. The tail's fade-out is geometric (the width function tapers it to a fine point). Overall opacity is low (`TRAIL_ALPHA ≈ 0.28`) so it reads as air being cut. The drawn head is nudged ~0.1 blocks past the blade tip (`HEAD_NUDGE`) so the faded head overhangs the blade and the solid streak reaches the weapon. The fade region covers the last ~28% of the length (`head_fade_start` = row 23 of 32 in the texture generator) — long enough to read as a soft fade-in, short enough that the streak stays attached and visible at the blade during a fast face-on spin. (If the fade ever appears at the *tail* instead of the head, the texture's V is flipped — mirror it vertically.)

### Pickups

The weapon scoops up any `ItemEntity` or `ExperienceOrbEntity` within 1 block of its flight path and carries the haul home, handing it to the owner on delivery (`insertStack`, else dropped at their feet; XP via `addExperience`). Aim assist can lock **items** as well as living targets (ranked 3× worse, so aiming into a fight never fetches litter instead of hitting the mob) — throw at an item to fetch it, and the weapon boomerangs home the moment its locked target is collected.

Killing a **mob** (never a player) marks its position as a drop-capture site vacuumed for 2 seconds at radius 2.5 — the drops spawn on the victim's death tick, by which point the weapon has already flown on, so the site has to be swept separately. The cargo persists in NBT through chunk unloads and is dropped in-world if the weapon is destroyed before it can deliver (`RemovalReason#shouldDestroy`).

### Pinning

On hitting a survivor: wall pin if any usable wall is within 10 blocks (velocity-directional search, then a nearest-wall fallback **restricted to directions the weapon is still travelling toward** — never a wall behind the flight). Crawling/sprint-swimming targets (≤1 block tall) are **ground-pinned** flat, held in the crawl pose. If no pin is possible, the weapon recoils off the body and recalls. Kills slash through and boomerang home. Pin height on the wall varies with the bank angle at impact (clamped out of head/feet). Left-arm throws mirror the pinned pose (blade on the left of the head).

Pinned players: position owned by synced pin position + explicit `requestTeleport`; movement packets frozen (teleport-confirm unaffected); escape by jumping N times (config) with loosen/jitter/sound feedback; offline pins persist and restore on relog.

### Cooldowns

- Recall delivery after a **pin**: 10s throw lockout (vanilla item cooldown — melee unaffected, overlay shown).
- Any other recall delivery: 2s.
- Natural boomerang catch: none.

### Configuration

`config/cataclysm_scythe_hurling.json` (`HurlingConfig`, version 9) — hot-reloads within ~2s (mtime polled at most every 2s). Stage-based render transforms (throwing/stuck/pinned/returning), pinning geometry, escape tuning.

### Server Mixins (Hurling)

| Mixin | Purpose |
|---|---|
| `ArsenalScytheHitEffectsMixin` | Suppresses Arsenal `ScytheItem` hit sound/particles while that weapon is thrown |
| `DisabledHurledWeaponItemStackMixin` | Zeroes attribute modifiers + cancels `postHit` for thrown placeholders |
| `PinnedLivingEntitySuffocationMixin` | Suppresses suffocation + inside-wall overlay for pinned entities (12-tick grace after unpin) |
| `PinnedPlayerEntityMixin` | Blocks melee/interact while pinned; restores reconnecting pinned players; locks body, keeps clamped head; enforces crawl pose for ground pins |
| `PinnedPlayerInteractionManagerMixin` | Prevents pinned players from breaking/placing/interacting; protects the pin wall blocks |
| `PinnedPlayerNetworkHandlerMixin` | Freezes pinned players' movement packets; placeholder drop/swap/creative protection |
| `TaggedHurlingWeaponMixin` | Throw/recall trigger on base `Item`; aim assist; cooldown gate |
| `HurledWeaponFoliageMixin` | Reports foliage as having no collision shape to `PersistentProjectileEntity#tick`, so hurled weapons are never latched by leaves |
| `HurledWeaponDropProtectionMixin` | Blocks dropping the placeholder (PlayerInventory) |
| `HurledWeaponScreenDropProtectionMixin` | Blocks moving the placeholder through screen slots |

### Client Mixins (Hurling)

| Mixin | Purpose |
|---|---|
| `HeldItemRendererHurledWeaponMixin` | Empty first-person hand for placeholder; hides arms while pinned |
| `PinnedCameraSubmersionMixin` | No in-wall camera overlay for pinned players |
| `PinnedClientEntityMoveMixin` | Locks client-side movement of the pinned local player |
| `PinnedClientInteractionMixin` | Suppresses client attack/use/block-breaking while pinned |
| `PinnedClientPlayerMovementMixin` | Freezes local player input/position while pinned; crawl pose for ground pins |
| `ReturningHurledWeaponPlayerModelPoseMixin` | Raised-arm catch pose while the weapon returns |
| `DisabledArsenalBackWeaponFeatureRendererMixin` | Hides Arsenal back-slot render while thrown |
| `DisabledThirdPersonHeldItemFeatureRendererMixin` | Hides third-person held placeholder |

---

## Egg Hunt System

A server-wide competitive event. One Dragon Egg is placed in the world; players join the event, and the first to hold it continuously for 30 minutes (configurable) wins.

### Mechanics

- `EggHuntHandler` tracks a `currentHolder` UUID and `holdStartTick`.
- Each server tick: if the holder is a participant, refreshes a Glowing effect on them every 40 ticks and updates two boss bars — one for the holder (time held) and one for others (time remaining).
- Non-participant holders are warned every 5 seconds; their timer does not advance.
- On win: victory broadcast, challenge-complete sound, 45 fireworks + 30 confetti entities, egg trackers removed from all players, winner given a special gold-coloured tracker. The winner's compass is NBT-stamped (`CataclysmEggHuntWinnerCompass`) so it's a **persistent keepsake**: cleanup on relog (`removeNonWinnerEggTrackers`) skips it, and it's never re-granted — so stashing it in a chest and relogging leaves it there rather than it reappearing or vanishing.
- State persists to `<world>/cataclysm/egghunt.dat` (line-based: `eventCompleted`, `timerSeconds`, then the **winner UUID** and **winner name**, recorded on win and reloaded on start — kept for later reference; cleared on `/egghunt reset`).

### Pillager Aura rework — preventive instead of reactive

The aura was entirely after-the-fact: a tick scan found raid mobs whose `getTarget()` was a protected player and cleared it. That never stopped the mob *choosing* the target, so vanilla AI re-acquired on its next pass and the cycle ran forever — a pillager would raise its crossbow, get pulled off mid-charge, lower it, and start again, permanently aiming at someone it could never shoot. `LivingEntityPillagerTargetMixin` now blocks at `LivingEntity#canTarget`, so the target is never selected and no attack goal ever starts. The tick scan stays as a backstop for mobs already locked on when protection is granted. This is the same fix Ace's `LivingEntityCanTargetMixin` has always had — Rafiu's aura simply never got it, and `PiglinAura`'s javadoc had been describing the failure mode the whole time.

**Golem twitching** came from `enrageNearbyGolems` calling `setTarget(player)` directly and re-asserting anger every pass. `setTarget` bypasses the `ActiveTargetGoal` that owns the target, so the goal re-evaluated and often dropped it, then the next pass forced it back — the golem kept restarting its approach instead of committing. Iron Golems already gate `ActiveTargetGoal<PlayerEntity>` on `shouldAngerAt`, so anger alone is enough; the goal acquires and holds the target itself. Anger is only topped up below `GOLEM_ANGER_REFRESH_THRESHOLD`, leaving a golem mid-chase untouched.

**Villager fear through walls** was breaking farms. `frightenNearbyVillagers` searched a 24-block box with no visibility test, so villagers sealed in trading halls and breeders fled to their beds whenever a protected player passed outside or underneath — never in danger, just permanently convinced they were. A `villager.canSee(player)` check now gates it: walls, floors and closed doors stop the fear, open doorways and window gaps don't.

**Bad Omen** is refused via `canHaveStatusEffect`, which `addStatusEffect` consults before applying — so the effect is never granted, there's no window where it briefly exists, and no toast. A raid triggered on someone the raid refuses to fight was only ever a mob pile harassing the village while ignoring its cause.

### Pillager Plus name resolution

`PillagerPlusCharacters` used to keep its own hand-maintained `name → UUID` map beside `CharacterSpellBookRegistry`. Two copies of the same facts drift, and they did: **Wett** was added to the spell-book registry but never to this one, so writing "Wett" in the book resolved to nothing and he silently got no protection — pillagers kept attacking, golems ignored him. **Grand** was missing for the same reason. The only signal was a `[PillagerPlus] Book names not in the character registry` warning.

The duplicate table is gone; lookups now go through `CharacterSpellBookRegistry.getUuidForCharacter`, the one place characters are declared. Adding a character there makes them writable in the book automatically, and the two can no longer disagree.

### Dragon Egg Tracker

A compass-like item (`EggTrackerItem`) that points toward the Dragon Egg's current location. Given to all participants on join (or when the event starts if already running). Removed from all players on win or reset.

#### Tracker state is persistent and unload-tolerant

`DragonEggTracker` learns where the egg is **only from events** — a placement, a break, a right-click, an item-entity tick. Nothing rescans the world, and there is no chunk-load hook, so an egg sitting untouched as a block is known purely because somebody interacted with it. That makes the in-memory maps (`PLACED_EGGS`, `CONTAINER_EGGS`, `DROPPED_EGG_ENTITIES`) irreplaceable once lost. Two ways they used to be lost:

- **Restart.** `SERVER_STOPPED` called `DragonEggTracker.clear()` with no counterpart on `SERVER_STARTED`. After a restart every map was empty, `findBestCompassTarget` returned empty, and `EggTrackerItem#inventoryTick` then *cleared each tracker's NBT* — so every compass went dead and stayed dead until someone happened to right-click the egg again. Fixed by `saveState`/`loadState` to `<world>/cataclysm/egg_tracker.dat` (NBT, same pattern as `character_selection.dat`), written on a 10-second debounce whenever the sets change as well as on `SERVER_STOPPED`, so a shutdown that never reaches `SERVER_STOPPED` costs seconds rather than everything.
- **Chunk unload.** All three lookups treated "can't see it" as "it's gone" and `iterator.remove()`d the entry permanently. `world.getEntity(uuid)` returns null for an entity in an unloaded chunk, which is indistinguishable from deletion; `getBlockState` on an unloaded position force-loads the chunk, paying for a load every five seconds and evicting the egg forever on any hiccup. Every lookup now checks `world.isChunkLoaded(pos)` first and, when the chunk is out, returns the last known position instead of dropping the record.

`DROPPED_EGG_ENTITIES` changed from `Set<UUID>` to `Map<UUID, BlockPos>` for that second point — the stored position is what lets an unloaded dropped egg still be pointed at, and it's refreshed whenever the entity is visible.

### Event Flow

1. Dragon dies → `EnderDragonFightMixin` calls `onEggTargetAvailable()`.
2. Server operator runs `/egghunt join` or similar command to opt players in.
3. Players are added to a purple scoreboard team (`eggHuntPurple`) and given a tracker.
4. Whoever picks up the Dragon Egg and holds it for the configured duration wins.
5. `/egghunt reset` clears all state and trackers.

### Dragon Egg Whisperer

`DragonEggWhisperer` reads `config/cataclysm/egghunt/dragon_egg_whisperer.json` — a blacklist of positions/dimensions where the egg's vanilla teleportation behavior is suppressed. Generates a default config on first run.

### Mixins (Egg Hunt)

| Mixin | Purpose |
|---|---|
| `DragonEggItemEntityMixin` | Keeps dropped Dragon Eggs alive/tracked (container-NBT scan throttled to 1/s) |
| `EnderDragonFightMixin` | Notifies when the Dragon Egg spawns after dragon death |
| `PlayerInventoryMixin` | Marks egg state dirty on inventory changes (boolean flag only) |
| `ScreenHandlerMixin` | Marks egg state dirty on screen slot clicks |

---

## Bloodspark Rod (Mackenzie's chain lightning)

A held rod that **electrocutes continuously** — damage every tick, arcing from the aimed target out to nearby enemies. The arcs are real geometry drawn with **Lodestone's ribbon renderer**, not particles. (Name is a work in progress.)

### Gameplay

- Hold to use. Every tick the chain is rebuilt and everything on it takes **1 damage** — 20 damage/second of sustained contact. The rapid tick rate is the point; it should feel like being electrocuted, not like being hit once a second.
- The chain raycasts whatever the player aims at (16 blocks), then **hops to the nearest unhit living entity** within `CHAIN_RADIUS` (6), up to `MAX_TARGETS` (4).
- **Ignores half the victim's armour.** The damage type is tagged `minecraft:bypasses_armor`, so armour is applied by hand at 50% strength via `DamageUtil.getDamageLeft(damage, armour * 0.5, toughness * 0.5)` — bypassing outright and then re-applying half is the only way to express "half armour", since the vanilla formula is non-linear and can't be faked by scaling the damage.
- **Damage type** is `cataclysm:bloodspark` (`data/cataclysm/damage_type/bloodspark.json`), tagged into both `minecraft:bypasses_armor` and `minecraft:is_lightning`, attributed to the player so kills credit correctly. Death message keys: `death.attack.bloodspark[.player]`.
- **Overheat instead of a durability bar.** Heat climbs 1/tick while firing; at `MAX_HEAT` (80 = 4s of contact) the rod drops into a real `ItemCooldownManager` lockout of `OVERHEAT_COOLDOWN_TICKS` (200 = 10s), shown by the vanilla hotbar cooldown sweep. Heat bleeds off 1/tick when not firing, so tapping is fine. `use()` refuses while cooling down. The `isItemBarVisible`/`getItemBarStep`/`getItemBarColor` overrides are gone.
- **Victims are rooted, not punted.** Velocity is captured before `damage()` and restored after, so the hit's knockback is undone — being electrocuted should hold you in place rather than shove you around.

### Two fixes carried over from the original

- **Damage no longer bypasses immunities.** It previously called `damage(...)` and, *if that returned false*, subtracted health by hand and called `onDeath` directly — silently defeating armour, resistances and the **magic-immunity god powers**, so the rod could kill someone immune to it. `damage()` is now authoritative. Only `timeUntilRegen` is cleared, which is the legitimate way to allow per-tick damage; `hurtTime`/`maxHurtTime` are left alone.
- **The target freeze is gone.** The old rod locked the victim's velocity *and* yaw/pitch and fired a `requestTeleport` at server players every tick. Cancelling knockback achieves the "stands still" part without any of that.

### The shake

`BloodsparkShockRenderMixin` (client) makes anything in an arc judder on the spot. It's **purely a render transform** — the entity's real position is untouched, which matters precisely because the rod cancels knockback to keep victims still; shaking the transform can't desync anything or nudge someone off a ledge. The jitter is re-rolled per frame (a high-frequency buzz reads as electricity; per-tick would just stutter). The matrix is pushed on HEAD and popped on RETURN **unconditionally** — translating without a matching push would corrupt every entity drawn afterwards. `BloodsparkShockTracker` rebuilds the shocked-entity set once per client tick from the same deterministic `buildChain`.

### Lightning rendering (Lodestone as the tool)

`BloodsparkLightningRenderer` replaces the ~156-line hand-rolled renderer (crossed quads on `RenderLayer.getLightning()`).

- **Shape: midpoint displacement.** Start with a straight segment, then repeatedly split every segment and kick its midpoint perpendicular by a random amount, halving that amount each pass (`SUBDIVISIONS` 5 → 33 points, `DISPLACEMENT` 0.16 of length, `DISPLACEMENT_DECAY` 0.52). This is how lightning is actually generated, and it gives the jagged-but-coherent look that uniform jitter never does. Arcs also throw **forks** that veer off and fade.
- **Geometry: Lodestone ribbons.** Each polyline is drawn by `VFXBuilders#renderTrail` as three nested ribbons — folly-red haze (`#FF004F`), pinkish-purple body (`#C86BFF`), and a pink-white core.
- **Additive** (`BloodsparkRenderTypes.ARC`), unlike the hurling trail which had to be translucent: lightning is emissive, so the nested layers pile up into a genuinely hot centre.
- **Texture** `bloodspark_arc.png` (32×64) uses both axes deliberately, per the mapping proven in changelog #28: a gaussian falloff **across U** (the ribbon's *width*) for soft glowing edges, and **banded noise along V** (its *length*) that thins and brightens the channel as it runs — that's what makes the bolt look crackly rather than like a clean tube.
- **Flicker** comes from seeding the fractal with the **world tick**, so the bolt regenerates 20×/s while staying stable within a frame (re-seeding per frame would strobe).
- Colour is set with **`setColorRaw`**, never `setColor` (which divides by 255 — changelog #28), and the layer is flushed with the shader colour pinned white.
- Drawn at `AFTER_TRANSLUCENT` through `LateWorldDraw.consumers()`, not the context's buffer, which a shader pack turns into one that ignores a single-layer draw (see *Morph › Fabulous, Sodium, Iris and shader packs*).

### No networking

The chain is rebuilt from world state each tick and is deterministic, so the client reruns `BloodsparkRodItem.buildChain(...)` purely for rendering while the server alone deals damage — no per-tick packets.

---

# Morph System (Parzival)

> **All six increments are built and play-tested.**
>
> 1–3. Morph into any living mob, player or block — synced, persisted, with a real hitbox, a camera at
> the form's drawn eyes, and pace and third-person distance that scale with its size. Block morphs can be
> stood on and revert when broken. Mob morphs borrow their form's movement and immunities for real, hold
> the player's gear, speak in the mob's voice, settle when you sneak, and have an action on `V` — while
> **faking everything that would hurt anyone**.
>
> 4. Shapeshifting is Parzival's power on a hotbar slot: `X` wears or sheds the chosen form, `Z` opens the
> picker, with a real Spell Engine icon, live previews and mob variants.
>
> 5. Changing form is a transformation, not a cut: both bodies are geometrically clipped against two
> travelling rims, a hard-edged band of light runs along the seam, light spills off it as a plate and soft
> rays, the rims follow the body's pose, and holding `X` chooses how long it takes.
>
> 6. A player form wears the imitated player's whole kit — armour and trinkets genuinely, the back slot and
> off-hand as appearance — read from their save file when they are offline, honouring ArmorHide, and
> changing hands a quarter of the way through a transformation.

## Increments 1–3 — what exists now

| File | Role |
|---|---|
| `character/build/power/morphing/MorphState.java` | Immutable form: `Kind` + `EntityType` / `GameProfile` / `BlockState`, with NBT and packet codecs, and value equality |
| `character/build/power/morphing/MorphHolder.java` | Duck interface on `PlayerEntity` — the morph lives on the entity so the common size *and collision* hooks can read it on both sides |
| `character/build/power/morphing/MorphManager.java` | Server truth: apply/clear, fit check, debounced persistence to `<world>/cataclysm/morphs.dat`, join/death/world-change/tracking wiring |
| `character/build/power/morphing/MorphNetworking.java` | S2C `cataclysm:morph_sync` and the rest; C2S `cataclysm:morph_lay` (lying down) |
| `character/build/power/morphing/MorphTraits.java` | Family classification, the borrowed body (pace, strength, hearts), passive upkeep tick, activated traits |
| `character/build/power/morphing/block/BlockMorphHandler.java` | Break-to-revert, and the "is this a block" query the collision hooks share |
| `character/build/power/morphing/command/MorphCommand.java` | `/morph mob\|player\|block …` and `/morph off`, permission level 2 |
| `character/build/power/morphing/client/ClientMorphs.java` | Packet receivers + cached proxy entities, and the per-frame pose copy that makes a morph animate |
| `mixin/character/build/power/morphing/PlayerEntityMorphMixin` | **Common.** Holds the form; overrides `getDimensions` and `getActiveEyeHeight` |
| `mixin/character/build/power/morphing/LivingEntityMorphMixin` | **Common.** `isPushable` → false so nothing shoves a form; `isClimbing` for a spider against a wall; the mob's hurt sound in place of the player's grunt; and the rest of the morph's `LivingEntity` hooks |
| `cataclysm.accesswidener` | Opens what vanilla keeps private: the probe's hurt/ambient/volume, the use state every arm pose is read from, the three `LimbAnimator` fields a proxy's legs are copied through |
| `mixin/character/build/power/morphing/EntityRenderDispatcherMorphMixin` | **Client.** Draws the form instead of the player |

Verified injector bindings (from the generated refmap): `method_3954` (dispatcher render), `method_18377` (getDimensions), `method_18394` (getActiveEyeHeight), `method_30948` (isCollidable), `method_5810` (isPushable), `method_6101` (isClimbing), and `field_42109`/`field_42110`/`field_42111` (`LimbAnimator` prevSpeed/speed/pos).

Decisions worth remembering when extending it:

- **State is stored on the player object, not in a side-keyed map.** The size and collision hooks are common code — the server can't reach a client cache and the client can't reach `MorphManager` — so both sides write `MorphHolder` and the hooks just read a field.
- **`calculateDimensions()` is called on every apply and clear**, on both sides. Without it the new box only takes effect at the next pose change, so morphing while standing still leaves a stale hitbox and desyncs the two sides.
- **The camera sits at the drawn head, and it took three goes to get there.** First a flat 0.85 of the form's height; then vanilla's own declared eye height, read off the probe. Both were wrong, and the second failure is the instructive one: **vanilla's eye height is a gameplay value, not art.** A horse's is 95% of a 1.6 hitbox — 1.52 — which lands in the middle of its *neck*. Wearing one you look out of its shoulders; talking to one you address its neck to meet its gaze. No arithmetic on the hitbox recovers the face, because the face isn't in the hitbox data at all.

  `MorphEyes` asks the **model**, and it has to handle *two* model families — missing the second is what kept camels and ghasts broken through a further attempt. `AnimalModel` (bipeds, quadrupeds, horses) publishes its head parts directly. Everything newer — **camel, ghast**, frog, warden, sniffer, and most modded mobs — is a `SinglePartEntityModel` with one root part and no such accessor, so the tree is searched for a part named `"head"`; vanilla names them consistently, which is the only reason that works. Children matter either way, because a horse's head hangs off its neck as a *child* and `getHeadParts` hands back the neck.

  A model with **neither** — a ghast, whose whole body is its face — reports no head, and that answer is used rather than treated as a failure: see the rotation note below. Rotations are ignored on purpose; a model at rest is what we want to measure, not one mid-stride. `/morphdebug` prints the measured value so it can be checked against the mob rather than argued about.
- **Movement speed comes from the mob's own speed attribute.** Scaling by *size* was tried first and was far too generous: almost every mob in the game stands between 0.9 and 2 blocks tall, so nearly all of them landed within a few percent of a player's pace — everything still moved like a person, which was the complaint. The attribute separates them properly, because mobs differ by **a factor of five** where their heights differ by less than two. Dividing by `0.32` — roughly the fastest a land mob gets — puts a spider near a walking player and everything slower where it belongs:

  | Mob | Attribute | Pace |
  |---|---|---|
  | sniffer | 0.10 | 0.31× |
  | cow | 0.20 | 0.63× |
  | zombie, sheep | 0.23 | 0.72× |
  | silverfish, chicken, creeper | 0.25 | 0.78× |
  | spider | 0.30 | 0.94× |
  | giant | 0.50 | 1.56× |

  Size survives as the fallback for mobs that never declare a speed and sit on vanilla's `0.7` default — ghasts and the like, which don't walk anywhere. Judging those by their build beats reading a number nobody set. Applied as an **attribute modifier** rather than a direct write, so it composes with Speed potions and soul sand instead of fighting them, and cleared on join since attribute modifiers persist in player NBT like `NoGravity` and `allowFlying` before them.

  *Known wart:* horses randomise their speed on spawn and the probe never does, so a horse morph gets the low base (0.2 → 0.63×). Their leap is the mobility that makes up for it.
- **Head pitch is damped, because a neck is not a swivel.** The real mismatch, and it is worth stating plainly: a player looks around by *rotating in place* — the eyes stay put and the view swings. A horse or a camel looks around by swinging a long neck that pivots at the shoulder, so its head sweeps a **bowl**: the eyes physically travel, and at the player's full ±90° of pitch the neck ends up somewhere no horse has ever put it. No amount of measuring fixes that; the two motions are different in kind. Pitch is therefore clamped to ±35° on mob forms, which keeps the sweep small enough to read as a glance rather than a contortion. **A mitigation, not a cure** — long-necked forms will always be the weakest case here. Yaw is left alone, since vanilla already keeps a player's head within a sane angle of their body.
- **Headless forms are turned by their body.** A ghast, slime or shulker has no neck to crane, so the model faces wherever its *body* points — and a player's body yaw only moves when they walk. Given the player's body yaw, such a morph sat staring in whatever direction its wearer last travelled while they looked somewhere else. Those forms now take the player's **head** yaw as their body yaw, so they turn to face what their wearer is looking at. Which form is which falls straight out of the head search above.

  **The measurement has to go through the renderer's own sizing.** Model units alone are not the answer, because renderers resize what they draw — and a giant is the extreme: `GiantEntityRenderer` scales an ordinary zombie model by **six**, so a head measured at 1.6 blocks is really drawn at about eleven, which is exactly how far out the giant's camera was. Replaying `scale(-1,-1,1)` → the renderer's own `scale()` → `translate(0,-1.501,0)` onto a scratch `MatrixStack` reproduces `LivingEntityRenderer#render` and gets the right answer for any renderer, vanilla or modded, without knowing what it does. Ghasts (4.5×) and slimes go through the same path.

  **Camera only, and there is a precise seam that allows it.** `Entity#getEyeY` reads the `standingEyeHeight` *field*; `Camera#updateEyeHeight` calls the *getter*. Redirecting that one call moves the view and leaves every ray, projectile origin and server-side reach check on vanilla's number — so the two sides never disagree about anything that matters. Changing the eye height outright would have been the obvious route and would have introduced exactly the client/server divergence this pack keeps getting burned by.
- **Third-person distance scales with size; field of view does not.** Scaling FOV was tried first and felt wrong, and the reason is worth keeping: widening the lens *distorts* the world, while moving the camera keeps every proportion honest and simply stands you further from a bigger body. Distance is multiplied by `(height / 1.8) ^ 0.8` and clamped, so a chicken is followed closely and reads as tiny while a ghast gets the room it needs — without a four-block form shoving the camera through a hillside.
- **A player-form morph returns `null` dimensions on purpose.** They're already player-sized, and falling through to vanilla keeps the pose-specific boxes for sneaking, swimming and elytra instead of pinning one fixed size.
- **A morph that doesn't fit is refused**, rather than granted suffocation immunity. `MorphManager.apply` returns false when the target box overlaps terrain and the command reports it. Immunity would have to be revoked correctly on every exit path; refusal has one.
- **The lock is a separate packet from the form.** The form is immutable and sent once; the lock flips later, twice. Folding a mutable flag into `MorphState` would mean re-sending the whole form — and rebuilding the client proxy — on every flip.

### Things that were broken in Increment 1 and are now fixed

- **A world change silently desynced the hitbox.** Changing dimension (or returning from the End) rebuilds the player entity client-side and drops the morph it was told about. Other viewers recover through `START_TRACKING`, but **nobody tracks themselves** — so the morphed player's own client fell back to player-sized collision while the server kept the morph's box. Now resynced on `ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD`, which fires after the respawn packet, so the client already has the new entity.
- **Morphs didn't walk, and then their legs twitched.** Two bugs in the same three lines. `syncProxy` copied `limbAnimator`'s *speed* but not its *pos*, and pos is what the limb angle is derived from — so every mob form slid around legs-straight; `pos` has no setter, hence `cataclysm.accesswidener`. Fixing that exposed the second: `setSpeed` shifts `prevSpeed = speed` on **every call**, and this sync runs once per *frame* against values that change once per *tick*. The first frame of each tick landed the correct `(prevSpeed, speed)` pair and every frame after collapsed both to the tick's end value, so the swing amplitude jumped part-way through every tick. All three fields are now written raw, which makes the whole copy idempotent — the property a per-frame sync needs and the one to check first if anything else in it starts jittering.
- **Proxy entities outlived their world.** Nothing ever called `ClientMorphs.clear()`, and a cached proxy still holding the previous `ClientWorld` was reused after a dimension change. Now cleared on `DISCONNECT`, plus a per-lookup world check.
- **`/morph resync` and `/morphdebug` are the diagnostic pair.** They were written chasing an apparent two-client disagreement about whether a player was morphed — which turned out not to be a bug at all, but a misreading of which window was whose. They stayed because the split they draw is the useful one: `/morph resync` (server) re-sends every active morph, while `/morphdebug` (**client**, and it has to be) prints what the local client actually holds — form, whether a proxy could be built, vanilla vs drawn eye height, hitbox, and riding state. The server only ever knows what it *sent*.

  The client-side one is the decisive half, because the server knows only what it *sent*. Reading it on the client that looks wrong: **form NONE** ⇒ the packet never arrived or never applied (delivery). **A form but `proxy=null`** ⇒ it arrived and the proxy failed to build, so the render mixin falls through and draws the plain player (build). **A form and a proxy** ⇒ the state is fine and the fault is in drawing.

  Worth ruling out first: **mismatched jars.** `PlayerEntityMorphMixin` is common and the camera height is computed client-side, so a client running an older build renders no morphs *and* keeps the old eye height — which matches the observed pattern exactly, including one client always being the wrong one.
- **A form that arrived before its player was dropped in silence.** `MORPH_SYNC` is keyed by entity id, and the receiver resolved that id immediately — if the packet won the race against the client spawning that player, `getEntityById` returned null and the morph was discarded with no retry and no log line. The viewer then saw a plain player standing where everyone else saw a mob, permanently, until the form changed again. Now held in a `PENDING` map and retried each client tick for five seconds. A real hole regardless of what prompted the search for it.
- **`MorphState` had no `equals`.** `ClientMorphs` compares forms to decide whether a proxy is stale; it happened to work only because the receiver cached the very object it decoded.
- **`nextSaveTick` was never reset**, so in single-player a long session left the next world unable to save until its tick counter caught up.

## Block morph mechanics — as built

A block morph is a 1×1×1 box with the eye at the cube's centre, and it **moves normally the whole time**. Three things make it a block rather than a costume:

1. **Standable** — `isCollidable` → true. This is the lever that makes boats and shulkers stand-on-able, and it is read from `Entity#collidesWith` during every movement step on **both** sides, which is why it has to be a common mixin and a field read. Solid while walking, same as a boat; being a block is not conditional on holding still.
2. **Unpushable** — `isPushable` → false, so a wandering pig can't shove you out of the corner you were passing for scenery in. A different question from `isCollidable`: that one is "can you stand on me", this one is "can you nudge me".
3. **Break-to-revert** — `AttackEntityCallback` cancels the damage and clears the morph, then fires vanilla world event 2001 so it reads as the block giving way rather than as someone being punched.

### The lock was built, then removed — and it took the whole freeze layer with it

The spec called for the block to **lock in place after ~5 s**, and that shipped: a countdown, a grid snap, a synced lock position, `holdInPlace`, and two mixins that dropped the player's movement packets server-side and cancelled `tickMovement` client-side. All of it is gone.

The reasoning was the same both times it was cut back. Snapping to the grid was removed first because yanking the player into alignment made the power read as a placement puzzle — lining up is something they can do themselves. Then the lock itself went for the stronger version of that argument: **a player who wants to pass for scenery can just stop moving**, and forcing it took away the choice with no way out until somebody found and broke them. That is a trap, not a power. You might need to run.

What that deleted, and why the feature didn't need any of it:

- `MorphNetworking.MORPH_BLOCK_LOCK` and its encode/broadcast/send-to trio — the form sync already tells every client it's a block, and the form is all the collision hooks need.
- `MorphHolder`'s lock flag and position, and their fields on `PlayerEntityMorphMixin`.
- `BlockMorphNetworkHandlerMixin` and `BlockMorphClientPlayerMixin` — **both mixins deleted**, along with the whole client/server freeze-agreement problem they existed to manage.
- `BlockMorphHandler`'s tick loop, countdown map, `snapToGrid`, `holdInPlace`, `resetLock`, `sendLockTo`, `resendLock`, and the `requestTeleport` on lock.
- Every call site in `MorphManager` for the above: the lock no longer has to be reset on form change, resent on world change, or forwarded on `START_TRACKING`.

`BlockMorphHandler` is now one event registration and two small static methods, and the block morph has **nothing to tick and nothing to sync beyond the form**.

One deliberate leftover: `onJoin` still clears `NoGravity` for block morphs. The lock used to set that flag, vanilla persists it in player NBT, and no vanilla command can reach a player's entity data to undo it — so anyone who logged out locked under the previous build would rejoin weightless forever. It is marked transitional and can be deleted once no save predates the removal.

Still outstanding: breaking shows no block-breaking *progress*, only the result.

Parzival is the god of mischief; the morph ability lets him take the form of **any mob, any player, or any block**.

## Decisions already made

| Question | Decision |
|---|---|
| Depth | **Full transformation** — visuals *and* hitbox/eye height, plus borrowed mob traits (bat flies, squid swims, creeper detonates) |
| Trigger | **`/morph` command first**, for testing. The three morph kinds live in their own package so they can later be re-exposed as a Spell Engine spell on Parzival's book without touching their internals |
| Block morph | Move freely as a block, become solid enough to stand on, and **another player "breaking" it reverts the morph instead of breaking anything**. *(Originally also "lock in place after ~5 s" — built, then cut; see below.)* |
| Order of work | Get mob/player/block morphing feeling right first, then traits, then the spell |

## Package layout

Self-contained under `parzival.cataclysm.character.build.power.morphing` (`parzival.cataclysm.morph` until the
build system, 2026-11-13). `ShapeshiftAbility`, in its root since then, and the hotbar framework in
`character/build/power` are a thin adapter over it.

```
character/build/power/morphing/
├── MorphingPower · ShapeshiftAbility · ShapeshiftSelection   The power, its hotbar action, the chosen form
├── MorphState               Kind (ENTITY|PLAYER|BLOCK|NONE) + payload, NBT and packet codecs, value equality
├── MorphHolder              Duck interface on PlayerEntity: form, transition, loadouts — read by both sides
├── MorphManager             Server truth: apply/clear, transitions, snapshots, persistence, join/death/tracking
├── MorphNetworking          S2C sync, transition, preload, loadout, disguises; C2S lying down
├── MorphDisguise            Who a player is shown as: display name, tab name, the server log
├── MorphFaceProfiles        A borrowed face with its skin textures, for server-side mods (graves, Discord)
├── MorphTransition          A transformation: from, to, duration, swap tick, seed; timing maths, and
│                            when a borrowed kit changes hands (common)
├── MorphTraits              What a form is given: families, body, traits, its sounds, the compat tags
├── MorphTargets · MorphRiding · MorphResting · MorphInstincts · MorphScaling
├── MorphVariants · MorphVariantDefinitions      Mob variants, derived and datapack-defined
├── MorphLoadout · MorphLoadouts · MorphPlayerRoster
├── MorphBorrowedTrinkets    Borrowed trinket/artifact effects without touching an inventory
├── MorphEquipmentSync       Keeps borrowed armour out of the equipment packet
├── block/BlockMorphHandler  Break-to-revert, snap, the shared "is this a block" / "is it snapped"
│                            queries, and no hands: no breaking, placing, hitting or using
├── block/BlockFormShape     Parts, footprint box, eyes, facing, collision; what being inside one does
│                            (cobweb, berry bush, campfire, cactus …) (common)
├── block/BlockFormToggles   Sneak's one switch per block; the picker's setups (common)
├── block/BlockFormActions · BlockFormSounds    State changes and their real sounds; button release
├── block/BlockFormAnchors   Set-down forms: walls join, redstone out and in
├── block/BlockFormUse · BlockFormContents   Using a form: containers, machines, workstations, their screens
├── block/BlockFormCrafting · BlockFormPanelScreenHandler   Shared crafting grid; the wearer's side panel
├── block/BlockFormClimbing  Clinging to walls and ceilings
├── block/BlockFormRedstone  TNT, note block, bell, dispenser, dropper, observer, target
├── block/BlockFormEnchanting  The enchanting table's shared slots
├── command/MorphCommand     /morph mob|player|block … · /morph off · /morph resync
├── config/MorphSwayConfig   config/cataclysm/morph_sway.json — the transformation's looks (default,
│                            mischief, chaos) and which character's changes use which by hand
└── client/
    ├── ClientMorphs         Receivers, proxy entities, per-frame pose copy
    ├── MorphSkins           Borrowed skin resolution, Essential skins, preload
    ├── ClientDisguises      Every face in use on the server, for the tab list's heads
    ├── MorphEyes · MorphPoses · MorphNameTransition · MorphRestKeybind · MorphDebugCommand
    ├── screen/              Form picker, catalog, previews, theme
    └── render/
        ├── MorphTransitionRenderer   The crossfade, first-person arm, gear analysis, profiler
        ├── FirstPersonFormHand       A form's own first-person hand: none for a block, the mob's limb
        ├── BlockFormRenderer         Block forms: drawn in place, turned, beams, TNT flash, outlines
        ├── FormClipProvider · FormClipVertexConsumer   The cut
        ├── BandVertexConsumer · DeferredVertexBuffer · MorphTransitionRenderTypes   The rim band
        ├── MorphSway                 Rim shapes
        ├── MorphPoseFrame            The body's own space, taken from the renderer
        ├── MorphRimProfile · MorphSeamLight   Where the rim is lit, and the light standing on it
        ├── MorphLateGlow             Glow drawn after clouds and water (through client/render/LateWorldDraw)
        ├── MorphRenderWarmup · MorphLightStats
        └── MorphRenderScopes · BorrowedTrinketComponent · MorphDrawnBackItem
compat/  ArmorHideCompat · ArsenalBackSlotCompat · ArtifactsCompat · TrinketsCompat
         EssentialCompat · MorphDynamicLights · CataclysmDynamicLightsCompat · Etf* · IrisCompat
         DiscordMcChatCompat · GravesCompat
```

There is no `MorphRenderer` for forms: drawing happens in `mixin/character/build/power/morphing/EntityRenderDispatcherMorphMixin`,
which is where it has to be — the point is to intercept the dispatcher, not to add a renderer beside it.

### Fewer classes (2026-10-17, user's request)

The morph was 194 source files (90 in `morph/`, 104 in `mixin/morph/`, as its packages were named then); it became 118 (72 and 46), the whole
mod 467 → 391, and the mixin entries 184 → 124. No feature was removed. How:

- **Accessor and invoker mixins became an access widener** (`src/main/resources/cataclysm.accesswidener`,
  declared in `fabric.mod.json` and `loom { accessWidenerPath }`). Thirty interfaces whose only job was
  to reach a private vanilla field or method are gone, and the code touches the member directly
  (`part.children`, `living.limbAnimator.pos = …`, `zombie.burnsInDaylight()`). Each line in the file
  says who uses it. **Two stay invokers on purpose:** `RedstoneWireRenderConnectionInvoker` and
  `TropicalFishVariantInvoker`. Widening a *private instance method* also makes it final, and a modded
  subclass declaring a method of the same name would then fail to load. Widening made
  `Entity.readCustomDataFromNbt` public, so `CataclysmEntity` and `FallingSpinningBlockEntity` declare
  their overrides public. Rule from here: **a new private vanilla member goes in the access widener, not
  in a new accessor** (unless it is a private instance method).
- **One mixin per target class.** Mixins on the same class and side were merged; each original is a
  section of the merged class, under its own explanation, in the order the config applied them:

  | Merged | Was |
  |---|---|
  | `LivingEntityMorphMixin` | `LivingEntityBodyLockMixin`, `LivingEntityFormRoomMixin`, `LivingEntityBlockMorphPushMixin`, `LivingEntityMorphClimbMixin`, `LivingEntityMorphHurtSoundMixin`, `LivingEntityMorphLavaWalkMixin`, `LivingEntityMorphTargetMixin`, `LivingEntityMorphSlamMixin`, `LivingEntityEquipmentSyncMixin` |
  | `PlayerEntityMorphMixin` | itself, plus `PlayerEntityBlockFormBoxMixin`, `PlayerEntityBlockFormClimbMixin`, `PlayerEntityFormLedgeMixin`, `PlayerEntityDisguisedNameMixin`, `PlayerEntityMorphAttackMixin`, `PlayerEntityMorphMiningMixin`, `PlayerEntityMorphEquipmentMixin` |
  | `EntityMorphMixin` | `EntityFormTouchMixin`, `EntityBlockFormBoxMixin`, `EntityFormCollisionMixin`, `EntityMorphSprintParticlesMixin` |
  | `PlayerManagerMorphMixin` | `PlayerManagerShownNameTargetMixin`, `PlayerManagerLogoutRidingMixin` |
  | `client.EntityRendererMorphMixin` | `MorphLabelInGuiMixin`, `MorphNameplateMixin`, `MorphLabelHeightMixin` |
  | `client.LivingEntityRendererMorphMixin` | `LivingEntityRendererFeatureScopeMixin`, `LivingEntityRendererPoseFrameMixin`, `MorphRidingPoseMixin` |
  | `client.HeldItemRendererMorphMixin` | `FirstPersonMorphBackItemMixin`, `FirstPersonArmMorphScopeMixin`, `MobFormHandMixin` |
  | `client.HeldItemFeatureRendererMorphMixin` | `HeldItemSlotScopeMixin`, `HeldItemMorphAppearanceMixin` |
  | `client.ClientPlayerEntityMorphMixin` | `MobFormAutoJumpMixin`, `FlyingMorphVerticalKeysMixin` |
  | `client.AbstractClientPlayerMorphMixin` | `AbstractClientPlayerMorphSkinMixin`, `MobFormFovMixin` |
  | `client.PlayerEntityRendererMorphMixin` | `PlayerEntityRendererMorphScopeMixin`, `PlayerEntityRendererFirstPersonBandMixin` |

  `PlayerRendererMorphSkinLastMixin` stays apart: it runs at priority 1500 on purpose. The refmap was
  checked to carry every merged mixin's targets.
- **The render scopes are one class**, `MorphRenderScopes`: `MorphBandContext`, `MorphFeatureContext`,
  `MorphGearContext`, `MorphGearSlotContext`, `MorphLabelContext`, `MorphRenderContext`,
  `MorphTrinketSlotContext`, `MorphFormOverride` and `MorphGuiContext` were each a static counter or
  value; their methods are named for the scope now (`pushBand`, `isRendering`, `formOverride`, …).
- **Small classes folded where they belong:** `MorphKitStage` into `MorphTransition`; `MorphSounds` and
  `MorphCompatTags` into `MorphTraits`; `BlockFormHands` into `BlockMorphHandler` (`registerHands`,
  `isHandless`); `BlockFormTouch` into `BlockFormShape`; `BlockFormScreens` into `BlockFormUse`;
  `BlockFormPanel` into `BlockFormPanelScreenHandler` (`registerOpening`, `hasPanel`, `OPEN`).
- **Dead or done, deleted:** `MorphKeybindHandler` and its packet id (unregistered since the rework);
  `EntityRenderDispatcherHitboxInvoker` (no callers); and three diagnostics for work confirmed in play,
  `MorphTrinketDiagnostics`, `ImmediateBufferProbeMixin` (on vanilla's immediate provider, every layer
  request) and `MorphFovProbe` with its `/morphdebug` peak readout.

Built with `compileJava` only on the day, because the user's own scythe items were mid-rename and stopped
the full build; the merge's remap and the game itself are to be checked on the next full build.

## State model

`MorphState` is immutable, with a `Kind` and one payload:

- `ENTITY` → an `EntityType` id (`minecraft:creeper`)
- `PLAYER` → a `GameProfile` (name + UUID); `MorphSkins` resolves the texture from it (see Increment 6)
- `BLOCK` → a `BlockState`

Serialise with the same helpers the egg tracker uses: `NbtHelper.fromBlockState`/`toBlockState` for blocks, plain identifier strings for entity types.

## Sync — **do not use tracked data**

**This is the most important constraint in the spec.** The obvious implementation is `DataTracker.registerData(PlayerEntity.class, …)`, and it is exactly the bug this pack spent a whole session fixing — see `fix.DataTrackerTypeMismatchMixin`. Positional entity-data ids only agree when both sides load the same set of mods that register keys on that class, and this pack's client and server do not. Carry On stored its carry state that way and it silently broke everything.

Use an **explicit custom packet**, following `network/CataclysmPackets.java` + `hurling/network/HurlingRecallNetworking`:

- S2C `cataclysm:morph_sync` carrying `(int entityId, MorphState)`, with a "cleared" form.
- Broadcast to `PlayerLookup.tracking(player)` **plus the player themselves** on every change.
- Also send on Fabric's `EntityTrackingEvents.START_TRACKING` — without this, a morph is invisible to anyone who walks into view after it was cast. This is the same gap that made Carry On's carried blocks vanish.
- Client keeps `Map<Integer, MorphState>` in `ClientMorphs`, cleared on world unload.

## Persistence

Server-side, keyed by player UUID. Follow `DragonEggTracker`'s pattern rather than `PillagerPlusState`: NBT at `<world>/cataclysm/morphs.dat`, written on a **debounce when state changes** as well as on `SERVER_STOPPED`. Do not rely on `SERVER_STOPPED` alone — this server has a `discord-mc-chat` bug that can abort `MinecraftServer#shutdown()` before those hooks run.

A morph **survives death** (changed 2026-09-16; it used to be cleared on `COPY_FROM` with `alive == false`,
which unmasked a disguise the moment everybody was looking). `COPY_FROM` puts the form and the worn
photograph on the new entity; `AFTER_RESPAWN` — after the respawn packet, like a world change — re-applies
traits, borrowed modifiers and sends the form out. A lit fuse or a running transformation ends with the death.

## Full transformation — hitbox and camera

Verified 1.20.1 Yarn targets:

| Purpose | Method | Intermediary |
|---|---|---|
| Swap the bounding box | `Entity#getDimensions(EntityPose)` | `method_18377` |
| Swap camera height | `LivingEntity#getActiveEyeHeight(EntityPose, EntityDimensions)` | `method_18394` |
| Force a recalc on morph change | `Entity#calculateDimensions()` | `method_18382` |
| Swap what is drawn | `EntityRenderDispatcher#render(Entity, double, double, double, float, float, MatrixStack, VertexConsumerProvider, int)` | `method_3954` |
| Draw a block form | `BlockRenderManager#renderBlockAsEntity(BlockState, MatrixStack, VertexConsumerProvider, int, int)` | `method_3353` |

Both dimension hooks must be **common, not client-only** — the client computes its own collisions, so if only the server knows the new size the player will desync and get shoved out of walls. Because morph state is synced to every client, both sides derive identical dimensions from the same source.

Call `calculateDimensions()` immediately on apply and clear, or the box stays stale until the next pose change.

**Gotchas:** shrinking into a wall must be safe (check the target box is free before applying, else refuse the morph); growing while inside a block will suffocate — either refuse or grant brief suffocation immunity, reusing `PinnedLivingEntitySuffocationMixin` as the precedent.

## Client rendering

Mixin `EntityRenderDispatcher#render` at HEAD, cancellable: if the entity is a player with a morph, draw the morph instead and cancel.

- **ENTITY** — keep a client-side proxy entity per morphed player in `ClientMorphs`, created once from the `EntityType` and reused. Copy position, yaw/pitch, limb swing and `age` from the player each frame so it animates. Carry On's `CarriedObjectRender.drawFirstPersonEntity` is a working reference for rendering a loose entity inside another pass, including the `setRenderShadows(false)` bracket.
- **PLAYER** — **no proxy at all.** The wearer's own entity is drawn with a borrowed skin
  (`AbstractClientPlayerMorphMixin` redirects `getSkinTexture`, `getCapeTexture`,
  `getElytraTexture` and `getModel`). This replaced a proxy `OtherClientPlayerEntity` and the whole
  class of bug that came with it — see "The proxy was the mistake" below.
- **BLOCK** — translated so the block is centred on the player's feet. Do **not** route this through `ItemRenderer.renderItem`: Enhanced Block Entities is installed and its `DynamicBakedModel.getTransformation()` returns null, which is what broke carried chests (see `compat.CarryOnEnhancedBlockEntityModelMixin`).

  **Nor through `renderBlockAsEntity`**, which was the first implementation and got the colours wrong. That method resolves tint with `getColor(state, null, null, 0)` — null world, null position — because it is built for inventories and item frames, where there is no biome to ask about. Grass and leaves therefore came out in their flat fallback colour and sat visibly wrong in every biome that isn't plains. The fix is to call the same `BlockModelRenderer.render` underneath but pass the player's own world and `BlockPos` to `BlockColors`, so a grass-block morph is swamp-green in a swamp. Non-`MODEL` render types (chests, beds, signs) still go through `renderBlockAsEntity` — they are drawn by a block-entity renderer and take no tint anyway.

Nameplate and shadow should follow the morph, not the player. First-person hands should probably vanish for block morphs — `HeldItemRendererHurledWeaponMixin` already does exactly that kind of suppression.

## Block morph mechanics — the original spec, and where it was departed from

The spec's freezing step is gone entirely (see above), so its instruction to **reuse the hurling pin machinery** is moot. Worth recording why it wasn't reused even while the lock existed: `PinnedPlayerNetworkHandlerMixin` and `PinnedClientPlayerMovementMixin` are wired directly to `HurlingPinning` and `HurledWeaponEntity` — head-yaw clamping, crawl poses, escape jumps, a pinning weapon — none of which a block morph had or wanted, and sharing them would have meant morph owning pin state. If anything ever does need to freeze a player again, that judgement stands: extend the lesson (changelog #13 — the server sends a real `requestTeleport`, the client freeze reads the same synced position), not the pin classes.

`AttackEntityCallback` was chosen over `ALLOW_DAMAGE` because the intent is specifically *a player hitting it*, not any damage. One trap: the callback fires on **both** sides, and the client half suppresses the attack packet on any non-`PASS` result — so returning `SUCCESS` on the client would mean the server never hears the hit and the block can never be broken. It returns `PASS` client-side and does the work server-side.

## Borrowed traits (increment 3) — built

`MorphTraits`, ticked from its own `END_SERVER_TICK`. **Nothing matches on a registry id.**

### The governing rule: advantages are real, harm is theatre

> **The fakes are gone (2026-10-03, user's call).** `morph/illusion` (`MorphIllusions`,
> `IllusionProjectile`), the four projectile mixins (`DragonFireball`, `Fangs`, `Fireball`, `LlamaSpit`
> `IllusionMixin`), `ItemEntityAgeAccessor` and the client's `CreeperFuseAccessor` were deleted, with
> `MorphTraits.activate` and the client's fuse, shorn, shooting and sniffing state. Nothing could
> reach them: the action key had been unregistered since the rework. The one live piece, the
> enderman's scatter from water and arrows, moved into `MorphTraits.teleportRandomly`. `Action` is
> still worked out per form and nothing reads it. The illusion **channel** stays: it carries lying
> down, a chest form's lid, a TNT form's fuse and a bell form's ring. The sections below on the
> action key and how each illusion was faked are history.

Parzival is the god of **mischief**, so the morph's power is the reaction it gets, not the damage it does. Anything that makes the disguise *work* — flight, gills, climbing, not minding fire — is genuine, because a bat that cannot fly reads as a costume rather than a bat.

**This rule was narrowed on 2026-09-25 and now covers the action key only.** A form's *biology* is real in both directions — it burns, it drowns, it dies of being out of water, it has the mob's speed, strength and heart count — because "it copies its entire biology" was the brief for the rework. What stays theatre is everything on the action key, which is where the mischief lives:
- A creeper morph lights its fuse, swells, flashes, hisses and goes off with a bang, a cloud and a screen shake, and hurts nobody, breaks nothing, and leaves not a scratch on the floor.
- A ghast morph launches a **real** fireball that flies exactly like a real fireball and fizzles against whatever it hits.

The payload is the second the target spends deciding to run. That means each illusion has to be fully convincing right up to the moment of truth — an obviously fake explosion frightens nobody — so everything is spent on the tell and nothing on the consequence.

### Families, derived from what a mob is

Traits come from vanilla's own classification, so a modded skeleton burns in daylight because it extends the same base, without this file having heard of it:

| Trait | Real? | Derived from | Reaches |
|---|---|---|---|
| `FLIGHT` | real | `FlyingEntity` ∪ `AmbientEntity` ∪ `Flutterer` ∪ `getNavigation() instanceof BirdNavigation` | ghast, phantom, bat, bee, parrot, allay, wither |
| ↳ steered by | — | the look pitch, not the jump and sneak keys — see `MorphWings` | every flying form |
| `AQUATIC` | real | `canBreatheInWater()` ∪ `getGroup() == AQUATIC` | squid, dolphin, all fish, guardian, drowned |
| `FIRE_IMMUNE` | real | `EntityType#isFireImmune()` | blaze, strider, magma cube, wither, zoglin |
| `WALL_CLIMB` | real | `instanceof SpiderEntity` | spider, cave spider |
| `DAYLIGHT_BURN` | real | `isUndead()` **and not** fire-immune, then the mob's own `burnsInDaylight` / `AbstractSkeletonEntity` / `PhantomEntity` | zombie, skeleton, stray, drowned, phantom — **not** husk or zombified piglin |
| `DROWNS_IN_AIR` | real | `WaterCreatureEntity` **and** `canBreatheInWater()` | all fish, squid, dolphin, axolotl |
| `HURT_BY_WATER` | real | `living.hurtByWater()` | enderman, blaze, snow golem, strider |
| `NO_FALL_DAMAGE` | real | the `fall_damage_immune` entity tag | iron golem, wither, ender dragon, bat, cat, ocelot… |
| `LAYS_EGGS` | real | `instanceof ChickenEntity` | chicken |
| `HANDS` | real | the families vanilla arms, ∪ `RangedAttackMob` | zombie, skeleton, piglin, illager, witch, villager, vex, giant, enderman, allay |
| `LAVA_WALK` | real | `living.canWalkOnFluid(lava)` | strider |
| `RIDEABLE` | real | `Saddleable` ∪ `RavagerEntity` | horse, donkey, mule, llama, camel, pig, strider, ravager |
| `MILKABLE` | **fake** | `CowEntity` ∪ `GoatEntity` | cow, mooshroom, goat |
| `SHEARABLE` | **fake** | `instanceof SheepEntity` | sheep |

`Trait` is now **passives and interactions only**. Everything on the action key moved to the `Action` field below, which is what stopped the two from being confusable.

### The action key: one `Action` per form, and every form has one

The activated abilities used to be a trait each, tested in an if/else chain — which is exactly how a camel came to jump like a horse and a llama jumped instead of spitting: the answer depended on which boolean got tested first. They are now a single `Action` field on the profile, resolved once at classification time, so "what does `V` do as a bee" has one answer.

| Action | Form | What it does |
|---|---|---|
| `FUSE` | creeper | Fuse, swell, bang — no blast |
| `FIREBALL` | ghast | Wind-up, cry, an inert fireball from the mouth |
| `FANGS` | evoker | A line of fangs that shove and never bite |
| `SPIT` | llama, trader llama | Spit that lands with a shove |
| `DASH` | camel | Long, low lunge |
| `JUMP` | horse, donkey, mule | Vertical bound |
| `HOP` | rabbit | Short springy hop |
| `RAM` | goat | Flat headlong charge |
| `EGG` | chicken | An egg nobody can pick up |
| `SHEAR` | sheep | Shear yourself, or grow it back |
| `SNIFF` | sniffer | A twelve-second search — nose down, dig, up with a seed |
| `BLINK` | enderman | A **real** teleport, up to 20 blocks, to whatever is in view |
| `DRAGON_BREATH` | ender dragon | A dragon fireball that breaks apart and leaves nothing |
| `INK` | squid, glow squid | A cloud of ink |
| `SNEEZE` | panda | A sneeze |
| `STING` | bee | A shove to whoever is in front; the bee lives |
| `VOICE` | **everything else** | The mob's own noise |

`VOICE` is the **floor, not a gap**. Every living thing in the game has a sound, so no form has a key that does nothing — a bat squeaks, a villager grunts, a wither skeleton rattles. For most of the bestiary, being able to make the right noise on demand is the whole point of wearing it.

The fuse, the ghast wind-up and the sniffer's search skip the one-per-second rate limit: all three refuse to start while one is already running, so they limit themselves.

**Three of them are telegraphs rather than instants**, and share one map and one tick loop because they are the same shape of thing — a wind-up that runs for a fixed time and then resolves. The sniffer joined them for a reason worth keeping: a sniffer never finds anything instantly, and the *search* is the entire character of the animal. Popping a seed out on the keypress threw away the only interesting part. The client walks the proxy through vanilla's real animation states off the world clock, since a proxy never ticks — the same trick as the creeper's fuse. `SnifferEntity#startState` is public, so the whole animation comes for free.

**Its timings are read off `SnifferAnimations`, not chosen.** Sniffing runs 1.125 s, digging **8 s**, rising 3 s. The first attempt allowed 64 ticks for a 160-tick dig and 12 for a 60-tick rise, so both were cut off part-way — the animation visibly gave up early. Twelve seconds is a long action and that is simply how long a sniffer takes.

The sniffer also has **beats part-way through**, unlike the fuse and the ghast: it starts scrabbling when the digging animation begins, and the seed comes up as the digging *ends* — before the rise, so it stands up with something rather than producing it out of nowhere afterwards.

**Where the seed appears matters as much as when.** Spawning it at the entity position put it under the sniffer's *belly*: the animal is nearly two blocks long with its head at the front, so anything produced at its centre comes out of the wrong end. The spawn is pushed forward past the form's own half-width — the same derivation the ghast's muzzle uses — and left at foot height, because that is where a nose goes when it digs.

**Off head yaw** — and it took two wrong references to get there. The *look vector* collapses the moment the player looks down, which is exactly what anyone watching their own sniffer dig does, dropping the seed back under the belly. *Body yaw* survives that but is the wrong end of the animal: a player's body yaw lags their head, and the morph is drawn either with a head that turns independently or, for headless forms, with its body pointed along the **head** yaw — so the visible snout follows head yaw either way. Pitch is ignored on purpose: a nose digging a hole is on the ground however the player is looking.

**Four phases, and which animations loop decides the split.** `SnifferAnimations` marks `SEARCHING` as **looping** and `SNIFFING`, `DIGGING`, `RISING` as playing **once**. That settles the design: the once-only ones must get their exact lengths or they visibly cut off, while the looping one can be held as long as suits. So the lead-in is where the time goes — sniff the air, then cast about, *then* commit — rather than the dig starting a second after the keypress. Currently 20 / 40 / 100 / 60 ticks; the middle one is the free knob.

Reading those lengths needed care. They are pushed to `Animation.Builder.create` as either an `ldc` **or** an `fconst`, and a scan that only looks for `ldc` silently reports the previous animation's last keyframe instead — which is how an earlier pass came away believing a camel takes twenty-one seconds to sit down.

Soil is thrown up every four ticks for the whole eight seconds, sampled from **whatever block is actually under the nose**, so it reads as work rather than a pause with an item at the end; and the seed is thrown clear of the hole rather than dribbled out of it.

The sniffer's dig and its rest pose are **the same field**, so the dig is handled in `ClientMorphs` and returns early rather than living in `MorphPoses` — whichever was written last would otherwise win.

### Sneak to settle: the second action, for free

**Hold sneak and the form settles** — sits, lies down, puffs up, whatever that mob does at rest.

This needs **no key, no packet and no state**, and that is the whole design. Sneaking is already part of every player's synced flags: every client knows who is crouching, all the time, for nothing. So the pose is not a mode to be toggled, announced and remembered — it is a *reading* of something already on the wire. Nothing to desync, nothing to persist, nothing to clean up when a morph ends.

The list came from **sweeping every living entity class for a public state setter**, not from guessing, which is why it includes the ones nobody thinks of:

| Form | At rest |
|---|---|
| wolf, cat, parrot (`TameableEntity`) | sits |
| fox | sits |
| panda | lies on its back |
| camel | folds down and sits |
| axolotl | plays dead |
| pufferfish | puffs up |
| polar bear | rears up |
| goat | screams |
| allay | dances |
| piglin | dances |
| iron golem | offers its poppy |
| witch | drinks |
| sniffer | nose to the ground (`SCENTING`) |
| everything else | crouches |

They share no interface — each is a differently named method on an unrelated class — so it is a straight if/else chain, ordered specific before general. Anything not listed still crouches, because the proxy is handed the sneak flag regardless: **no form does nothing.**

**The camel is the exception, twice over**, and the first attempt got both wrong. Sitting is not stored as a pose at all — it is the **sign** of `LAST_POSE_TICK`, negative meaning down — so `setPose(SITTING)` wrote the pose and left `isSitting()` answering false, and nothing happened. `startSitting()` / `startStanding()` are public and set both, and play the grunt as a bonus. And the camel is *animated* rather than posed: its model reads five `AnimationState`s that vanilla drives from `updateAnimations()` inside `tick()`, which a proxy never runs, so they are driven by hand from the two public predicates vanilla exposes. Honouring `isChangingPose()` is what gets the fold-down — the camel tucks its legs and lowers itself instead of snapping flat.

**And driving `AnimationState`s by hand has a trap worth naming.** Stopping them all at the top of the method and then calling `startIfNotRunning` on the one you want reads as tidy defensive code and is broken: the state is never running, so it restarts every frame and the animation stays frozen on its first frame. The symptom is precise — a *twitch* for exactly the length of the transition, then a snap to the end pose. Each branch must stop only the states it isn't using, and never the one it is about to start.

### What you're allowed to become

**It has to be alive.** One derived test — is the probe a `LivingEntity` — removes the entire category of things that were never mobs: arrows, boats, minecarts, lightning, llama spit, area-effect clouds, evoker fangs, primed TNT, fishing bobbers, and the display, marker and interaction entities. None of them are named anywhere, and every modded projectile and prop is covered for free by the same line.

The tag **`cataclysm:morph_blacklisted`** survives as the extension point for the handful of *living* things a server might still not want. It is nearly empty now, which is the point: what used to be a hand-maintained list of a dozen entity ids is a single `instanceof`, and the data file is left for taste rather than doing the work.

Deliberately **not** derived from "has no size". Some living mobs measure oddly, and `MorphState.dimensions()` handles that separately — anything under `MIN_USABLE_SIZE` in either axis falls back to the player's own box and eye height, so a degenerate costume renders over a real body rather than being banned.

Four signals are needed for flight because vanilla has no single "this flies": `Flutterer` covers bees and parrots but **not bats** (they're `AmbientEntity`), `FlyingEntity` is ghasts and phantoms, and `BirdNavigation` catches the rest — including any modded mob that navigates through the air, which is the signal most likely to generalise.

Fire immunity is also what separates the undead that *don't* burn — the wither and wither skeletons are fireproof, so the rule excludes them without a list of exceptions. Phantoms come out both flying and burning, which is correct.

### Classification needs an instance, so it probes one

Navigation is built in the constructor, `getGroup()` is an instance method, and a mob's voice is protected, so there is no way to ask an `EntityType` these questions directly. One throwaway probe entity is created per type, interrogated, discarded — only the resulting `Profile` (traits + ambient sound + hurt sound + volume) is cached, so nothing holds an entity or a world. A modded constructor that throws outside a proper spawn is caught and cached as "no traits": one badly-behaved mob costs that mob its traits instead of crashing the tick.

### Selling the disguise: gear and voice

Two details do more for believability than any ability:

- **The morph holds what the player holds.** A skeleton morph empty-handed while the player is visibly drawing a bow is the giveaway that undoes everything. `syncProxy` copies every equipment slot — hands *and* armour — via `equipStack`, which is the one call that works for every proxy: mobs keep hand/armour arrays and `PlayerEntity` routes it into the inventory, so a player-form morph is covered by the same line. Renderers with no armour layer (creeper, squid) simply ignore it.
- **The morph has the mob's voice.** Hurt sounds are **replaced**, not layered — hearing a human grunt and a zombie groan at the same instant is the fastest possible tell — and idle noises play on the same loose timer real mobs use. Both come off the probe through `@Invoker`s, since `getHurtSound`/`getAmbientSound`/`getSoundVolume` are all protected.
- **The morph does what the player is doing with it** (`syncUsePose`). See below — this one had four symptoms and one cause.

### Arm poses: four symptoms, one gap

Play-testing turned up what looked like four unrelated bugs — a pillager stuck in the crossbow-ready pose it never left, a skeleton that never drew its bow, punches coming out of the wrong arm, no punch animation at all on some mobs. Three of them were the same gap: **copying the held stack does not copy the use *state* beside it**, and every arm pose is decided from that state, not from the item.

Two layers are needed, and they answer genuinely different questions:

| Layer | Drives | Why it isn't enough alone |
|---|---|---|
| Generic use state — `LIVING_FLAGS`, `activeItemStack`, `itemUseTimeLeft` | Biped arm poses via `PlayerEntityRenderer.getArmPose`; also carries **charge progress**, since a crossbow's winding is animated from how long the use has run, not from a boolean | Vanilla **mobs don't aim by "using an item" at all** |
| The mob's own flags — `MobEntity#setAttacking`, `CrossbowUser#setCharging` | `SkeletonEntityModel` sets `BOW_AND_ARROW` off `isAttacking()`; `IllagerEntity`'s state drives the crossbow charge/hold poses | These are set by AI goals, which a proxy never runs; and they say nothing about a player-form proxy |

Verified from the jar rather than assumed: the only *renderer* that references `BipedEntityModel.ArmPose` is `PlayerEntityRenderer` — every mob pose is set inside the model from mob flags. That is why both layers exist.

Driving those two flags off the player's use covers every mob that aims, **by family**: `MobEntity` for the archers, `CrossbowUser` for the illagers and piglins. Charging is deliberately gated on `UseAction.CROSSBOW` — vanilla draws "winding" and "holding a loaded crossbow" as two different poses, and conflating them is what made the pillager look permanently mid-reload.

`cataclysm.accesswidener` exists because all three fields are protected and **`setCurrentHand` is not a substitute**: it explicitly skips setting the flags on the client (`if (!getWorld().isClient)`), which is exactly the side a proxy lives on. `LIVING_FLAGS` is copied wholesale so using-item, off-hand-active and spin-attack cross in one assignment.

The fourth symptom was separate and simpler: **`preferredHand`** was never copied, and `BipedEntityModel` picks which arm swings from it, so every punch came out of the main hand regardless of which one threw it.

**Not a bug, and not fixable:** mobs with no arms — creepers, squids, slimes — have no punch animation in vanilla either. There is nothing to sync.

#### Two families that don't animate like anything else

- **Illagers hide their weapon when idle.** A vindicator stands with its arms crossed and its axe tucked away; only `IllagerEntity.State.ATTACKING` brings the weapon out and lets the arms swing. So this is the one family where "attacking" cannot mean *using an item* — an illager counts as attacking whenever there is anything in the player's hand to show off, or they're mid-swing. Pillagers are unaffected: their crossbow states are chosen before this is consulted.
- **Ravagers don't swing an arm at all.** The whole head-bump is driven from `attackTick`, a countdown vanilla sets on a hit and decrements each tick — and a proxy ticks nothing. It's reconstructed from the swing the player is actually playing: full at the start, zero at the end.

The cache is a **`ConcurrentHashMap`**, and that is not decoration. The climb hook is common, so in single-player the client thread and the integrated server thread both reach it — two threads writing a plain `HashMap` is how you get a corrupted table or a spin inside `get`.

### How each illusion is faked

*Removed 2026-10-03, see the note under "The governing rule". Kept as a record.*

- ~~**The sunburn is real fire with the damage intercepted.**~~ **Superseded 2026-09-25: the sunburn is simply real.** The fire was always real — `setFireTicks` is what puts genuine flames on the model for everyone watching and there is no faking that convincingly any other way — and what has gone is the interception in `ALLOW_DAMAGE` that kept it from hurting. A zombie in the sun burns, and standing in it as one is the same bargain the zombie takes. Vanilla's helmet rule came with it: something on your head cooks instead of you.
- ~~**The flinch takes two packets, because 1.20.1 splits it.**~~ Kept for the record, because the machinery is gone with the fake burn that needed it — real fire flinches on its own. `sendEntityDamage` is the onlookers' half (the red flash on the model) and deliberately excludes the subject; `DamageTiltS2CPacket` is the wearer's half (the camera kick). Send only the first and the player is the one person in the world who cannot see themselves burn. *(Note for anyone porting older code: `EntityStatuses` has no status-2 constant in 1.20.1 — the hurt animation moved to these dedicated packets.)*
- **The creeper fuse is vanilla's own animation, driven by hand.** The client's proxy *is* a real `CreeperEntity`, so `CreeperEntityRenderer` already scales the model and ramps the white overlay off `getClientFuseTime`, which interpolates two private fields. Writing those fields is the entire fuse illusion — no custom renderer, no model work, and it looks exactly right because it *is* the creeper code path. `setFuseSpeed` is not a substitute: it only writes the tracked "am I lit" flag, which nothing ever ticks into a fuse time on an entity that is never ticked. Progress is recomputed from the world clock each frame rather than counted up, since proxies don't tick.
- **The ghast telegraphs, like the creeper does.** Pressing the key starts a wind-up rather than firing: the shooting face goes on (`GhastEntity#setShooting` — `GhastEntityRenderer` picks its texture straight off that flag, so the angry face is one boolean) and the warning cry plays, and the fireball leaves 20 ticks later. The warning is what makes somebody dive for cover, which is the entire return on a fireball that does nothing. The fuse and the wind-up share one map and one tick loop, because they are the same shape of thing: a telegraph that runs for a fixed time and then resolves.
- **The muzzle is derived from the form's own size, in both axes.** A ghast is four blocks across, so a fireball spawned a block and a half ahead starts *inside* its own body and fizzles on the spot; the launch point clears `width / 2` plus a margin. The drop below eye level is `height × 0.2` rather than a fixed half-block — on a four-block ghast a flat drop barely clears the eyes, which is what a fireball leaving the bridge of its nose looked like. A face scales with its owner, so the gap between eyes and mouth has to as well.
- **The fireball is a genuine `FireballEntity` with both impact paths cancelled.** `onEntityHit` (the direct hit — 6 damage and setting the target alight) and `onCollision` (the explosion at the end of *any* impact) are separate paths; cancelling one leaves half a real fireball. Marked with a duck flag rather than NBT — unlike the loyalty and hurling markers, this lives about two seconds and never needs to survive a save.
- **Milking gives you a bucket of nothing, and it is its own item.** The obvious build is an NBT flag on a real `minecraft:milk_bucket`, and it fails immediately: vanilla recipes match on the **item** and ignore NBT, so faked milk would still craft into cake. Blocking that would mean mixing into recipe matching — reaching into every recipe in the game to special-case one stack. `cataclysm:fake_milk_bucket` can't be crafted with because no recipe has ever heard of it: same result, none of the risk. It drinks like milk and clears no effects, and its lang entry deliberately reads "Milk Bucket" so nothing in the tooltip gives it away. The person who milked you finds out when they try to cure a poison with it, which is later and funnier.
- **Shearing gives no wool at all.** Real wool would make a sheep morph an infinite wool farm — the one place this joke turns into an exploit. You get the sound, the shorn look, and empty hands. The shorn state rides the existing illusion packet (it is the same shape of state as the fuse: a boolean the server owns and every watching client needs), and is deliberately **not** persisted — wool grows back when the morph ends, which reads as the costume resetting rather than as a haircut that follows you around.
- **The ender dragon renders backwards unless you add half a turn.** `EnderDragonEntityRenderer` is not a `LivingEntityRenderer` at all: where every other mob is rotated by `(180 - bodyYaw)`, the dragon is rotated by `(-yaw)` straight off its segment buffer. Feeding it a yaw in the usual convention points it exactly backwards — tail where the face should be. The trail is written with `bodyYaw + 180`.
- **The ender dragon has to be animated by hand, in two places.** Its wings are advanced in `tickMovement`, which a proxy never runs, so a dragon morph hung in the air with them locked. Worse, a dragon's **neck and tail are not modelled** — they are drawn from a ring buffer of where the dragon has recently been, one entry per tick. On a proxy that buffer is all zeros, so every segment renders at the world origin and the whole thing collapses into a rigid lump: that was the "sits in a single position". The buffer is seeded on first sight so the tail starts behind the head, then advanced one entry per tick, which gives the neck and tail their lag through a turn. Wings are recomputed from `age` rather than accumulated per frame, since the renderer interpolates `prevWingPosition` → `wingPosition` and the two must sit exactly one tick apart or the beat becomes framerate-dependent.
- **The enderman's teleport is the one thing here that is real.** Everything else a morph does is theatre, but a teleport that goes nowhere is just a noise, and an enderman's whole character is going somewhere. It is bounded instead: 20 blocks, only to a spot in view, and only if the form fits — refusing with a fizzle otherwise. Delivered by `requestTeleport` rather than moving the entity, per changelog #13, and both ends get the particles, because an enderman is as much about the place it left as the place it arrived.
- **Evoker fangs erupt, shove, and never bite.** Real fangs in every respect up to contact — they burst out of the ground in sequence, they snap, they make the noise — with the bite replaced by a shove, upward and *away* so it reads as being knocked aside rather than bounced on the spot. Losing your footing to something that turns out to have been nothing sells the fright better than a damage number. The ground search follows vanilla's own: walk down from the caster's feet looking for a surface and give up rather than hang a fang in mid-air, so a line running off a ledge stops at the edge.
- **The mounts get three different moves, not one shared "leap".** The first version gave every `AbstractHorseEntity` the same bound, which made a camel jump like a horse and a llama jump instead of spitting — the family is right for *classifying* but wrong for *behaving*. A horse's bound is almost entirely **vertical** with its run-up carried through; a camel's dash is almost entirely **horizontal**, long and low, because the distance is the point and the height is incidental; a llama spits. Jump and dash are genuinely real — they move nobody but their owner — and both are grounded-only, or the key is a flight button.

  **Dispatch order matters and is load-bearing.** Camel and llama are both `AbstractHorseEntity`, so `activate()` tests specific before general and `HORSE_JUMP` has to come last, or it answers for the whole family.
- **Llama spit lands with a shove and no sting.** A real `LlamaSpitEntity`, so the arc, sound and splat are vanilla's; only the damage is swapped for a nudge along the spit's own flight. Being knocked back a step by something that turned out to be harmless is the joke — a damage number would just be an attack.
- **The chicken's egg is aged on creation rather than tracked.** Vanilla despawns dropped items at 6000 ticks and offers no way to shorten that, so a fake egg is simply born 4800 ticks old and expires in one minute — with nothing left running, and correct across chunk unloads and restarts. It can never be picked up (`setPickupDelayInfinite`); the prize is watching somebody sprint across a field for it.
- **Activated illusions are rate-limited to one per second.** The keybind is on the client, where a held button repeats as fast as the player can press — and two of these spawn entities. The fuse is exempt because it ends the morph and limits itself.
- **Detonating still ends the morph**, and that protects the joke twice over: a creeper that explodes and leaves Parzival standing in the smoke is the punchline, and one that can detonate repeatedly teaches everyone within a minute that it's harmless, spending the trick permanently.

### The two real traits with sharp edges

- **Flight is shared state with creative mode.** `allowFlying` isn't ours to set freely, so `GRANTED_FLIGHT` tracks who we handed it to and we only ever revoke our own grant — otherwise un-morphing a bat would ground an operator in creative. Revoking mid-air grants 5 s of hidden Slow Falling, so the power ending doesn't read as the power betraying you. And `allowFlying` is **persisted in player NBT** ("mayfly"), the same trap `NoGravity` sprang for the old block lock — cleared on join, scoped to players who are morphed into something that doesn't fly, which is the only state we could have caused.
- **Fire immunity** cancels through `ALLOW_DAMAGE` and also zeroes fire ticks, so a blaze morph isn't left standing there visibly alight with nothing happening.
- **Riding needed the relationship re-announced, in both directions.** Riders were showing correctly on their own screen and standing beside the mount on everyone else's. The mechanism is a vanilla quirk worth knowing: once an entity has a vehicle, `EntityTrackerEntry` **stops syncing its position** and sends rotation alone, because every client is expected to derive a passenger's position from the vehicle. A client that loses the passenger relationship therefore doesn't lag — it leaves the rider frozen exactly where they last stood, with nothing that will ever correct it.

  Announcing on *mounting* fixed half of it and left the mirror image: getting off has the same problem in reverse, and a client that misses the dismount keeps drawing a rider who has walked away. `MorphRiding` now watches the passenger list for **any** change each tick, which covers mounting, dismounting, dying and disconnecting through one path rather than needing a hook for each. The packet carries the mount's whole passenger list, so an empty list *is* the dismount — one announcement serves both directions.

  `/morphdebug` prints `riding=` / `carrying=` / `pos=` per player, so if this recurs the two ends can be compared directly rather than guessed at from screenshots.
- **Logging out while mounted deleted the player being ridden** (`PlayerManagerMorphMixin`). The worst bug this feature produced, and it is vanilla's own code doing exactly what it was written to do. `PlayerManager#remove` contains, in spirit:

  ```java
  if (player.hasVehicle()) {
      Entity root = player.getRootVehicle();
      if (root.hasPlayerRider()) {
          player.stopRiding();
          root.streamSelfAndPassengers().forEach(e -> e.setRemoved(UNLOADED_WITH_PLAYER));
      }
  }
  ```

  That is written for boats and horses — log out in a boat and the boat goes with you rather than bobbing in the sea forever. It assumes a vehicle is **scenery**. A morph vehicle is another player, still online, so vanilla called `setRemoved` on them and left a **ghost**: gone from the entity lookup, invisible to everyone, no longer tracked for chunk updates. The reported symptom pinned it exactly — the two could no longer see each other, and blocks one placed were *solid but invisible* to the other, because the block change never reached a client the server had stopped tracking.

  Fixed by detaching before vanilla looks: with no vehicle the branch never runs. Passengers are dropped in the same pass, closing the mirror case where the mount logs out and leaves a rider attached to an entity that no longer exists.

  **Reachable without morphs at all:** Carry On also makes players ride players, so the same landmine sits under carrying somebody and logging out. The mixin covers that too, since it keys on the vehicle being a player rather than on anything morph-specific.
- **Riding needs no new mechanism.** Vanilla already lets one entity ride another and a player is no exception — `/ride` does exactly this — so mounting a horse or ravager morph is a single `startRiding`. What was missing was anything *offering* it, since right-clicking a player normally does nothing; `MorphRiding` hangs that off `UseEntityCallback`. Steering is deliberately not wired: the rider is a passenger and Parzival walks where he likes, which is simpler and funnier than handing over the reins. Sneak-clicking stays free.

### Activation: a keybind, `V`

> **Removed (2026-10-17).** The key had been unregistered since the rework and the server no longer
> listened for its packet, so `MorphKeybindHandler` and `cataclysm:morph_trait_activate` were deleted.
> What follows is history.

`V` (it started on `X`, which became the transform key when shapeshifting moved onto a power slot), rebindable in vanilla controls. It has to be its own binding rather than a modifier on an existing one — sneak was the obvious free candidate and is unusable, because half the forms that want an activated trait fly, and sneak is descend.

The C2S packet `cataclysm:morph_trait_activate` carries **no payload**. The server already knows what the player is morphed into, and trusting a client-supplied trait id would let anyone detonate without being a creeper.

### God-power interactions, checked

- Flight vs `GodAbility`'s kinetic-death clamp: no conflict — flight prevents the fall rather than surviving it.
- Fire immunity vs the fire multipliers (`FireDamageQuirk` for everyone, Axel's own reduction): immunity cancels through `ALLOW_DAMAGE` before any `modifyAppliedDamage` multiplier runs, so immunity wins. That is the right way round.
- ~~The fake sunburn cancels only `ON_FIRE`.~~ The sunburn is real as of 2026-09-25 and nothing about it is cancelled, so an undead morph that stands in the open dies of it. Fire immunity still beats it, which is what settles the wither and the wither skeleton.
- Traits are gated on **the morph**, not on the spell book, matching increments 1–2. The book gate belongs with the Shapeshifter ability.

## Increment plan

1. ~~State + manager + sync + persistence + `/morph` + client render + hitbox/eye height.~~ **Built and played.**
2. ~~Block lock,~~ standable collision, break-to-revert. **Built and played**, minus the lock.
3. ~~Borrowed mob traits.~~ **Built and played**, family-derived.
4. ~~The Shapeshifter ability.~~ **Built and played**, as a hotbar-slot character power.
5. ~~The transition between forms.~~ **Built and played** — see Increment 5.
6. ~~Wearing somebody's whole appearance.~~ **Built and played** — see Increment 6.

---

# Increment 4 — Shapeshifting as a character power

> **Built.** Parzival carries it. The morph package was not touched to make it work, which was the
> point of keeping it self-contained.

## It is not an ability on a predicate — it is a power on a hotbar slot

The original brief said to follow `GodAbility`'s shape: a `register(predicate)` and a `tick(player)`.
That was the wrong model, and the reason is worth keeping. `GodAbility` describes things that are
**always true** of a god — resistance, halved magic damage, a clamp on fall damage. Shapeshifting is
not a state, it is an **action**, and an action needs a trigger. A predicate has nowhere to put one.

So powers live in `character/build/power`:

| File | Role |
|---|---|
| `CharacterPower.java` | `name()`, `spellId()`, `onPrimary()`, `onSecondary()` |
| `PowerSlots.java` | `bookKey → hotbar slot → power`; resolves from the player's *selected slot* |
| `PowerNetworking.java` | C2S `power_use` (one byte: which key), S2C `power_menu` |
| `PowerSync.java` | Tells each client which of their slots casts what |
| `PowerSpellCasting.java` | Turns a Spell Engine cast into a power's primary action |
| `client/PowerKeybindHandler.java` | The two keys, and the menus the server opens |
| `client/ClientPowerSlots.java` | Client copy of slot → spell, and the container merge |
| `client/PowerMenus.java` | Menu id → screen |

**Why a hotbar slot and not an item.** Every other trigger in this pack hangs off something held — a
scythe, a rod, a book in a trinket slot. That is right for a weapon and wrong for a god power: it
spends an inventory slot on a thing that is not an object, and the power stops existing the moment
you pick something else up. The hotbar is already nine positions a player switches between without
thinking, and **the selected index is already synced to the server**, so a "which power am I pointing
at" selector costs nothing to build and nothing to send.

**The C2S packet carries a button and nothing else.** Not the slot, not the power, not the form. The
server reads the selected slot off its own inventory copy, the power off `PowerSlots`, the character
off the equipped book. Same rule as `MORPH_TRAIT_ACTIVATE`, same reason: an id on the wire is an id
somebody can forge.

## The spell exists, but it does not fire the power

`cataclysm:shapeshift` is a real Spell Engine spell that exists for what Spell Engine *draws*: an
icon, a cooldown sweep, a key hint.

**It is deliberately not on the book.** An early version stamped it into the book's NBT, copying
`ScorchedEarth.ensureGrantedOnBook`. That was cargo-culted: Scorched Earth needs it because its
trigger *was* a cast from a held sword, whereas this icon comes from the **slot**, via
`PowerSpellSource`, which never reads the book. Worse, the sword `spell_assignments` (since removed)
that exist for Scorched Earth are `is_proxy`, and a proxy container **unions the equipped book's
spell list** — so drawing any diamond or netherite sword put the shapeshift icon on the bar, on any
slot, advertising a power that slot could not fire. `ShapeshiftAbility.removeFromBook` strips it
from books stamped by that build. It does **not** do
the casting, and the road to that is worth recording because two attempts failed.

- **Spell Engine's casting is item-driven, and since 1.10 server-decided.** `SpellContainerSource.update`
  gathers the player's containers and only the **held** item's, if it resolves spells, makes any of them
  castable; the server declares the result to the client, whose bar only shows it, and casts nothing that
  is not in one of the containers. So a power is offered by `PowerSpellSource`: a source of our own holding
  the selected **slot's** spell (its change check, the slot and what it casts, makes Spell Engine work it
  out again on a slot change), and `SpellContainerSourcePowerMixin`, which adds that spell to what can be
  cast just before the result is stored, on both sides (the client from `ClientPowerSlots`, for its
  prediction). Every power spell spends no durability and no item cooldown (`durability: 0`,
  `hosting_item: false`), since whatever is in the slot is only passing through. (Under 0.15 this was
  `SpellContainerSlotPowerMixin` on `getEquipped`, with a memoised container; both are gone.)
- **Right-click was firing the power**, but only with an Arsenal back weapon equipped — because
  Arsenal overrides `getMainHandStack` to return the back-slot stack while drawn, so a normally
  empty power slot suddenly had a usable item in it. Spell Engine gives the *first* spell on the bar
  to the use key. `SpellHotbarPowerBindingMixin` puts the finished bar right after `update`: each power's
  slot bound to its own key (X) and moved out of the use key's place, which is only ever looked at on a
  right-click.
- **But Spell Engine then will not fire it either.** Its input pipeline groups slots by the key
  *category* they were built from, and a slot carrying a foreign keybinding falls outside every
  group `handle()` walks. So the binding change is used for what it reliably does — removing
  right-click — and the firing stays in our own packet, where it always worked. The cast's sound and
  its cooldown are reproduced in `ShapeshiftAbility.announce`, the cooldown through **Spell Engine's
  own manager** so the icon still sweeps.

`SpellHelper.attemptCasting` checks the registry, the cooldown and ammo — **never whether the caster
owns the spell**. The book gate in `PowerSpellCasting` is the only thing standing between a
hand-written packet and somebody else's powers.

## The keys

| Key | Does |
|---|---|
| `X` | Wear the chosen form, or take it off — tap for the natural length, hold up to ten seconds to choose how long the transformation takes (fires on release) |
| `Z` | Open the form picker |
| `V` | The *form's* own action — creeper fuse, ghast fireball (moved off `X`) |

The icon shows both `X` and `Z` because `SpellViewModel` already carries **two** key hints
(`keybinding` and `modifier`) for modifier-plus-key bindings, and `render` draws the second when
present. So they come out in Spell Engine's own key-cap styling rather than being drawn by hand.
`SpellKeyHintWidthMixin` corrects `width()`, which reports only the *text* width while the cap it
draws also has two edge pieces — with two hints the pair overlapped by exactly those edges.

## The form picker

`character/build/power/morphing/client/screen`, opened by the server so "do I own this power" is answered in one place.

- **Mobs / Blocks / Players**, searchable, with live entity previews.
- **Search is ranked**, not just filtered: exact → starts-with → word → contains. A plain substring
  match buried the thing you typed.
- **Keyboard navigation** — arrows, Enter, Tab — because the search box already owns the keyboard.
- **Players** lists who is online and resolves any typed name through the server (`UserCache`, then
  Mojang), so Notch works on a server he has never touched. The client only ever sends a **name**;
  letting it hand over a `GameProfile` would let it pair any uuid with any name.
- **Previews are clipped to their cells.** Scaling comes from the hitbox, and plenty of models are
  much larger than theirs — a dolphin's box is under a block long, its model about three.
- `PickerTheme` holds every colour, neutral by default. `withAccent(colour)` is the whole
  extension point for per-character themes.

## Variants

`MorphVariants` — sheep colours, cat breeds, villager professions, tropical fish.

**Mostly derived.** `VariantHolder<T>` covers cat, rabbit, horse, fox, mooshroom, axolotl, parrot,
frog, llama, tropical fish and shulker: read the variant off a probe, inspect its *type*, take the
value set from an enum's constants or a registry's contents. Only **sheep**, **villager** and
**panda** are named individually.

Three traps, all paid for:

- **A variant travels as a name, never an index.** Positions only agree when both sides build the
  list identically — the `DataTracker` assumption again.
- **`DefaultedRegistry.getId` never returns null.** It answers with its own default id for anything
  it does not contain, so searching the root registry for "who owns this value" matched the first
  defaulted registry and offered a frog a grid of game events. The fix is a round trip: ask the
  registry to hand the value *back*.
- **Tropical fish carry pattern and colour in one packed int.** `VariantHolder` reaches only the
  pattern, so setting it left both colours white and every fish invisible against itself.
  `COMMON_VARIANTS` and an invoker for the packed setter fixed it — and gives vanilla's real names,
  "Clownfish" rather than "Kob White Orange".

**Datapack definitions** (`data/<pack>/cataclysm_morph_variants/<ns>/<mob>.json`) are the escape
hatch for mods we cannot compile against, using the one interface every entity implements whether it
means to or not: it serialises itself. Safe because the NBT is pack-authored — the wire still
carries only a key. An optional `required_mod` skips a file when that mod is absent.

Vanilla Backport is supported this way with **no code**: its entities implement their own
`VariantDataHolder`, but `VariantUtils.VARIANT_KEY` is `"variant"` holding a resource location, so
`{variant:"minecraft:warm"}` is enough. Note the namespace — it registers under **`minecraft`**, not
its own mod id, deliberately matching real 1.21.5.

## The proxy was the mistake

A player morph used to be drawn as a second `OtherClientPlayerEntity`. It worked, and then produced a
bug for **every** piece of state a renderer reads off an entity, because **a proxy is never ticked**
and everything vanilla derives during a tick sits at zero:

| Symptom | What was actually zero |
|---|---|
| Legs did not swing | `limbAnimator.pos` |
| Cape held straight out sideways | `capeX/Y/Z` (advanced in `updateCapeAngles`) |
| Would not crouch | `getPose()` (set in `updatePose`) |
| Swam bolt upright | `leaningPitch` (set in `updateLeaningPitch`) |
| Stood up in a boat | `hasVehicle()` |
| Second skin layers missing | `PLAYER_MODEL_PARTS` |

Each was fixed by copying one more field, and each fix revealed the next. None of it was necessary: a
player form is drawn by `PlayerEntityRenderer` reading a player entity, and the wearer **is** one.
Vanilla now draws the real player and only four questions are answered differently — skin, cape,
elytra, slim-or-classic. Nothing is left to keep in sync, so nothing is left to forget.

`EntityRendererMorphMixin` substitutes the borrowed name in the rendered label (with the wipe during a
transformation). Since Increment 6 the server-side display name follows the face too — chat, death, join
and leave, the tab list — while the profile name that commands resolve does not; see *Increment 6 › Names*.

**Mob forms still need a proxy** — a zombie model has to read a zombie — so the field-copying lives
on for them, plus `LivingEntityRendererMorphMixin` for the boat/horse case.

## Still open

See *Status at a glance*: Parzival and Kjenta carry the power (Kjenta since 2026-10-17), and it has no
limits beyond its cooldown.
Scorched Earth has since moved onto a hotbar slot of its own (see *Scorched Earth moved off the sword*).

---

# Increment 5 — the transformation between forms

> **Built and play-tested.** Changing form used to be a cut. It is now a timed, synced process: both
> bodies drawn at once and geometrically clipped against two travelling rims, a hard-edged band of light on
> the seam, light spilling off that band, all of it following the body's pose.

## The reference, and what it actually is

The look is Loki's transformation: a band of light travels over the body, and **behind the band the
appearance has already changed**. What matters is what it is *not* — there is no cloud of particles hiding a
swap. The change happens on the surface of the model, and the body stays visible throughout. A particle
shroud is the cheap version and reads as a smoke bomb.

**Grayscale on purpose.** Colour belongs to the character, exactly as `PickerTheme` decided for the form
picker, and arrives the same way when a second god carries the power. `MorphTransitionRenderer.COLOUR` is
the single constant.

## Timing

`MorphTransition` lives on `MorphHolder` beside the form, because the size and eye-height hooks are common
code on both sides. **The form swaps once**, on a single tick; the fit check happens before anything starts
(a transformation that cannot finish would need a failure path to sync); the player stays mobile and
unprotected, for the same reason the block-morph lock was cut.

**It syncs as a start, not as frames.** S2C carries `(entityId, from, to, duration, swapTick, elapsed,
seed)` once; both sides count their own ticks. Elapsed lets a viewer who starts tracking mid-change join it
where it is. The **seed** is rolled once on the server so every viewer sees the same rim shapes and two
changes between the same forms do not.

**Two phases at a fixed rim speed**, derived from distance rather than chosen as a duration:

| Phase | Runs until | Bounds |
|---|---|---|
| **Consume** | the body being left is fully eaten, at `RIM_SPEED` 0.065 blocks/tick | 20–45 ticks |
| **Reveal** | the body being taken is fully uncovered | 4–30 ticks |

- **`swapTick` is when the old body is fully consumed, not the halfway point.** Halfway erased a player
  turning into a giant within a few ticks, extremities first — "the armour disappears at the start". For a
  player becoming a player the swap lands at **83%** of the change.
- **The reveal accelerates out of the consume phase** at the speed the consume phase ended on, so the rims
  do not jolt at the changeover — doubly visible because the camera moves to the new eyes on that tick.
- **`EXTRA_REACH`** (one block) covers what a hitbox does not measure — a weapon above the head, a helmet —
  or those are cut away instantly when normal rendering resumes.
- **The reference height must not move.** Everything reads `MorphTransition.heightOf(form)`; the live box
  swaps mid-change by design, and anything derived from it teleports. The sweep opens at the middle of the
  body you currently *are*.

**Hold `X` to choose how long it takes.** The key fires on release and reports how long it was down; the
change lasts that long, **floored at the length it would have had** (a tap is unchanged) and capped at 200
ticks. The split keeps the ratio the two forms imply — a held change is the derived one played slower. Both
`isPressed` (to time a hold) and `wasPressed` (to catch a tap inside one tick) are needed; `ofHeld` clamps
server-side, since the duration arrives from a client.

**The glow's envelope is a trapezoid**, rising and falling over the first and last 15%. A half-sine dims
through the whole second half, so a change into something large faded its rims while they were still
crossing the body.

## The two forms are cut, not faded

**A hard cut cannot be done with a vertex alpha.** Both `rendertype_entity_cutout` and
`rendertype_entity_translucent` open with:

```glsl
vec4 color = texture(Sampler0, texCoord0);
if (color.a < 0.1) discard;
color *= vertexColor * ColorModulator;
```

The discard tests the **texture's** alpha, before `vertexColor` applies, so nothing on a vertex can remove a
skin fragment. The first attempt faded on a translucent layer and you could see through a body into its own
inside.

`FormClipVertexConsumer` sees **every vertex of every quad** and clips the polygons (Sutherland–Hodgman): a
face crossing the cut is trimmed, one past it is dropped. A quad can come back a pentagon, which is fanned
back into quads. Positions interpolate in view space and are classified in the body's space; the two differ
by an affine transform, so the crossing point is the same point.

**Two walks of the body.** The arriving form owns the slab between the rims (two half-spaces, one walk).
The departing form owns everything outside it — two disjoint regions, which Sutherland–Hodgman cannot cut in
one region because "outside a slab" is not convex. So the clipper takes its regions as an **or of ands** and
emits a face once per region it survives: still one walk. It was seven renders once; two is the floor,
because the two forms have different skins and models. A walk whose rims have run off the body cannot draw
anything and is skipped (`reaches`/`holds`, with a deliberately generous margin).

**`getBuffer` must be asked every time.** `VertexConsumerProvider.Immediate` tracks one current layer and
flushes the previous one when it changes; a cached wrapper handed back a builder vanilla had already drawn.
Armour exposed it — HEAD, CHEST, LEGS, FEET alternate `layer_1, layer_1, layer_2, layer_1`, so only a
chestplate *and* leggings vanished.

**The shadow is clipped, never lit.** It shares the body's vertex format, so the clipper catches it. Clipped
is right — it thins away with the form, and the two walks keep complementary halves so it is drawn exactly
once. Lit is wrong: a rim across a ground quad is a bright line across the floor. `FormClipProvider.lights`
separates the two.

**The seam light fades out at the feet, for the same reason** (2026-09-24). The band was kept off the ground
by the rule above, but the plate is a sheet at the rim's own height: a rim that has travelled down to the
feet lays it flat on the floor, where an additive sheet reads as a bright ring across the entity's shadow,
with the rays as streaks beside it. Tinting the effect is what made it obvious — white light on the ground
passes for a highlight, green does not. The band is not faded: that one is on the body, where it belongs.

**Measured by how far the light hangs, not by the rim's height.** The first fade used a fifth of the body's
height and the glow came straight back, because neither the plate nor the rays stay at the rim: the plate
leans outward along the surface and a downward-facing one tips it under the rim by most of its reach
(`plateReach` × (`plateSlant` + `PLATE_NORMAL_TILT`) ≈ 0.9 blocks for a player), and the lower rim's rays
lean down by their own length. The fade now starts while the rim is still that far up, and only for the rim
travelling **down**, and only while the body is upright — the upper rim's light leans away from the floor,
and a body lying down has its own idea of which way is up.

**The clipper carries ETF's interface.** See *Solved: the eyes* below — a plain wrapper silently disabled
ETF's emissive layer.

## The rims follow the body's pose (`MorphPoseFrame`)

The rims are planes, level in whatever space they are computed in, opening from half the standing height.
That space was the entity's — level with the world, feet at zero — which is only the body's own space while
standing:

- **Swimming, crawling, gliding, the riptide spin, sleeping** rotate the whole model onto its side, so level
  planes cut it lengthwise instead of running from the middle out to head and feet.
- **Crouching** rotates nothing, but drops the model an eighth of a block and folds it to about 1.5.

**The pose is read from the renderer, not rebuilt.** `LivingEntityRendererMorphMixin` takes the matrix
at the head of `LivingEntityRenderer.setupTransforms` (every branch of the player override calls it first,
before rotating, and it carries the body yaw) and again *after the call site* in `render` (the tail of the
base method is reached mid-override, before the swim and glide rotations). The difference, with the yaw
rotated back off so the waves still stand still as a body turns, **is** the pose — whoever wrote it. Captured
only for players and only inside the world render (a GUI preview poses the model for the screen). Last
frame's pose is used, since the rims must exist before the body is drawn; a capture older than 0.25 s counts
as none.

Everything — clip, band, profile, seam light, dynamic light — runs in that upright body space. Crouching is
heights rather than space: both ends player-shaped gives feet at −0.125 and a scale of 1.625/1.8. **Player
shapes only**: a mob form is drawn through a proxy with its own posture; the crouch fit needs both ends to
be players.

## The rim band

### The edge lives in the texture, because a vertex can never hold one

A brightness per vertex falling off with distance produced a soft glow no tuning would sharpen, because
**vertex attributes are interpolated across a face**. Texture sampling is per fragment, and with
nearest-neighbour filtering a sharp row stays sharp. So the vertex carries a **coordinate** and the texture
decides what is lit:

| Axis | Carries |
|---|---|
| **V** | height relative to the rim — `v = 0.5` *is* the rim |
| **U** | position across the body, indexing quantised grey noise |

`morph_transition_rim.png` is 16×64 and **only rows 31 and 32 are not transparent**. The V window is
`lineThickness / (2/64)` blocks, so those two rows are exactly the configured line.

**The band is the crossfade's own geometry.** It used to be a third render of the whole player to draw a
two-pixel line. `FormClipVertexConsumer` now forwards every vertex it receives — unclipped, since the band
lights the silhouette of the whole form — to a `BandVertexConsumer`:

- **One consumer for both rims**: the transform is the same transform. (Two consumers transformed every
  vertex twice — `bandVerts` once exceeded `verts`.)
- **Height first, the rest only if it survives.** Height decides whether a face can light anything; almost
  none can, so two thirds of the matrix arithmetic was being thrown away.
- **Faces that cannot reach a lit row are dropped.** Additive with a transparent source adds zero, so it is
  the same picture without the work — and was most of the original frame-rate collapse.
- **Recorded, then written once** (`DeferredVertexBuffer`), because the band draws on its own layer and
  Immediate flushes on every layer switch.
- **Arriving lights the body; departing lights its gear, and its body only when the forms differ in shape**
  — so gear being taken off gets an edge too, and no silhouette is glowed twice.

**Additive ignores alpha.** `ADDITIVE_TRANSPARENCY` is `blendFunc(ONE, ONE)`: the band's fade lives in its
vertex *colour*, which additive multiplies in, never its alpha. **The greys stop short of black**, because
colour will arrive by multiplying through a character's accent and black times anything is a dead pixel.

### What gets a rim

**Ask the render pass, not the texture.** Classifying body versus gear by texture failed four times, the
last silently (ETF's runtime-built `etf_skin:<uuid>.png`). Structurally, `LivingEntityRenderer` draws the
model and then walks its feature renderers — armour, elytra, capes, held items, trinkets, cosmetics are
features by construction. `FeatureRenderer.render` is abstract, so the **call site** in the loop is
redirected (`LivingEntityRendererMorphMixin`).

**A piece is rimmed when it is DIFFERENT, and for no other reason.** Movement — a slim rig against a wide
one, a cape on one side only — survived three rounds of this bug and now decides nothing (`arms` and `back`
are still computed, for the `gearMotion` diagnostic). Per piece:

| Piece | Named by | Compared by |
|---|---|---|
| Armour | `ArmorSlotScopeMixin` brackets the four `renderArmor` call sites | the slot's stack |
| Held items | `HeldItemFeatureRendererMorphMixin`, handedness resolved against the entity | the hand's stack |
| Trinkets and artifacts | `BorrowedTrinketComponent.forEach` claims the slot | per accessory slot |
| Cape | its own question | **by texture**, not presence |
| Arsenal back weapon | `MorphRenderScopes` from Arsenal's feature renderer | the back stack |

Stacks are compared with `Damage` and `RepairCost` dropped and enchantments sorted, so a point of durability
is not a change. A look whose skin has not downloaded answers "not different": **unknown is not the same as
different**. The whole answer is worked out once per transition instance, not per frame — copying and
normalising every stack per frame was the frame rate scaling with how much somebody wore.

**Known limitation:** an item model is a mostly transparent quad, and the band replaces every UV, so it
crosses the bounding rectangle rather than the shape. Accepted: a bar across a weapon reads as the effect
passing over it. A white copy of the atlas was built and cut.

**Kept for later:** the per-vertex version gave a soft white flash swelling over a whole body — wrong verb
for a transformation, right one for a resurrection. Four lines to recover.

## Sway — the rims are shapes

`config/cataclysm/morph_sway.json`, re-read a couple of seconds after an edit, because the right shape is
something you turn with the game open. **Off by default** (`amplitude` 0 is the level cut).

- **The shape is per rim, applied when each plane is tested.** A vertex carries its position and angle;
  the offset comes from that plane's own `MorphSway.Rim`. Warping the shared height instead forced both rims
  to be one curve.
- **The rims differ.** The upper rim's crests sit a *quarter* crest round from the lower's (half is the same
  curve upside down), each rim draws its own variant from the seed, and three harmonics — whole multiples, so
  all close at the wrap — are pushed out of step so the silhouette changes rather than merely turning.
- **Parts move faster** (`speedVariation`): a lead that grows with the travel, two lobes, front and back
  arriving before the sides. **Thicker and thinner** (`thicknessVariation`): pixelated, in halves, so a
  two-pixel band is one, two or three rows and never a partly lit one.
- **`waves` must be a whole number.** The shape is a function of angle, which wraps; a fraction leaves a tear
  straight up the body.
- **A curve is only as curved as the geometry.** A torso face is one quad, and a sine sampled at two corners
  is a straight line — so under sway, faces a rim can cross are cut into cells first: one flat step per rim
  pixel in pixel mode (every corner of a cell takes its centre angle), pieces per crest when smooth, at most
  `smoothness` per edge. **`smoothness` is very nearly the price of the effect.**
- **Judge a face against where the rim is beside it** (`offsetRange`, 64 buckets of the 1024-sample table),
  not how far it strays anywhere — faces whose corners span more than half a turn wrap the axis and fall back
  to the whole-body bound.
- **The travel is continuous.** It once snapped to the pixel grid, which reads as texture at a normal pace
  and as a stutter over a ten-second hold. The pixel look lives in the silhouette, where `offsetAt` snaps each
  angle's offset; only the height they sit at glides.
- **Sized to the form** (`formScale`, height/1.8 clamped 0.75–8): line thickness and wave amplitude scale;
  **the pixel grid does not**, because a grid that resizes with its subject is a change of resolution.
- **The shape is a value passed in, not re-read per pass** — the clip and the band must ask the identical
  question of identical numbers, or the light sits a hair off the cut.

## The seam light — a plate and soft rays

Light spilling off the band: a sheet along each rim and a seeded scatter of very soft rays standing on it.

**The history is short and one bug long.** It began as "god rays" — shafts thrown out from the rims — and
went through a narrowing strip (spikes), a widening one (fins) and triangles copied from the ender dragon's
death rays, all rejected. Under all three, the layer blended with `ADDITIVE_TRANSPARENCY`, which **ignores
alpha**, so every fade drew solid white. `SEAM_LIGHT` uses `LIGHTNING_TRANSPARENCY` (`SRC_ALPHA, ONE`), the
dragon's own blend, with `POSITION_COLOR` and no texture: alpha is the only fade.

### Attached to the rim as drawn (`MorphRimProfile`)

Placement went through two failures. A cylinder sized from hitboxes fits only a player standing up. An
outline — furthest radius per slice, interpolated — follows poses but floats: between an arm and the torso it
jumps, and a ray on the interpolation stood in the gap on neither.

**The band now reports where it lit.** Per rim, 96 slices of angle; each keeps an actual lit point (the
outermost, which is on the silhouette) and the model's own normal for that face, taken through the inverse
camera rotation and renormalised — a computed normal's sign depends on winding, which modded models break. A
piece is reported only if **the lit line itself** (1.1 texture rows either side of the rim) overlaps the
heights it covers, and its height is clamped into that range: the rim's height up the side of a body, the
face's own height on the top of a head. Reporting every cell that passed the margin-padded test floated rays
a sixth of a block above flat faces.

### The plate

A sheet running point to point along the rim, brightest on it and fading out over `plateReach`, not drawn
between neighbouring slices further apart than their spacing explains (arm to torso). A slice at the end of
a stretch keeps half its light. The part inside the body is hidden by the body's depth, which is what makes
it read as light leaving a seam. It leans with the surface — lifting by the normal's upward part, so on the
top of a head it rises at 45° — and **sweeps**: the rim going up starts tilted down and ends tilted up, the
rim going down the opposite, by `plateSlant` at the ends, with each part of the rim running up to a fifth of
its travel ahead of or behind. A sheet seen edge-on dims toward that angle.

### The rays

Seeded per change and stratified (each keeps to its own slice; pure randomness clumps), with jittered length,
width and brightness, each breathing slowly on its own clock. **A ray shines along the surface it stands
on**: the rim's travel projected onto the face's plane, tipped out of it by a quarter (the sweep adds or
takes up to 0.2). Upright face: straight up. Tilted face — a bowed head, a crouch — up that face's slant. A
face turned to meet the travel, like the top of a head: nothing is left along it, so the ray points straight
out of it, up. One formula, no special cases. Rays turn about their own length to face the viewer, and a
downward ray is shortened to stop at the feet (while upright) so its fade still finishes.

**Soft both ways.** Seven rows and seven columns: a bell across (a tent still had a shoulder the eye found),
the peak eased in over the first tenth rather than sitting on the root (which put bright dots along the rim).
Rays and the plate's front dim on faces turned toward the camera — soft light over somebody's chest reads as
haze, not light off their edge.

**Why rays cannot cross.** Near the silhouette a near-side and a far-side ray land on the same screen spot;
if their leans differ they draw an X. The lean varies only smoothly and slightly around the body.

### Smoothing, and telling a flicker from a departure

One frame of the profile is exact and too honest: a slice misses a pixel row and its ray blinks. The easing
that fixes that must not also make light linger:

| What | How |
|---|---|
| A slice's point and normal | ease toward the measurement; height never eased (it is the rim's exact height); normal slower, so a cuboid corner is a bend |
| A slice jumping to another part of the body | snaps there, presence dipped to 60%, so the ray fades back in rather than sliding through air |
| A dark slice **with lit neighbours** | a dropout: held through a short grace, then faded at the change's pace |
| A dark slice **whose neighbourhood is dark** | the rim has gone: out in 0.035 s, no grace |
| A ray's shown brightness | soft on the way in, at most 0.04 s on the way out |

**Paced two ways.** By the change's length (`paceOf`: full times at 120 ticks, down to 30% for a tap), and
stretched by **how long the rim takes to cross one of its pixels** — on a ten-second hold the rim spends a
quarter of a second per row, and fixed easing finished each step long before the next, so the light hopped.
Caps keep a stopped rim from freezing the light.

### Drawn after clouds (`MorphLateGlow`)

Band, plate and rays all write colour only, no depth, so the body never hides them — and vanilla draws
clouds, translucent water, particles and weather *after* entities, which painted straight over the glow. They
are recorded during the entity pass and drawn in `WorldRenderEvents.LAST`, still depth-tested. The vertices
are already in the camera's rotated space, so they replay unchanged. Deferral is on only between `START` and
`LAST` — GUI previews draw after the world and go straight out — and `END` switches it off in case `LAST`
never ran. The hurled weapon's trail was moved to the same place for the same reason.

### Fabulous, Sodium, Iris and shader packs

Three separate bugs, each found by reading the game's and Iris's bytecode rather than guessed at. None of
them adds a mixin.

| Where | What was wrong | Fix |
|---|---|---|
| **Fabulous** | Fabulous merges water, particles, clouds and weather in a post pass just before `LAST`, and that pass writes back into the main framebuffer by clearing it, depth included, and drawing a screen quad. The depth a `LAST` draw is tested against is no longer the world. | `LateWorldDraw.prepareDepth()` copies the depth back from Fabulous's translucent framebuffer — opaque world, entities and translucent blocks — once a frame, only on a frame with something to draw. Clouds, particles and rain have no depth there, so a cloud truly *in front of* the glow no longer covers it. |
| **Shader packs — buffer** | Iris swaps the world's entity buffer for `FullyBufferedMultiBufferSource`, whose `draw(RenderLayer)` is an empty method. The late glow, the hurling trail and the Bloodspark arc all asked it to draw their layer, and the vertices waited for the next frame's entity flush. | All three draw through `LateWorldDraw.consumers()`, an immediate buffer of our own. |
| **Shader packs — shadow pass** | Iris draws every entity again from the sun, inside the world render, through `EntityRenderDispatcher.render` — so through the crossfade, while the glow is being recorded for `LAST`. It would have replayed from the wrong camera, and stepped the light's easing twice a frame. | `IrisCompat.renderingShadowPass()`: the crossfade still runs in that pass, so the shadow transforms too, but no band, plate or rays; `MorphPoseFrame` ignores that pass. |
| **Shader packs — band program** | A pack replaces programs by which vanilla program a layer names. The band names the entity translucent program, which packs shade as a lit surface. | `MorphTransitionRenderTypes.band()` picks `BAND_SHADER_PACK` — the same layer on the eyes program, which packs draw as light — when `IrisCompat.shaderPackInUse()`. Without a pack the band is unchanged. |
| **Shader packs — rays over water** (seen in Solas V3.7) | Solas has no lightning program, so Iris gave the plate and rays Solas's *entity* program. That writes a material buffer (`colortex3`) with full alpha besides colour, and additive blending applies to every buffer — so each ray triangle, faint edges included, added to the material data behind it. Solas marks water in that buffer, so water behind the rays lost its mark and was drawn as something else: a patch shaped like the rays. | `seamLight()` picks `SEAM_LIGHT_SHADER_PACK`: the eyes program, which packs keep to colour alone, with vanilla's `textures/misc/white.png` and the entity vertex format. `seamVertex` writes the full entity overload, which the position-colour layer simply skips. Without a pack the rays are unchanged. |

| **Shader packs — trail and arc invisible** | Both are Lodestone ribbons on vanilla's `position_color_tex_lightmap` program, which Iris does not replace. For every program it does not replace, Iris turns colour and depth writes off while a pack draws the world (`MixinShaderInstance` → `DepthColorStorage.disableDepthColor`). Both effects drew nothing under any pack. | `HurlingTrailRenderTypes.TRAIL_SHADER_PACK` and `BloodsparkRenderTypes.ARC_SHADER_PACK`: same texture, blending and mask on the eyes program. Lodestone still writes position-colour-texture-light; `EntityFormatVertexConsumer` collects it and writes whole entity-format vertices. Without a pack both are unchanged. |

**Which packs were read, and what they do.** Only Solas V3.7 and Complementary (Reimagined r5.7.1, Unbound
r5.8.1 — the two share the same eyes and refraction code) — the packs this server actually uses.

- **Solas** has no lightning program; Iris fell back to its entity program, which writes material data — the
  water bug above. Its eyes program writes colour only (`texture × colour`).
- **Complementary** has a lightning program, but the eyes program is now used under every pack anyway. Its
  eyes program writes colour only and brightens by `pow(1.5)` with tweaks for enderman, warden, breeze and
  copper golem eyes: plain white comes out exactly white, the white-ish trail is unchanged, and the
  Bloodspark's reds and purples come out hotter than without a pack. Neither edition overrides the eyes
  program's blending.
- **Complementary's water refraction** runs in `composite1` only at detail quality **High**
  (`WATER_MAT_QUALITY 3`; the default is Medium). It re-samples the colour buffer at a small noise offset
  wherever the water material is — and anything drawn at `LAST` is in that buffer, so rays over water
  shimmer by a pixel or two at High. Not fixable without writing the water material ourselves, which would
  be the Solas bug again.

`IrisCompat` is reflective (`IrisApi.getInstance()`), not a compile stub: the stub's static `getInstance()`
would shadow Iris's real one in the dev client and answer "no shaders" forever.

**Sodium needed nothing new.** It replaces the model-part vertex writer only when the consumer is a
`VertexBufferWriter`, and falls back otherwise — the reason the clipper has always worked under it — and it
leaves the world render's order alone. With Iris installed, Iris switches off Sodium's entity mixins anyway.

## The first-person arm

`render` skips your own body in first person on purpose — the camera is inside the model and an additive
layer drawn from there whites out the screen — which left the one viewpoint that never misses a
transformation showing nothing. `drawFirstPersonArm` (hooked on `renderRightArm`/`renderLeftArm`) cancels
vanilla's arm and runs the body's two passes and band on it:

- **Measured in the arm's own space.** Inverting the pose matrix lands in model space, where the arm runs
  along Y; the axis is read from the model (`cataclysm.accesswidener` pivot and cuboid), because in arm space the
  limb hangs off to one side and a wave evaluated around the space's origin was a straight line.
- **The renderer is resolved per pass**, so a wide arm dissolves into a slim one.
- **The sweep is scaled into the arm's length** (and ×1.35, since part of the arm is off screen), so its rim
  reaches the fingertips as the body's reaches the head. The sway is scaled to the arm too.
- **Artifacts gloves come for free:** Artifacts draws them at the tail of the same arm methods through the
  provider it is handed, so each pass clips them.
- **A subtle flare:** the arm's band reports into its own profile (`MorphRimProfile.ARM_FRAME`, keyed per
  arm) and `MorphSeamLight.renderArm` draws from it with a smaller `Look` — a third of the rays, 18% of the
  length, faint plate, and face dimming at 0.35 instead of 0.85, since from behind your own eyes nearly every
  visible face of the arm points at you.

## Everything else the transformation touches

- **The name label is wiped left to right** in step with the change (`MorphNameTransition`) — the last hard
  cut left in the effect.
- **The rims light the world** through LambDynamicLights (`MorphDynamicLights`, on its own entrypoint, so
  absent means never loaded). A `LineLightBehavior` at each rim's own height — an entity light would sit at
  the feet — placed through the pose frame. **Its performance story is the grid:** LambDynamicLights re-meshes
  every chunk section in a light's box whenever `hasChanged()` says yes, and a continuously moving rim said
  yes every tick. Positions snap to half a block and luminance moves in steps of two; `lightMoves=` in the
  perf line is that ratio. Brightness rides a half-sine hump and dims as a rim leaves the body.
- **The kit changes hands a quarter of the way in** — see Increment 6.

## Performance

`[MorphPerf]` prints roughly every two seconds while a change is on screen, nothing otherwise:

```
[MorphPerf] frames=86 fps=54 idle=59 worst=18.22ms slow=40 | third=8.71ms/frame (setup=0.03 arriving=6.68 departing=1.84 band=0.09) walks=2.0 | first=0.00ms/frame draws=0 | cells=6143 bandFaces=2252 verts=24360 bandVerts=18521 layers=42 lightMoves=21/64 | pixel=true ratio=16 smoothness=8 rim=true amplitude=0.2
```

(A heavy window — a kitted form at `pixelRatio` 16 with sway on, the most expensive combination tested.)

`fps` against `idle` is the drop; `third`/`first` are this code's milliseconds in third and first person;
`worst`/`slow` catch stutters an average hides. Where the cost went, in the order it was found:

| Finding | Fix |
|---|---|
| The body was walked up to **seven** times a frame | band rides the crossfade's walk; rims share one consumer; departing regions merged → **two walks** |
| The band transformed every vertex of the body to draw two rows | height-first test, faces that cannot reach a lit row dropped |
| Gear analysis copied and normalised every stack every frame | worked out once per transition instance |
| LambDynamicLights re-meshed chunks twenty times a second — invisible to the render timings | half-block grid, luminance steps of two |
| A 40–50 ms first frame, once per session — the JVM compiling the consumers | `MorphRenderWarmup` sweeps 12,000 invented quads through both edge modes and the deferred buffer at client start |
| Subdivision against the whole-body bound | `offsetRange` per face — halved the work, did not move the frame time: the real cost was a fixed per-walk cost |

Settled third-person cost is now typically 1.5–5 ms a frame, reaching 8–9 ms in the heaviest windows, depending on what both forms wear and how much of them sits near a rim; smooth mode
costs more cells than pixelated; and the two forms of a change are rarely equally expensive, so one
measurement of "a transformation" depends on whose face is at each end.

## The transformations' looks: default, mischief, chaos (2026-10-17 and 2026-12-08, user's requests)

Shapeshift is Parzival's and Kjenta's (`KjentaCharacter.register` assigns `ShapeshiftAbility.INSTANCE`
to her last hotbar slot, as `ParzivalCharacter` does), and a change is drawn as its changer's
transformation, a look named like a title card:

- **default**, everybody's whose style names no other, and any change with no character behind it
  (2026-12-08, fourth round), Kjenta's since: there for the user to tune ("Ill look at a default look
  myself, and tweak it until its right"). It starts as mischief's line and light, in white where a change
  has no colours of its own; every character has colours, so in practice it is in theirs.
- **mischief**, the Mischief God's, Parzival's: the look as it was tuned before it had a name. A line curling round the
  body in smooth waves (amplitude 0.2, three crests), soft rays: lime and yellow until 2026-10-19, now
  Parzival's green (`#62EB69`, rays `#C6FFC0`; see Sorcery's fourth round). Kept his when the domain styles
  were taken off ("Except for parzival's morph transition").
- **chaos**, Kjenta's until 2026-12-08 (the Chaos God's), nobody's now, kept in the file to be picked; at
  twice the speed (`pace` 2): no clean edge. Around a purple (`#C878FF`) line
  torn into spikes (`jagged` 0.85), every pixel of the skin flips from the old form to the new at its
  own moment, anywhere within 0.45 of a block of the line (`scatter`), lit as it flips. Re-rolled every
  two ticks (`rerollTicks`), so the pixels near the line flip back and forth like static while it
  passes; the glow stutters (`flicker` 0.45); 28 longer magenta rays thrown about with it, no plate.
  First version (same day) was the torn, re-rolling edge alone; the user asked for pixels changing on
  the skin and for it to be faster.

**Who decides.** The server, once per change, in `MorphManager.beginTransition` (`MorphManager.lookOf`): the look
the changer's style names (`PowerStyle.transformation`: their domains', their character's own over it; since
2026-12-08, before which it was worked out from how their style formed things), unless the config's `characters` map
names their character by hand; `default` for everybody else and any change with no character behind it (an
operator's `/morph`). Until 2026-12-07 it was the `characters` map alone.
The name travels with the change (`MorphTransition.style`, written after the seed in the transition
packet), so every viewer draws the same look; each client draws it from **its own** `styles` entry of
that name, and a name it has no entry for is drawn as `default`.

**The pixels** (`MorphSway.scatterAt`): each pixel cell's cut gets its own random height within the
scatter, from which pixel it is (the cell's centre in the body's space, on the rim's pixel grid) and the
rim's variant. The clipper asks with the cell's centre (`FormClipVertexConsumer`, which now carries the
centre's height as well as its angle) and so does the band, so the light sits on exactly the pixels
flipping. Keyed on the spot of the body rather than the texture, so the old form's pixel and the new
form's there flip together and nothing shows through. A scattering look also cuts faces into rows,
not only across (`cellsAlong`): an edge straight up the body has one angle and was never cut, which left
whole columns flipping as one. The bounds every test uses (`offsetRange`, `maxOffset`) are widened by the
scatter. Checked offline with the real clipper on an 8x12 pixel face at five rim heights: arriving and
departing cover every pixel exactly once (no holes, nothing doubled), a few pixels cut part way.

**The pace** is the server's: `beginTransition` runs the change at the look's `pace`
(`MorphTransition.paced`, both phases in proportion, seed kept); being ejected keeps its own five ticks.

**How chaos is drawn**, all in `MorphSway`: `spike` is the torn edge, points round the body at uneven
heights, alternately up and down, joined by straight lines, blended with the waves by `jagged` (kept
within the amplitude, so the rims' bounds still hold); `seedAt(transition)` mixes the roll number
(`ticks / rerollTicks`) into the seed, so the edge, the clip and the rays lurch on the same ticks for
everyone; `flicker(transition)` is a per-tick factor on the band's, the arm's and the seam light's
intensity and on the dynamic light. Checked offline: mischief comes out as its smooth repeating three
crests, chaos as an irregular edge with about twenty turns round the body, within its bounds, different
every roll. The look is carried in the `MorphSway` record (`style`), which is where the band reads its
colour; the seam light sets its colour before it draws (`MorphTransitionRenderTypes.seamColour`).

**Files.** A file older than version 19 is replaced with the defaults (2026-12-08: new config versions are fine
while the mod is not in use), so the old step-by-step migrations are gone. A dedicated server writes its own copy on
the first change, and only its `characters` map matters there.

## Chaos Morph: Kjenta changes other players (2026-10-17, user's request)

`character/build/domain/chaosgod/ChaosMorph` on her second-to-last hotbar slot, beside Shapeshift.
Players only; never a god (`GodAbility.isGod`, added for this).

- **Primary, looking at a player** (48 blocks, not through walls; the block raycast caps the entity
  one): they become one of her chosen forms at random and are **held**. Again on them rolls again (it
  first released them; the user found that cycling back to the original every other press was wrong).
- **Nothing chosen means back into themselves:** with her list empty, the key brings the player she
  looks at back into themselves and lets them go, and the shockwave does it to everybody it reaches.
  Deselect all is how she lets people go. (For a few hours on 2026-10-17/18 it was a choosable "Their own
  form" entry instead; the user preferred no entry and this default.)
- **Sneak and primary:** a shockwave, 10 blocks: everybody in reach not a god rolls their own form
  (held ones re-roll), or with nothing chosen is brought back. Cooldown 8 s (1 s for a single target). `ChaosWaveEffect` (client) draws it for
  everyone within 96 blocks: an expanding shell of loose purple and magenta pixels, re-scattered every
  two ticks and stuttering, a denser flat ring through the middle, a few vanilla particles, on the
  additive lightning layer; out to full radius in 9 ticks, gone by 16.
- **Held** players cannot change themselves: Shapeshift refuses while `ChaosMorph.isHeld`. A hold ends
  when she lets them go (nothing chosen), or when the form goes some other way (an operator's `/morph off`, a
  block form broken): checked once a second. A form survives death, so a hold does too. Holds and her
  choices are saved with the world (`cataclysm/chaos_morph.dat`).
- **Her victims change in her look:** `MorphManager.beginTransition` takes an optional look, and she
  passes her own (`default` since 2026-12-08; `chaos` before).
- **Secondary: the picker in its choosing mode** (`FormPickerScreen.Chosen`, opened by
  `chaosFromPayload`): a click toggles a form in or out, any mix of mobs, blocks and players. A mob's cell is its default form; each variant is chosen on its own in the popup, or every
  variant at once with Ctrl+click (out again if all are in). Select all takes everything the tab shows
  (after the search); deselect all clears every tab. A purple corner dot marks a cell one of whose
  variants is chosen. Sent when the picker closes, **in parts** of about 20 KB (`chaos_choose`:
  first, forms, players, last): blocks travel as NBT and a select-all of the block tab is far past the
  32 KiB a client packet may carry. The server keeps a form only if Shapeshift would allow it
  (`ShapeshiftSelection.isAllowedForm`, split out for this) and a player only if it knows them (a
  character, someone online, or the world's roster), so a hand-made packet cannot invent a face.
- Spell `cataclysm:chaos_morph` (for the hotbar icon and cooldown sweep); icon
  `textures/spell/chaos_morph.png`, generated: Shapeshift's frame, a figure breaking into pixels.
  "Chaos Morph" is a placeholder name.

## Configuration — `config/cataclysm/morph_sway.json` (version 19)

Per profile. At the top, `characters` (book key → look name, by hand over what their style names; empty by default,
read by the server) and `styles` (look name → the fields below, read by every client). The three built-in looks
(`default`, `mischief`, `chaos`) are always present; more can be added under any name and given to a character in
`characters`, or to a domain's or a character's style (`PowerStyle.Builder.transformation`). A file older than version
19 is replaced with the defaults. Defaults below are mischief's, and `default`'s too but for its colours (white);
chaos's are in *The transformations' looks*.

| Field | Default | Meaning |
|---|---|---|
| `amplitude` | 0.2 | How far a rim strays from level, in blocks. 0 is a straight cut |
| `waves` | 3 | Crests per turn around the body. **Whole numbers only**, 1–12 |
| `detail` | 0.5 | How much of the faster, out-of-step harmonics is mixed in |
| `pixel` | true | Step in whole rim pixels, or curve smoothly |
| `speedVariation` | 0.2 | How far a rim's fast parts run ahead, as a share of its travel |
| `thicknessVariation` | 0.25 | How much the line's thickness varies around the body |
| `lightLuminance` | 8 | The rims' light through LambDynamicLights, 0–15; 0 turns only the light off |
| `rim` | true | Draw the lit line at all. The cut happens either way; off also removes the light and the seam light |
| `lineThickness` | 2.0 | Height of the lit line, in rim pixels |
| `pixelRatio` | 16 | Rim pixels per block (2–64). 16 matches a skin; 32 costs about four times as much per crossed face |
| `smoothness` | 8 | Pieces a crossed face is cut into, 1–32. **Very nearly the price of the effect** |
| `seamPlate` | true | The sheet of light along each rim |
| `plateReach` | 0.7 | How far past the body the plate fades out, in blocks (scales with the form) |
| `plateOpacity` | 0.22 | The plate's brightness (alpha on a layer that adds light) |
| `plateSlant` | 0.25 | The plate's tilt at either end of its sweep, rise per block outward (~14°) |
| `lightRays` | true | The soft rays, and the plate's streaks under them |
| `lightRayCount` | 18 | Rays per rim, 0–64 (the first-person flare uses a third) |
| `lightRayLength` | 0.6 | The tallest rays, in blocks (scales with the form) |
| `lightRayOpacity` | 0.1 | The rays' brightness |
| `rimColor` | `#62EB69` (was `#BFFF00` to version 15) | The edge's colour. Both layers **add** light, so a colour multiplies the texture and can only take a channel away — white is as bright as the edge goes, and an unreadable value falls back to it |
| `rimColorStrength` | 0.7 | How far the **middle** of the line goes towards `rimColor`, 0–1. The colour is strongest along the centre and lets go towards the top and bottom rows, squared so the tint stays in the core: a flat tint read as "very green" rather than as a lit line with colour in it |
| `lightRayColor` | `#C6FFC0` (was `#FFFF00` to version 15) | The rays' and the plate's colour, kept separate because the same tint reads differently on the soft half |
| `lightRayColorStrength` | 0.2 | How far the rays and plate go towards `lightRayColor`, 0–1. Flat across them: they already fade along their own length, and shaping the colour a second way inside that only muddies it |
| `jagged` | 0 | How much of the edge is torn into spikes rather than waved, 0–1 |
| `rerollTicks` | 0 | Every how many ticks the edge's shape (and the rays') is redrawn; 0 for never |
| `flicker` | 0 | How hard the glow stutters per tick, 0–1: never below one minus this |
| `scatter` | 0 | How far, in blocks, each skin pixel may flip early or late (pixel mode only); 0 is a clean edge |
| `pace` | 1 | How fast the look's changes run against their natural length (server-side), 0.25–4 |

## What was closed, and why

- **A custom core shader** was the better-looking option and the one most likely to break under the
  pack's render mods. Worth knowing for anything similar: **Sodium replaces the model-part vertex path**
  (`VertexBufferWriter`), and its `onRender` returns without cancelling when the consumer cannot be
  converted — which is the only reason a wrapping consumer works under Sodium at all.
- **Emissive needed no library.** Additive, fullbright, vanilla render phases were always enough.

## Modded fliers and swimmers: what is derived, what must be declared

`MorphTraits.flies` reads six signals and `swims` now reads five, and between them they cover every
vanilla mob and most modded ones. What they cannot cover is worth writing down, because the failure
is silent — a mob that answers none of them gets no trait and simply cannot fly, with nothing in any
log.

**The vex could never fly, in vanilla, all along.** It is a `HostileEntity` with ordinary ground
navigation and its own inner `VexMoveControl`, and it switches its gravity off in `tick()` — which
never runs on the throwaway probe the classifier builds. Nothing readable says it flies. It is now
declared in `morph/flies`.

**Vanilla Backport's happy ghast** is the same shape: an `AnimalEntity` with its own
`GhastMoveControl`, registered into the `minecraft` namespace. Also declared.

**Added to the derivation** (safe and general, verified rather than assumed):

- flight: a probe built with gravity already off. Only catches mobs that do it in their
  *constructor* — checked against the vex, which does not, hence the tag.
- water: the registered spawn group (`WATER_CREATURE`, `WATER_AMBIENT`,
  `UNDERGROUND_WATER_CREATURE`), a `SwimNavigation`, or an `AquaticMoveControl`. Most modded fish
  extend `WaterCreatureEntity` and were already fine; these catch the ones built on an ordinary base
  class.
- `morph/breathes_water`, the declared escape hatch, mirroring `morph/flies`.

**`/morphdebug traits [entity]`** prints what a form of any mob would be given, and `flies=` /
`breathesWater=` on their own line. With no argument it reports the form you are wearing. This exists
so a gap is something you look at rather than argue about — the same lesson as the FOV round.

## Scorched Earth moved off the sword and onto a hotbar slot

It was cast through Spell Engine from a held diamond or netherite sword, bound by `is_proxy`
assignments in `data/minecraft/spell_assignments/`. It is now a `CharacterPower` on
`PowerSlots.LAST_SLOT` for Grand's book, exactly like Parzival's shapeshift.

**The sword requirement went with it, and had to.** A power bound to a hotbar slot needs *that slot*
selected to be reachable; requiring a blade in the main hand at the same time means the blade has to
live in that exact slot. The two triggers were never compatible — this is not a gameplay call so much
as the one the mechanics leave.

**What that fixes for free.** The proxy assignments are the reason `ShapeshiftAbility.removeFromBook`
exists: a proxy container unions the equipped book's spell list, so anything on the book leaked onto
every diamond and netherite sword. With no proxy assignments left, that whole class of leak is gone.

**One listener, not two.** `ScorchedEarth` no longer registers its own `CombatEvents.SPELL_CAST`
handler — `PowerSpellCasting` already listens once for every power and dispatches by spell id through
`PowerSlots`, which is also where the ownership check lives. Keeping both would have fired the wave
twice. `ensureGrantedOnBook` is gone with it, and `spell_pools/character/grand.json` is empty: the
spell reaches the player through the slot now, not the book.

## Character books say what they do, by hand

`CharacterBookTooltip`, on `ItemTooltipCallback`. Spell Engine lists an item's `SpellContainer`, which
is the right answer for a book somebody has learned spells into and the wrong one here — a character's
powers sit on hotbar slots, deliberately not on the book. So the container is legitimately empty,
Spell Engine legitimately draws nothing, and the player is legitimately confused: the one object that
represents their character said nothing about what it does.

Told rather than derived, but derived from the right place: it reads the book's stamped
`CataclysmSpellBookKey` and asks `PowerSlots.forBook` what that character has, so it cannot drift from
what the keys actually fire. A power added to a character appears with no further work; one removed
disappears. Parzival's book shows Shapeshift, Grand's shows Scorched Earth.

**And Spell Engine's own section is suppressed on these books.** It ends every spell book's tooltip
with "Spells:" and, when the list is empty, "(Use Spell Binding Table to add spells)" — correct for a
book you learn spells into, and wrong for one whose powers live on hotbar slots and whose container is
empty by design. `SpellTooltipCharacterBookMixin` cancels `SpellTooltip.addSpellInfo` at the head for
any stack carrying a stamped book key, and leaves every other spell book alone. Cancelled rather than
filtered afterwards because the lines are Spell Engine's to word: matching them by text would break
the moment it rephrased them, or the moment somebody played in another language. If a character book
is ever given real book spells, this is what will hide them — the fix then is to ask whether the
container has anything in it, not to widen the test.

Two small additions it needed: `PowerSlots.forBook` (safe on the client — assignments are made in the
common initialiser, so the map is identical on both sides) and `CharacterSpellBookAssigner.bookKeyOf`,
which reads the key straight off the stack. Neither asserts ownership; the gate that decides whether
you may *use* a power is still `hasEquippedAssignedBook` on the server.

## The form picker closes on the key that opened it, and on E

The secondary power key and the inventory key both dismiss it. Both mean "put this menu away"
everywhere else, and a picker that only answers to Escape makes you learn a third answer to a question
you already know.

Suppressed while the search box holds the caret, or the letters bound to those keys could not be typed
into it. The box does not take focus on open, so this costs nothing until somebody clicks into it. A
context menu is closed first if one is open, the same way Escape already behaved.

## The bat: three mods, two bugs, one line of scale

Reported as a T-posing bat. It took four wrong states to find the shape of it, and every one of them
looked like the answer at the time.

**Who wants the bat.** Vanilla Backport backports the 1.21 bat — its own `BatModel`, `BatAnimator`, a
common `BatMixin` driving `AnimationState`s, and a `BatRendererMixin` that soft-overrides `render`.
Fresh Animations 1.10.4 ships `optifine/cem/bat.jem`, applied through Entity Model Features.

**The part names settle who is wrong.** FA's root `bat.jem` declares `root`, `outer_left_wing`,
`outer_right_wing` and `feet` — **1.21** names. The 1.20.1 model has `left_wing_tip` /
`right_wing_tip` and no `root` or `feet`. FA's overlays only begin at pack format 22 (1.20.3+), so on
1.20.1 the root files apply: a model written for a bat this version does not have.

| VB option | FA `bat.jem` | result |
|---|---|---|
| on | present | **T-pose** — EMF swaps in FA's model, which animates from `.jpm` and ignores the Java `AnimationState`s VB is setting |
| off | present | animated, **2.9x too big** |
| off | removed | correct size, **no animation** |
| on | removed | animated, **2.9x too big** ← isolates the second bug |

**The second bug is Vanilla Backport's, and it is one line.** `BatRendererMixin.lambda$scale$5`:

```java
ci.cancel();                                 // discards vanilla's matrices.scale(0.35F)
super.scale(entity, matrices, partialTick);  // MobEntityRenderer.scale — an empty hook
```

The scale is cancelled and replaced with nothing, so the bat draws at 1.0 rather than 0.35 — 2.86x,
which is what it measured. Read out of the compiled mixin, not inferred from the symptom.

**Fixed in `compat/BatRendererScaleFixMixin`**, at `priority = 1500` so it is applied last and
therefore runs first: it applies vanilla's 0.35 and cancels, so VB's callback is never reached. That
makes the outcome the same whether their option is on or off, rather than betting on an injection
order that is not ours to set — the same trap as the FOV round, avoided this time by not entering it.
FA's `bat.jem` and both `bat_animations.jpm` stay removed from the pack (backed up as `.zip.bak`) so
EMF has nothing to substitute; FA's other 172 models are untouched.

**Delete this mixin when Vanilla Backport fixes it.** 0.35 is vanilla's own number and almost
certainly the one their cancel meant to replace, but if they later apply a deliberate different scale
this will silently override it instead of rescuing it.

### Correction (2026-09-29): it was never the wild bats

**Everything above was aimed at the wrong bat.** The T-posing bat was **the bat morph**, and it also
happened on **Bewitchment's vampire bat form**. Wild bats were never reported broken. The scale bug is
still real and still fixed, because it applies to every bat. But the table's "animated / no animation"
column describes observations of the morph, not of wild bats, so don't read it as a matrix of pack
settings. After the scale fix, the settings and resource-pack changes did nothing, and that was the
clue.

**The cause.** Vanilla Backport's `BatModel.setupAnim` resets every part to the bind pose, then plays
two `AnimationState`s (fly, rest). Those states start in exactly one place: VB's injection into
`BatEntity.tick()` (`setupAnimationStates`). A bat that is drawn but never ticked never starts
either, so each frame it resets to the bind pose and stays there. Both broken bats are that kind:

- **Our morph proxy never ticks.** `MorphPoses` already says so, and already drives the camel's states
  by hand for the same reason.
- **Bewitchment builds a new bat every frame it draws a vampire.** `BewitchmentAPI.getTransformedPlayerEntity`
  calls `EntityType.create` and `setRoosting(false)`, and `PlayerEntityRendererMixin` copies the
  player's `age` onto it. Nothing ever ticks it.

**Fixed in `compat/BatRendererWingsMixin` → `client/compat/BackportBatWings`.** HEAD of
`BatEntityRenderer.scale`, which `LivingEntityRenderer.render` calls before `setAngles`. It's hooked
from the renderer, not from `ClientMorphs`, so it reaches Bewitchment's bat too; we have no other way in.
For a non-roosting bat it stops `rest` and calls `fly.startIfNotRunning(0)`. A bat that ticks already
has this state, so the call does nothing to it.

- **Start at 0, not at `age`.** `AnimationState.start(n)` stamps `n` as time zero and `update` measures
  from it. A bat rebuilt every frame and started at its own age would sit on the animation's first
  instant forever. Started at zero, the animation runs on `age`, the same clock vanilla's bat flaps to.
- **Priority 1600**, above the scale fix's 1500, so it's applied later and runs before that cancel.
- **Reflective.** VB isn't in the build. `BatAnimator` is found by name and only trusted if `BatEntity`
  implements it. Without VB it does nothing. The vanilla bat flaps off `age` (checked: `setAngles`
  → `cos(age * 74.48451°)`), and a client-built proxy never roosts, since `setRoosting(true)` is behind
  `!world.isClient`.

**Parked (2026-09-30), by decision, and everything reverted.** No bat code remains in the mod.
`BatRendererWingsMixin`, `client/compat/BackportBatWings`, the `/morphdebug` bat lines and
**`BatRendererScaleFixMixin`** are all gone.

The scale fix went too. It only repaired damage this work caused: the pack as found had
`updated_bat_model = true` with FA's bat files, and no size problem. The size bug became visible when
FA's `bat.jem` was pulled. The pack is back as found: FA's zip was restored from its `.bak` (original,
Feb 28, all three bat files present), and `updated_bat_model` is `true`. VB's scale bug further up
is still real in VB's code, but in this pack FA's model keeps it hidden.

A bat morph still holds its bind pose, and so does Bewitchment's vampire bat. That was the original
report, and it is unchanged. What follows is the record of the attempt, so that whoever picks this up again starts from
the runtime diagnostic instead of repeating the static checks.

**What the attempt found: did not work in game, cause unknown.** Same jar confirmed in RL (sha1 match),
no warning logged. Ruled out since then:
- The proxy isn't roosting: it's built client-side by `create(world)` with no NBT, and nothing writes
  the bat flags.
- It isn't hook order: VB's `scale` inject is HEAD at default priority 1000, and the normal size proves
  1500 runs before it, so 1600 runs before 1500's cancel.
- `BAT_FLYING` loops.
- The morph renders through the dispatcher, then VB's `render`, then `LivingEntityRenderer.render`,
  the same as a wild bat.
- No enabled pack ships a bat CEM model (FA is off).
- No mod other than VB and us mixes into `BatEntity`, `BatEntityRenderer` or `BatEntityModel`.

Wild bats share the renderer and the model instance, so the difference has to be per entity. The
lookup used to fail silently. It now logs `[Compat] Bat wings: …` once, and `/morphdebug` prints
`bat: model=…` plus `fly=… t=…ms` for a bat morph. Read it with `BackportBatWings.describe`.

**Pack state to revisit.** FA's `bat.jem` names the 1.21 parts, so it matches VB's model rather than
vanilla's. Its removal (backup `.zip.bak`) may not have been needed. Leave it out until the morph is
confirmed animating, then restoring it is a separate, optional test.

## Character book tooltips: mostly nothing to show

Reported as the books not displaying their automatically assigned spells. Checked against the data
rather than the symptom, and the answer is that twelve of the fourteen have no spells at all:

| character | spell pool | book assignment |
|---|---|---|
| grand | yes | **yes** — `cataclysm:scorched_earth` |
| parzival | yes | no, **deliberately** |
| illager | empty since the raid was cut | no |
| the other eleven | none | none |

- **Grand** is the only book with a spell on it, through
  `spell_assignments/character/grand_spell_book.json` and `ScorchedEarth.ensureGrantedOnBook`, called
  from `GrandCharacter.tick`. That one should appear on hover.
- **Parzival's shapeshift is not on the book on purpose**, and `ShapeshiftAbility.removeFromBook`
  exists to take it back off books stamped by an older build. It is a hotbar power whose icon comes
  from `SpellContainerSlotPowerMixin`; putting it on the book made the shapeshift icon appear on every
  diamond and netherite sword, because the Scorched Earth sword assignments are `is_proxy` and a proxy
  container unions the equipped book's spell list. See that method's note.
- **Everyone else has no pool and no assignment.** An empty tooltip is correct — the content does not
  exist yet.

So there is no tooltip bug to fix here, only content to write. Worth re-checking the day a second
character gets a book spell, because that is the first time the path is exercised twice.

## Cut: the royal raid, the raid horns, and every mob built for them

Removed at the user's call — the raid system is being reworked from scratch, so the old one is not
worth carrying. Gone: `arch_illager/` entire (the manager, the tier logic, the raid-call profiles, the
horn manager, the King's Omen effect, the `/startkingsraid` command), `PillagerRaidHornItem` and its
three items, the ten siege mobs (`royal_pillager_guard`, `princes_guard`, `royal_alchemist`,
`blackpowder_breacher`, `ashen_torchbearer`, `kings_illusioner`, `pillager_prince`, `deadguard`,
`banner_captain`, `royal_vex`) with their registrations, attributes, renderers and assets, and the
three raid-call spells with their assignments and pool entries.

**Kept:** Pillager Plus entire, and `PillagerAura` — which referenced `RoyalSiegeMob` in two
predicates and now names Raiders and Vexes only.

**`registerMonster` went with them.** It existed for these ten and had no other caller.

**One near-miss worth recording.** The glob that removed `*raid_call.json` also took
`spells/raid_call.json`, a plain war-cry spell that is not part of the royal raid. Git said it was
never tracked — so it never existed, and its `spell.cataclysm.raid_call` lang entries were already
orphaned before any of this. Checked rather than assumed, and worth checking again the next time a
wildcard is pointed at a data folder.

**Leftovers swept (2026-09-30).** Found through warnings in the RL log:
- `ModelLoaderMixin` still registered `golden/diamond/netherite_raid_horn_pawheld`, which gave three
  "Unable to load model" warnings on every resource reload.
- The orphaned `raid_call` spell icon.
- The lang pairs for `raid_call`, `pillager_volley` and `kings_decree`. The last two came in with the
  Raid King powerset (`1210acc`), and none of the three spells exists.

A sweep for `raid horn`, `raid king`, `RoyalSiege`, `arch_illager`, `pillager_king` and `raid_call`
now finds nothing. `LivingEntityBadOmenMixin` stays: it keeps vanilla Bad Omen off Pillager Plus
members, so it belongs with Pillager Plus, not with this raid.

**Not ours to fix: `cataclysm:kings_omen missing from registry, but requested!`** It's logged at the
moment Fabric loads the world's saved registry list. The world remembers the effect from when it
existed, and no code asks for it. It's harmless.

## Cut: the last of the costume — milk, shears and wool

`MILKABLE`, `SHEARABLE`, `FUSE_ILLUSION` and `FIREBALL_ILLUSION` are gone, with `MorphInteractions`,
`MorphWool`, `FakeMilkBucketItem` and `Action.SHEAR`. A form copies the mob's biology now, so a trait
whose whole job was to hand back a prop — a bucket of not-milk, a shearing that yields no wool — is
worse than not having the trait.

**The rest of the illusion package went later (2026-10-03).** `MorphIllusions` still held the
activated abilities (a camel's dash, a horse's bound, a rabbit's hop, a goat's ram, an enderman's blink)
and the sniffer's animation timings, all reached through the action key, which had been unregistered
since the rework. It was deleted. The one live piece, the enderman's scatter from water and arrows, is
`MorphTraits.teleportRandomly`. See *The fakes are gone*.

## Performance: the Illager aura was scanning a 192-block cube every five ticks

Reported as "insane" server tick lag — five seconds to a response. Not proven to be the cause, but the
clearest outlier in this mod's own code, found by comparing the two auras that do the same job:

| | Ace, `PiglinAura` | Illager, `PillagerAura` (before) |
|---|---|---|
| pacify radius | 32 | **96** |
| volume scanned | 64³ | **192³ — 27x** |
| cadence | every 5 ticks | every 5 ticks |

A scan box is a cube, so a radius is cubed before it is a cost. At 96 the pacify sweep visited roughly
3,500 entity sections per protected player per five ticks, and the golem lookup — sized
`PACIFY + RETARGET`, so 144 — was a 288-block cube, about 7,800 sections.

Now 48 and 24: an **eightfold** cut on both, still reaching three chunks, which is further than a raid
mob will path from its target. The rest of the file was already careful (lazy golem lookup, staggered
by `player.age`, one shared query per pass rather than one per mob) — the radii were the problem, not
the structure.

**Not concluded.** Nothing here proves this was *the* five seconds. The pack has **Sparkweave** but no
profiler; the honest next step is `spark` and a `/spark profiler` report, which would name the cause
instead of the most suspicious thing a reader can find. Same lesson as the FOV round.

## Cut: vex forms going through walls

Built, never worked in game, removed at the user's call — "technically it's a domain of the vex so we
wouldn't really be able to do this lorewise if we wanted to."

**Kept because the next person will try it.** The vanilla groundwork is all favourable and was
verified in the bytecode, so whatever defeated this was not one of these:

- `Entity.move` short-circuits on `noClip` and sets the position instead of sweeping it against the
  world — for every entity, players included.
- `Entity.isInsideWall` returns false when it is set, so there is no suffocation to suppress.
- `ServerPlayNetworkHandler`'s "moved wrongly" correction is **explicitly skipped** for a player with
  it set, so it does not have to be fought past the movement check.

`noClip` is not synced, so both sides have to set it. Two attempts failed: the first gated it on
flying (which meant walking into a wall did nothing — the wrong fix for `noClip` also removing the
floor, where the right one is `setNoGravity(true)`, which is the line `VexEntity.tick` pairs it with);
the second removed the gate and added the hover, and still did not phase. **The cause was never
found.** The untested suspect, written down rather than asserted: whether `Trait.PHASES` was being
granted at all — the vex has to come from the `morph/phases` tag, which is server data, so a
dedicated server on an older jar would hand the client an empty tag and nothing would say so.
`/morphdebug traits minecraft:vex` answers that in one line and was never run.

**One thing outlived it.** `NoGravity` is written to the player's file, unlike `noClip` — so anyone
who logged out while a vex form was hovering would rejoin floating for good, with the in-memory grant
gone and nothing left to clear it. `MorphTraits.onJoin` still clears no-gravity on every join for
exactly that, and is the only thing that can reach it. `/morphdebug` still prints `noClip`,
`noGravity` and `flying`.

## Solved: a morph's UUID-driven looks re-rolled on every rebuild

The "yellow allay" is not a variant and there is nothing on the server to be. **Effective** — a
client-only mod — swaps the allay texture in the renderer when
`allay.getUuid().hashCode() % 2 == 0`, so half of all allays are gold. ETF picks its random skins the
same way.

A proxy is built with a fresh random UUID and rebuilt whenever the form changes, the dimension
changes or the client restarts, so we were handing those mods a new coin to flip every time: the same
allay form was gold one session and white the next, and an ETF-skinned cow was a different cow each
time. The proxy's UUID is now hashed from the wearer and the form, so it is stable per player per
form, different between players, and needs no knowledge of which mods are installed or what they
read. Nothing is claimed to be a variant; it just stops changing its mind.

## Rafiu's book key is now `illager`

The key, not the character. Changed in four places: `RafiuCharacter.BOOK_KEY`, the path
registered in `CataclysmSpellBooks` (`character/rafiu` → `character/illager`), the registry key
(display name `Illager9` unchanged) and the spell-pool file. The class and its package keep the name
`rafiu`, since only the key answers to the item.

**This also repaired a mismatch that was already there.** The assets had been renamed some time ago
and the code had not: `illager_spell_book.json`, `illager_spell_book.png` and
`item.cataclysm.character.illager_spell_book` all existed, and nothing named `rafiu_spell_book` did.
So the book registered as `character/rafiu` had no model, no texture and no translation — it was the
purple-and-black cube with a raw key for a name. It now matches what was already shipped.

**Settled 2026-10-21.** There are no spell pools any more: Spell Engine 1.10 has none in that form, and the
character books are empty by design, so `spell_pools/` was removed with the move to 1.10.

**Also worth knowing.** A character's face UUID is hashed from the key, so this rename gives Rafiu a
new face — anything saved under the old one (a stored appearance, a morph taken of that face) is
orphaned and will be rebuilt from the account's file the first time it is needed.

**A build trap on the way.** The first jar carried *both* `rafiu_spell_book` and `illager_spell_book`
even though the source only had one, because the renamed and deleted resources were still in the
packaged output. `gradlew build` alone did not clear them; `gradlew clean build` did. Worth
remembering after any resource rename — a stale asset in the jar looks exactly like a rename that
did not take.

## Solved: renaming a character unplugged it — one name was doing two jobs

Renaming the roster in `CharacterSpellBookRegistry` to the players' usernames — `Parzival` →
`EpikParzival`, `Katya` → `MajorKatya`, and so on for all fourteen — left everybody holding a spell
book that did nothing. No error, no log line: the characters simply stopped being characters.

**Why.** The registry's name was never only a label. It is also:

- the spell book's item path, `cataclysm:character/<key>_spell_book`. A miss falls through the
  candidate list to `spell_engine:book`, so you still get **a** book — just not yours. That is the
  "I still have the character book" half of the report exactly.
- the thing compared against each character's `BOOK_KEY` constant, so `hasEquippedAssignedBook`
  answered no for everyone, the per-character `tick` and `onUseEntity` dispatch matched nobody, and
  `PowerSlots` came up empty. That is the abilities and attributes half.
- what `CharacterFaces.faceUuid` hashes into a character's identity, and what `CharacterAppearances`
  files its saved skin and kit under — so a rename also orphans everything saved for that face.

**The fix.** A character now has two names and they are kept apart. The **key** is fixed by the code
(`Parzival`, `Katya`, …) and is what every lookup matches. The **display name** is the username and
is free to change; it is accepted as an alias wherever a name is taken — so `/character MajorKatya`
and `/character katya` both work, and selections already saved under either spelling still resolve —
and it is what `/character` prints, what the picker lists, and what a character's face is worn under.
Renaming somebody is now a one-word edit on the right-hand side that cannot reach the machinery.

**A trap found on the way.** A worn face is a `GameProfile`, and the tab-list packet writes a profile
name with a **hard 16-character limit** — over it, the packet throws while encoding, which drops
every client that can see that face rather than the person who wrote the name.
`Mackenzie_The_Goat` is 18, so it is shortened to `Mackenzie_Goat`; the registry now refuses anything
longer than 16, falls back to the key and says so in the log rather than letting it reach the wire.

**Worth keeping.** This is the same shape as the FOV bug directly above it: a single value serving two
masters, edited for one reason, breaking the other silently. The general rule earned twice in one
session — **an identity and a label must not be the same string**, because sooner or later somebody
will edit the label.

## Solved: the sprinting FOV — five mods inject into one method and the first one to cancel wins

The wolf form widened the view on sprinting, badly — fov option 110 rendered at about 155° — while
walking looked normal. `AbstractClientPlayerMorphMixin` pinned `AbstractClientPlayerEntity.getFovMultiplier` at 1.0
for any mob form, so on paper this could not happen, and several rounds went into proving the pin was
installed: class in the jar, entry in the `client` list, refmap correct, `injectors.defaultRequire` 1
so a failed injection would crash rather than go quiet, and the debug log showing it apply. All true,
and all beside the point — **those facts prove the code was installed, not that it ran.**

**What settled it was one number from in game.** `/morphdebug` printed `lens=0.900` walking as a wolf
and `lens=1.200` a moment after sprinting — exactly vanilla's `(speed / walkSpeed + 1) / 2` for
speeds of 0.08 and 0.14. Adding `pin=` beside it finished the job: `pin=1.000  lens=0.900`. The mod
asked for 1.0 and the game returned vanilla's number, so the handler was not merely losing, it was
**never executing**.

**The cause.** Scanning every jar in the live profile for `method_3118()F` found **five** mods
injected into that one method: ours, Astrocraft, PuzzlesLib, Platform and Camera Utils. Four of them
compose — Astrocraft multiplies the return, PuzzlesLib and Platform fire events that change nothing
unless somebody listens. **Camera Utils calls `setReturnValue` unconditionally**, to apply its zoom
factor, and the first callback at a return point to cancel ends the method then and there: everything
queued behind it is skipped. Nothing in any log says so.

A first attempt at a fix — `MorphLensPinMixin`, pinning `GameRenderer.updateFovMultiplier` instead —
was dead on arrival for the same reason from the other end: **Camera Utils cancels that method at
HEAD** and reimplements it, so a TAIL injection there can never run. It has been deleted rather than
left in as a second opinion.

**The fix.** The correction moved to the attribute read near the top of `getFovMultiplier`, before any
return, where nobody is arguing: a `@ModifyExpressionValue` reports the player's own walking speed in
place of the form's pace, and vanilla computes 1.0 from it by itself. Nothing is cancelled and no
answer is overruled, so Camera Utils' zoom still multiplies and both events still fire. It is also the
honest description of the bug: the field of view was never wrong, it was reading a speed that was
none of its business. `MorphTraits.lensPin` holds the fade as a fraction and `lensSpeed` applies it;
`lensMultiplier` is kept, derived from the same fraction, because it is what `/morphdebug` prints.

**Worth keeping.**
- *"The mixin is listed, the refmap is right, the log is clean"* answers **installed**, not **ran**.
  Only the second was ever in question, and no amount of static checking could have reached it.
- When the same build behaves differently in two clients, the difference is **in the clients**. The
  very first report said the dev client was fine and the modded one was not; diffing what was loaded
  would have found this in one step instead of five.
- `@Inject` + `setReturnValue` is a **winner-takes-all** position in a contested method. Prefer
  MixinExtras wrappers, and prefer correcting an *input* nobody else has claimed over overruling an
  *answer* everybody wants.

**Diagnostics kept.** `/morphdebug` prints `pin=` (what this mod asks for) beside `lens=` (what the
game returned) — the two differing is the signature of exactly this class of problem, and them
agreeing is the check that it is fixed. A recorder (`MorphFovProbe`) kept the peak view every tick,
separately for sprinting and walking, because opening the chat box releases the movement keys, so the
one state worth measuring is the one a typed command cannot be in. It was removed on 2026-10-17, the
problem being solved; the `pin=`/`lens=` line stays.

## Solved: the eyes — a vertex-consumer wrapper silently disables ETF's emissive layer

> **The single most expensive bug in this project so far.** Six wrong theories, and the fix is one
> interface on one class. Everything below is kept because the wrong turns are the useful part.

The symptom: on the real account, a player's Fresh Moves eyes hollowed out for exactly as long as a
transformation ran, and came back when it ended. Turning ETF's `skinFeaturesEnabled` off "fixed" it.

### The mechanism

ETF draws a skin's emissive overlay from `ModelPart.render`, and all of it hangs on one type check:

```java
if (ETFRenderContext.isCurrentlyRenderingEntity()
        && consumer instanceof ETFVertexConsumer etf) {
    ETFTexture t = etf.etf$getETFTexture();
    if (t.isEmissive() || t.isEnchanted())
        ETFUtils2.renderEmissive(t, etf.etf$getProvider(), ...);
}
```

Normally the consumer is a `BufferBuilder`, which ETF mixes that interface into, so the check passes. **A
transformation hands the model a `FormClipVertexConsumer` instead** — the plain wrapper that does the
crossfade clipping — the check fails, and ETF draws no emissive at all. Nothing errors. Nothing logs.

The reason that removes an *eye* rather than a glow is the other half: **ETF deletes the pixels it treats
as emissive from the base skin** and re-adds them from the overlay. On the skin that exposed this, those
were the eye's brown iris and gold pupil at `(25-26, 3-4)`. With the overlay gone the base has a hole
where the eye was.

Every condition follows from that, and none of them is a coincidence:

| Observation | Why |
|---|---|
| only during a transformation | only then is a wrapper between the model and the buffer |
| only with ETF skin features on | only then are those pixels moved into an overlay |
| geometry identical in the A/B trace | the base model was never involved |
| `skinFeaturesEnabled: false` "fixed" it | it stopped ETF moving the pixels, not our wrapper |

### The fix

`FormClipVertexConsumerEtfMixin` makes the clipper carry `ETFVertexConsumer` and delegate the four
methods to the buffer underneath — which is always current, because `FormClipProvider` asks the immediate
provider on every call rather than caching.

`etf$getProvider()` deliberately returns **our** provider rather than the immediate one, so ETF fetches
the emissive buffer back through `FormClipProvider` and the glow is clipped by the same planes as the
body it belongs to. Returning the immediate provider would restore the eyes but leave the glow unclipped,
floating at full extent over a half-consumed form.

**ETF is not a build dependency.** Loom refuses to remap its jar — built with Loom 1.15 against this
project's 1.9 — so the interface is a compile-time stub written in Yarn names, which the build remaps to
exactly ETF's intermediary signatures (`class_4597`, `class_1921`, verified against the built jar). The
stubs are a compile-only source set (`src/stubs`) so no duplicate of ETF's own class can reach a classpath —
not the shipped jar's, and not a dev run's either — and the mixin sits in `cataclysm.etf.mixins.json` behind a plugin that applies it only when ETF is
loaded and its interface has 7.1's shape.

**ETF 7.2 (2026-12-08)** changed the interface: the provider it hands around is its own
`URenderTypeToVertexConsumer`, not Minecraft's. `FormClipVertexConsumerEtf72Mixin` carries that shape and wraps
our provider in ETF's type, for the same reason as above, and the plugin picks one of the two mixins by reading
ETF's interface (see *Dependencies*). Seen working on both: the glow of an emissive zombie, clipped with the body,
mid-transformation.

### The rule this belongs to, which is now third-time-lucky

**Any wrapper around a `VertexConsumer` silently disables every mod that decides what to do by asking
what type the consumer is.** Three in this pack alone:

| Mod | Checks for |
|---|---|
| Sodium | `VertexBufferWriter` |
| ETF | `ETFVertexConsumer` |
| 3D Skin Layers | its own patch (`use3DSkinLayerPatch`) |

Sodium's case was already recorded — its `onRender` returns *without cancelling* when conversion fails,
which is the only reason the clipper works under Sodium at all. The same shape cost six theories here
because nothing about the symptom points at a wrapper. **When wrapping a vertex consumer, enumerate which
mods interrogate its type, and carry their interfaces.**

### Six wrong theories, and what each one cost

| # | Theory | Killed by |
|---|---|---|
| 1 | ETF's delete regions punch holes in the eye artwork | decoding the skin — the artwork is at `(24-27, 0-4)` and no delete region touches it |
| 2 | The eyes are geometry the skin swap removes | they are geometry, but a borrowed skin changes what they *sample* |
| 3 | ETF leaves two eye pixels below the cutout alpha threshold | true, fixed, and far too small — two pixels clip a row, they cannot remove an eye |
| 4 | Nested rendering corrupts ETF's static render state | reading ETF's own memory mid-pass: `renderingEntity=true entity=set` |
| 5 | Fresh Animations drops the eye parts for skins without eye artwork | the A/B trace — vertex counts identical with the setting on and off |
| 6 | ETF's feature renderer is filtered out of our passes | logging every feature renderer — `ETFPlayerFeatureRenderer` was present and running |

Theory 3 is the instructive one. It was real, measured, and **explained a smaller symptom than the one
being chased** — two pixels clip the top of an eye; they do not hollow it out. It was tidy enough to stop
the search. *A finding that explains less than the symptom is not the cause, however well evidenced.*

### How it was actually found, and the methodological failure that delayed it

Every theory above came from reading bytecode forward, from source to symptom. What broke it open was
**four measurements taken in the right place, after three taken in the wrong one**:

1. `/morphdebug dumpskins` — dumped ETF's processed skin and diffed it against the real one. Four deleted
   pixels, exactly the eye. This is what proved the artwork was being removed rather than mis-sampled.
2. `/morphdebug clip` vertex counts — proved the clipper was innocent and the model fully present.
3. Reading ETF's own state mid-render, rather than after — the first attempt sampled in `reportPending`,
   which runs *after* `dispatcher.render` returns and ETF has reset; a healthy pass and a broken one read
   identically there.
4. `ImmediateBufferProbeMixin` — watching **vanilla's** immediate provider, not ours. (Removed on
   2026-10-17, once the fix had held.)

That last one is the whole lesson. Six diagnostics were added to the transformation's own providers and
**none of them could ever have seen the layer in question**, because ETF fetches the emissive buffer from
the immediate provider rather than from the one the model was handed. Every "the emissive layer never
appears" reading was uninformative, and two theories were built on top of them anyway.

**Instrument the object the data flows through, not the object you own.** And when a probe cannot return
both answers, it is not evidence — the first version of the immediate probe deduped on texture alone, so
the pre-transformation request claimed the slot and every request during a transformation was dropped.
Keying it on `duringTransition` as well turned it from useless to decisive in one line.

---

# Increment 6 — wearing somebody's whole appearance

> **Built and play-tested.** A player form wears the imitated player's kit: their armour and their
> trinkets and artifacts genuinely, their back-slot weapon and off-hand as appearance, their skin — Essential
> skin included — read from their save file when they are offline, honouring what they hide with ArmorHide,
> and changing hands a quarter of the way through a transformation.

## The roster: everyone the world has a file for

`MorphPlayerRoster` lists `playerdata/*.dat`. The online list alone was the wrong roster for a disguise —
**the person worth imitating is usually the one who is not standing next to you to be compared against.**

No tracking to maintain: a world keeps one file per player who has ever joined, so the directory *is* the
answer. Names come from `UserCache`; anyone it cannot name is dropped. Sorted newest-first and capped at 200
— the cap bounds the packet and the grid only, since a typed name still resolves against the cache and
Mojang. Sent **with** the menu payload, or the Players tab is empty for a round trip every time it opens.

## The loadout

`MorphLoadout` carries whole `ItemStack`s, so enchantment glint, trims, dye, custom names and modded NBT come
along without a rule for each. `MorphLoadouts` reads from the live player when online and from
`playerdata/<uuid>.dat` when not; `ArsenalBackSlotCompat` does the same for Arsenal's back slot, which lives
in a Cardinal Components compound in the same file.

**The vanilla inventory layout is worth writing down**, because the numbers look arbitrary:
`PlayerInventory.writeNbt` stores the main inventory at `i`, armour at `i + 100` feet-upward, and the
off-hand at `i + 150` — every one cast to a **byte**, so 150 is stored as −106. Everything here reads
unsigned.

**Covered-but-empty is not the same as not covered.** `MorphLoadout.covers()` exists because conflating the
two blanked the main hand the moment it stopped being borrowed. Within the slots a disguise covers, empty is
a real value — the imitated player wears nothing there, so neither do you.

### A borrowed face is a photograph, taken when you become them

- **The destination takes a new reading; the departing form keeps its old one.** Freezing both reused last
  time's snapshot, so a re-morph showed what that player *used* to wear. Re-reading both made the face being
  shed change mid-dissolve. This asymmetry has had to be learned three times — for the loadout, the skin,
  and the Essential skin.
- **Every fresh reading records itself inside `snapshot()`**, because `beginTransition` takes its own
  reading and that is the one actually worn; recording it in `apply()` missed it.
- **The worn photograph is persisted server-side**, inside the morph-state compound next to the uuid of the
  face it is of, so a relog keeps the same trinkets and it can never be applied to a different face. Loadouts
  are re-sent on join and to anyone who starts tracking.

## What is borrowed, and how real it is

| Piece | Real? | How |
|---|---|---|
| **Armour** | **Yes** — armour points, enchantments, attribute modifiers | `PlayerEntityMorphMixin` answers `getEquippedStack` for armour slots on **both sides**; anything that writes the slot reads the real piece instead (see below) |
| **Trinkets and artifacts** | **Yes** — effects, ticks, modifiers | see below |
| **Arsenal back weapon** | Appearance only | `MorphDrawnBackItem`, third person (`HeldItemFeatureRendererMorphMixin`) and first (`HeldItemRendererMorphMixin`). Drawing a borrowed back slot still puts *your* weapon in your hand; only the model is theirs |
| **Off-hand** | Appearance only | `OffhandAppearanceMorphMixin`, client-side and scoped to drawing (`MorphRenderScopes`) |
| **Main hand** | Not borrowed | What you hold is what you are about to use |

### The rule everything here is built on

**A borrowed item is never written into the wearer's real inventory, and a slot that is written as well as
read cannot be lied to on the server.** The off-hand was briefly borrowed in common code, and
`getStackInHand` is `getEquippedStack` underneath — swapping hands reads the off-hand and then writes it:

```java
ItemStack held = player.getStackInHand(OFF_HAND);   // answered with the BORROWED stack
player.setStackInHand(OFF_HAND, mainHandStack);     // the real item is overwritten
player.setStackInHand(MAIN_HAND, held);             // and a copy of somebody else's appears
```

One press of F destroyed a real item in survival. Everything scoped to *drawing* (off-hand, back weapon)
stays client-side for the same reason.

**Armour was believed safe, and was not** (found on the live server 2026-09-16, restored from backup). The
argument was that armour is written through `equipStack`, which goes to the inventory. The write does — but
three vanilla writers decide the write by reading the override first:

| Writer | What it did under a disguise |
|---|---|
| `Equipment.equipAndSwap` — right-clicking armour or an elytra | Emptied the borrowed chestplate into the hand and wrote the elytra over the real one; clicking the copy then wrote it over the elytra. Net: the wearer's chestplate and elytra deleted, the imitated player's chestplate duplicated into their save |
| `PlayerEntity.canEquip` — a dispenser equipping a player | Saw the borrowed slot empty and wrote over the real piece underneath |
| `StackReference.of(LivingEntity, EquipmentSlot)` — `/item modify`, `/item replace … from entity … armor.*` | Wrote a modified copy of the borrowed piece over the real one; copied the borrowed piece out into a real slot |

Each now reads `MorphEquipmentSync.underneath` — the inventory for armour — via
`EquipmentSwapRealArmourMixin`, a redirect in `PlayerEntityMorphMixin` and
`StackReferenceRealArmourMixin`. **The rule, stated fully: no write may be decided by a borrowed read.** The
borrowed answer stays for everything that only asks (armour points, enchantments, elytra flight). Audited
across the server's mods on 2026-09-17: no other class both reads and writes a player's armour slot;
Trinkets and Artifacts equip only into empty slots of the real trinket inventory, and nothing writes through
the slot references `getEquipped` hands out.

### Trinkets and artifacts: real effects, no inventory

`MorphBorrowedTrinkets` makes borrowed accessories work without ever swapping them into the wearer's
component — a swap-and-restore design is exactly what a crash, a death or a grave mod can interrupt.

- **`isEquipped` / `getEquipped` answer own ∪ borrowed** (`TrinketComponentBorrowedMixin`). Replacement
  was only ever half true — the tick paths never asked the seam — and making it whole meant hiding the write
  path. Merging is consistent for free, and a trinket cannot be unequipped through a disguise anyway.
  **Drawing stays borrowed-only** (`BorrowedTrinketComponent`), so the hands show the face's gloves, not both.
- **Artifacts has three effect paths and only one goes through Trinkets** — read out of the 9.5.17 bytecode:

  | Path | Uses it | Reaching a borrowed item |
  |---|---|---|
  | `isEquipped`/`getEquipped` | fall damage, double jump, toggles, hand rendering | the seam above |
  | `wornTick(entity, stack)` | jump boost, hunger, attraction, running shoes… | Artifacts' own tick walks the *real* inventory, so borrowed artifacts are handed to `wornTick` directly (`ArtifactsCompat`, through a compile stub) |
  | persistent modifiers added inside `wornTick`/`onEquip` | crystal heart, power glove, feral claws | listed before and after the tick; anything new is **adopted** — swapped for a temporary modifier under the same id, in a `finally`, inside the same tick, so nothing persistent can reach a save. Removal is by object identity, so a *real* crystal heart put on mid-disguise is never stripped |

  Accepted: a borrowed potion effect outlives the face by up to its forty-tick fuse.

### Honest on the wire (`MorphEquipmentSync`)

The server resolves borrowed armour through `getEquippedStack`, and vanilla builds the equipment packet from
the same call — so every other client used to be told the disguised player was *wearing* the borrowed armour
and stored it as their inventory. The arriving body then wore it for the whole crossfade and cut hard at the
end. Now armour entries are swapped for the wearer's real gear as the packet is built — the change packet and
the one sent on start-tracking — and a real-gear change underneath a disguise is sent separately, since
vanilla's diff never sees it. What the server *resolves* is untouched; only the wire changes.

### The kit changes hands a quarter of the way in (`MorphTransition`)

The whole kit — armour, trinkets, artifacts — leaves the old face and arrives on the new one in **one step,
at 25% of the change**, as a fraction so it scales with a held `X`: six ticks for a tap, two and a half
seconds for a ten-second hold. The old kit comes off as the new goes on: never wearing neither, never both.
`[MorphKit]` names the wearer and the face each time it fires.

Two designs were built and thrown away first. **Staging the appearance** in two halves was unnecessary — the
rim already reveals gear in the order it sits. **Hanging the handover off the swap tick** did nothing
visible: the swap lands at 83%, so the handover arrived at the finish.

**Every reader of "whose kit is on" asks `MorphTransition.kitInForce`**, never the applied form: the equipment
mixin, `MorphEquipmentSync.borrowing`, and the trinket seam's fallback. When the equipment mixin moved to the
kit in force and the other two did not, the server resolved borrowed armour from 25% to 83% while the sync
said nobody was borrowing — other clients stored the borrowed armour as the wearer's own, flashed an
ArmorHide-hidden helmet on the departing body, and dropped the armour without a rim on the way back. **Whatever
decides what the server resolves must decide what the wire is told.**

## ArmorHide: the disguise must not reveal what the original hid

**ArmorHide is global, and it took reading all six of its mixins to establish that.** Reading only
`HumanoidArmorLayerMixin` — which compares against the local player's uuid — suggests a personal preference.
It is the *self* half of a two-part design:

| Who | How |
|---|---|
| **Everyone else** | `ServerGamePacketListenerMixin` strips hidden pieces out of the outgoing equipment packet |
| **Yourself** | a client-side `renderArmorPiece` cancel, since you already know your own inventory |

A borrowed appearance goes through **neither** — it is read from a save file and sent on our own channel —
so without a filter, wearing somebody's face would show armour they deliberately hid.

```
<world>/armorhide          gzip NBT
  "<player uuid>" : compound
      "head" : 1              // the KEYS are what is hidden
```

Read reflectively off `ServerMod.PLAYER_DATA`; absent mod, renamed field or changed shape answers "not
hidden". **Refused at the draw, not blanked at the read** (`ArmorSlotScopeMixin`): once borrowed armour
became real, a blanked piece had no armour points, and imitating somebody who hides their leggings left you
fighting in bare legs. They are still *wearing* leggings — the stack is carried in full and simply not drawn.

## Skins

**Vanilla's secure-profile trap.** `PlayerListEntry.loadTextures` calls `loadSkin(profile, callback, true)`
— *requireSecure*. A profile from a `UserCache` lookup carries no signed textures property, so the session
service rejects it and every face came out as Steve. `MorphSkins` resolves profiles itself with
`requireSecure = false` — the choice vanilla makes for player heads — and keeps the **returned** profile (see
*Solved: the borrowed skin defaulted* below for why that matters).

- **A disguise keeps the wearer's own face until the borrowed one lands**, model, cape and elytra with it,
  so face and rig never disagree. Looking like yourself for 200 ms is a smaller lie than a default skin.
- **Preloaded well before the change.** Picking a face in the menu starts its download; `MORPH_PRELOAD`
  tells the players already tracking the selector, so every viewer's download runs while the menu is still
  open. It carries a face and nothing else — no promise the change will happen.
- **Essential skins.** An Essential skin lives on Essential's servers, not in the Mojang profile. `MorphSkins`
  runs the resolved profile through `GameProfileManager.handleGameProfile`, the helper Essential's own
  player-list mixin uses, asking the **infra** manager first (the in-game one only knows players the current
  server has pushed, and a borrowed face is usually offline). Essential's helper **rewrites an existing
  textures property**, so it must run *after* session resolution — decorating a bare profile first returned
  null for everyone but the local player, which looked like "works for me" for three rounds. A face records
  the Essential skin hash it was built from; the race ("has Essential answered yet") is re-checked, but a
  person *changing* their skin is only picked up when you become them again.
- **Essential cosmetics: built, then removed on purpose.** The cosmetic skin mask is shared by both walks, so
  a helmet-replacing cosmetic took the head off the form still being worn; the rim landed inside cosmetic
  models; `WearablesManager.updateState` rebuilds an atlas whenever the set changes, so both forms' cosmetics
  can never dissolve at once; and the frozen set could not survive a relog without sending cosmetics with
  the morph. Cut rather than left half-working — the skin is the half people use.

## Names — chat, death, join and leave, the tab list

A worn face used to rename only the label over the body, on the reasoning that a disguise should not
rewrite the record of who did what. It stopped holding once the face stayed on through death: everybody saw
KoekieDennis fall and the chat said EpikParZival died. `MorphDisguise` now answers "who is this player shown
as" for every name the game prints.

| Where | How |
|---|---|
| Chat, death messages, join and leave, advancements, `/list` | `PlayerEntityMorphMixin` — `getDisplayName` on **server** players returns the borrowed name, in the wearer's own team colours, hovering as the imitated player, **no click** (vanilla's click suggests `/tell` with the real name) |
| Tab list name | `ServerPlayerEntityDisguisedListNameMixin` — `getPlayerListName`; `MorphDisguise.refresh` sends vanilla's `UPDATE_DISPLAY_NAME` to everyone whenever `apply` or `clear` changes the name |
| Tab list head | `PlayerListHudDisguiseMixin` (client, `@WrapOperation`) draws the borrowed skin; the skin is not in the tab entry, so `MORPH_DISGUISES` tells every client every face in use — full list on join, each change as it happens (`ClientDisguises`). The entry itself is left alone: the player *entity* takes its skin from it, and a transformation draws both forms |
| Incapacitated | `compat.IncapacitatedDisguisedNameMixin` — "X is incapacitated!", "X has been revived!" and "Reviving X" read `getEntityName()`, all inside `AbstractedIncapacitation`; one `@Redirect(method = "*")` answers them. Its bleed-out death message is a vanilla death message and needs nothing |
| Discord-MC-Chat names | Nothing: it posts `getDisplayName().getString()` for chat, join, leave, death and advancements |
| Universal Graves | `compat.GravesGraveDisguiseMixin` + `compat.GravesBlockEntityDisguiseMixin` → `GravesCompat`. A grave keeps **one** profile for both looks and ownership (who may loot it while protected, whose `/graves` list it is in), so it is not replaced: the grave carries the face beside it (`DisguisedGrave`, saved as `cataclysm_disguise` in the grave's NBT) and only the display reads are answered with it — the "Grave of" placeholder, the player model's skin (`getGraveGameProfile`) and the visual data the leftover decorative grave is drawn from (`updateDisplay`). The death message on the grave needed nothing: Graves copies the one the game built |
| Discord-MC-Chat avatar | `compat.DiscordMcChatDisguisedAvatarMixin` → `DiscordMcChatCompat` — fills the server's own `avatarApi` template (default `https://mc-heads.net/avatar/{player_uuid}.png`) from the borrowed face. `{player_textures}` comes from the imitated player's live profile, else one background lookup (`SkullBlockEntity.loadProperties`), with the UUID standing in until it lands |

**Skins on the server — `MorphFaceProfiles`.** A morph stores a face as UUID and name; graves and Discord need
the skin textures in the profile. Taken from the imitated player's live profile when they are online, otherwise
looked up once in the background (`SkullBlockEntity.loadProperties`), and started the moment a disguise goes
on so it is ready by the time anything dies.

**Deliberately unchanged:** the profile name — `getName`, `getEntityName`, the game profile. Commands,
selectors, scoreboards, teams and permissions resolve players by it; `/msg KoekieDennis` must still reach
KoekieDennis. **The server log** records every change of face with both names and the wearer's UUID
(`[Morph] EpikParZival (uuid) is now shown to everyone as KoekieDennis`), so anything said under a borrowed
name can be traced.

**Read from `MorphManager`'s map, not the entity.** The vanilla join message is built inside
`PlayerManager.onPlayerConnect`, before Fabric's `JOIN` puts the form back on the new entity — so a player who
logged out disguised rejoins with "KoekieDennis joined the game".

**Death:** the face stays on. The death message names it, and the player respawns still wearing it (see
*Persistence*). Play-tested 2026-09-16 before that change: death, bleed-out, incapacitated, join and chat all
showed the borrowed name.

Known and accepted: the tab list still sorts by the real profile name; the Discord avatar shows the Mojang
skin, since an Essential skin is not in the profile a server can see; wearing a face whose owner is online
puts two of that name in the list.

## Decided, worth knowing

- **A disguise's own trinkets are merged, its armour replaced.** A slot holds one stack; there is nothing to
  merge.
- **The drawn back-slot item is appearance only.** Making it usable means writing to a real inventory.
- **The appearance is read once per transformation, by design.** If the imitated player changes kit or skin
  while you wear their face, you see it when you become them again — never mid-disguise.

## Solved: the borrowed skin defaulted because vanilla throws away the profile it just resolved

The bug, in one line: **`PlayerSkinProvider` discards the return value of `fillProfileProperties` and
re-reads the profile it passed in, and with `requireSecure = false` authlib does not write back into
that profile.**

A disguise travels as a uuid and a name, so the client rebuilds a **bare** `GameProfile` with no
`textures` property. Vanilla's `loadSkin(profile, callback, requireSecure)` looks like it copes —
read out of the class file, it does this on a worker thread:

1. `sessionService.getTextures(profile, requireSecure)` — reads the `textures` property **off the
   profile it was given**, and makes no network call of its own;
2. if that came back empty, **clears the profile's property map**;
3. if the profile is the local player's, copies in `MinecraftClient.getSessionProperties()` and re-reads;
4. otherwise calls `fillProfileProperties(profile, requireSecure)` — *this* is the network lookup —
   **discards what it returns**, and asks `getTextures(profile, …)` again;
5. dispatches the callback with whatever map resulted.

Step 4 is only correct because authlib's `fillGameProfile` happens to write the fetched properties back
into the profile handed to it. With `requireSecure = false` that path is not taken:

```
fillProfileProperties(profile, false)
    -> insecureProfiles.getUnchecked(profile)      // Guava LoadingCache<GameProfile, GameProfile>
           miss -> fillGameProfile(profile, false) // populates and caches THAT object
           hit  -> returns the cached profile      // and never touches the one passed in
```

And `GameProfile.equals` is **id and name only** — properties are not part of it. So every bare profile
built for the same person is a cache **hit** after the first one. The first fetch in a session populates
the object it was given and works. Every fetch after that is handed a populated profile that vanilla
throws away, re-reads the still-empty original, finds nothing, and **never fires the callback at all**.
Authlib's cache holds for six hours.

**The fix is one rule: use what `fillProfileProperties` returns.** `MorphSkins` now resolves the profile
itself on a worker thread, keeps the *returned* profile in `RESOLVED`, and hands vanilla a profile that
already carries its textures — which makes vanilla take branch 1 and never reach the code that cannot
work. Resolved profiles are cached per uuid, so the session service is asked once per person rather than
once per transformation; authlib rate-limits profile lookups, so the retry meant to survive a flaky
connection was itself a way to get throttled.

### Why it presented as a client mismatch for so long

Every confusing property of this bug falls out of the mechanism:

| Symptom | Cause |
|---|---|
| Worked in multiplayer, failed in singleplayer | when the imitated player is **online**, vanilla has already loaded their skin for their own entity — the texture is registered, `loadSkin` short-circuits on it and fires the callback immediately, and the broken path is never reached |
| Two clients disagreed | purely whether that client had a donor: same world, same jar, different tab list |
| Defaulted **after a relog** | `MorphSkins.clear()` drops our side on disconnect, while authlib's cache keeps its entry — so every post-relog fetch is a cache hit that populates nothing |
| Retrying never helped | retrying an unusable code path only runs it again |
| Nothing in the log | there is no error path. An empty map means the callback never fires for `SKIN`, so `Look.skin` stays null and `DefaultSkinHelper` answers every later frame. **The default face is not a fallback being chosen — it is a callback that never happened.** |

**Standing next to somebody was hiding the bug.** Almost all testing was done in multiplayer with the
imitated player present, which is exactly the case that works by accident.

### The two wrong theories, kept so they are not re-derived

- **ETF render order.** ETF injects at the RETURN of `PlayerEntityRenderer.getTexture` and returns
  `etf_skin:<uuid>.png` keyed by the *wearer's* uuid, which looked like it was overwriting a disguise set
  further upstream in `getSkinTexture`. `PlayerRendererMorphSkinLastMixin` was built to sit at the same
  return at `priority = 1500`; the refmap confirmed it bound correctly; it changed nothing. It is kept
  because it is narrow and correct on its own terms, but it was never the cause.
- **An offline-mode uuid.** A world played in offline mode writes uuids that match no Mojang account, and
  that would produce the same symptom unfixably. Ruled out directly — the target account resolves against
  the session API and has a skin.

### How it was actually found

Reading the class files, after the log turned out to contain the answer already. The band diagnostic
prints the texture bound to each render layer, and across one session it printed:

```
20:00:04  minecraft:skins/8c2bcba91d1f799a34363560a4964c4f74490396   <- multiplayer, worked
20:05:25  minecraft:textures/entity/player/slim/alex.png             <- singleplayer, same person
```

That identifier is `sha1(hash)` over UTF-16 of the texture hash, so it can be computed independently from
what the session API returns for that account — and it matches. **The same client resolved that skin
correctly five minutes earlier**, which is what ruled out every "cannot reach Mojang" explanation and
pointed at state rather than connectivity. From there it was `PlayerSkinProvider` and
`YggdrasilMinecraftSessionService`, read rather than assumed.

Worth keeping as method: the `[MorphBand]` diagnostic was added to solve a completely different problem
(finding which layer was the body) and has now paid for itself twice.

---

# Dreamscapes (`parzival.cataclysm.dreamscape`, 2026-10-29, user's request)

Places from the Reality Libratum story that a player can slip into in their sleep: rarely, alone, with
nothing of theirs. **Places, not people**: a scene is somewhere from the story with nobody in it, and what
happened there is heard rather than shown (echoes, later). That rule is also what keeps the spoilers out —
a player hearing a struggle on a train has no idea whose it was. The lore list of 40 scenes, by tier
(current loop, previous loops, the Perfect Cut, the Origin), lives in the user's own chats; scenes are
numbered as in it.

**Dreamshift was looked at and not used** (2026-10-29). It is closed source and All Rights Reserved, with
no API: entry is only through its own slippages, its dimensions are its own horror worlds, and it would
have brought Immersive Portals in as a hard dependency. Its idea — one dimension per dreamspace, each with
its own time and atmosphere — is the one used here.

All of it is in `dreamscape/`, its mixins in `mixin/dreamscape/` (the user's layout).

### A scene

One dimension per scene, all of it named after the scene's id. For `berlin_street`:

| File | What |
|---|---|
| `data/cataclysm/dreamscape/scenes/berlin_street.nbt` | the export, exactly as Litematica saves it |
| `data/cataclysm/dimension/dreamscape/berlin_street.json` | a void world (flat, no layers, no structures) |
| `data/cataclysm/dimension_type/dreamscape/berlin_street.json` | its fixed time and light |
| `data/cataclysm/worldgen/biome/dreamscape/berlin_street.json` | its sky, fog, sounds; no mobs spawn |

And one line in `DreamScenes`: number, id, tier, spawn, exits, the build rules, and an optional
`SceneFeature` (enter / tick / wake hooks — what makes a scene more than a place). The world key is
`cataclysm:dreamscape/<id>`. Positions are in the export's own coordinates; the export's corner goes at
`DreamScene.ORIGIN`, (0, 64, 0). **`/dreamscape where`** prints the position and yaw in that form, ready
to paste as a `.spawn(...)`, while standing in a scene.

The dimension type does more than set the time: `natural: false` makes beds do nothing (no message,
no spawn point set) and spins compasses and clocks, and `bed_works: true` keeps them from exploding.

### The export is read by us, not by vanilla

The user builds in a **Minecraft 26.3** profile (`F:/Modrinth App/profiles/Litematica`, data version 5023).
Its structure files cannot be loaded by 1.20.1: the palette's keys are `id`/`properties`, not
`Name`/`Properties`, so vanilla would read every block as air. Block entities carry `components`, sign text
is stored as tags rather than JSON, a skull's owner is `profile`, items are `count` and `components`.
`SceneTemplate` reads either format and converts block entities down (sign text to JSON, `profile` to
`SkullOwner`, items to `Count`/`tag` — newer item components are dropped, having no general translation).

- **Read entry by entry off the stream**, never as one tree: Berlin is over a million block entries, and
  the tree of them would be several hundred MB on a live server for the length of a build.
- **Blocks newer than 1.20.1** go to the nearest thing it has (`SceneTemplate.NEWER_BLOCKS`: `iron_chain`
  and the copper chains → `chain`, the oxidised lightning rods → `lightning_rod`, tuff stairs, slabs, walls
  and bricks → andesite and stone bricks, copper bulbs and grates → their copper block, copper golem statues
  left out, …). **Only when the block is not registered**, so a mod that adds the real one wins.
  **VanillaBackport** registers the pale garden under `minecraft:` itself — pale oak, pale moss, eyeblossoms
  — so those are built as they are. Anything with no mapping is left out and named in a warning, with the
  count. Cataclysm `recommends` VanillaBackport.
- **The build rules, per scene:** `cutAway(block)` drops every column whose top block, in the export, is
  that marker, down to the bottom, so the scene ends where the build does; `replace(from, to)` for anything
  else. Berlin was built on **emerald**: those columns are cut, and the emerald left under the buildings and
  a pig spawner from the terrain become stone.

### Building

`SceneBuilder`. A scene is built once and stays built. Each server start reads every export off the server
thread and fingerprints it (CRC32 of the file, the scene's build rules, and the conversion table), and builds
again only if that changed — so a re-export just has to be dropped in. `/dreamscape rebuild <scene>` forces
it. Placing is spread over ticks at 15 ms each, chunk by chunk with a short ticket on the chunk being
written, **exactly as exported**: `NOTIFY_LISTENERS | FORCE_STATE`, no neighbour or shape updates, so a
fence keeps the connections it was built with. Measured on the dev server: Berlin, **284,470 blocks and 480
block entities in about four seconds**, clearing the old build first included.

**Dream worlds are still** (`FlowableFluidDreamMixin`, `FallingBlockDreamMixin`): nothing flows and
nothing falls. Berlin's slab of terrain has lava and water in it and loose gravel at the bottom, and its cut
edges would otherwise pour and drop into the void.

**No random ticks in a dream world** (`ServerWorldDreamTickMixin`, 2026-10-29, the user's request): the
`randomTickSpeed` gamerule is the whole server's, so `tickChunk` reads it as zero in a dream world. A scene's
leaves are not persistent — they were placed in a build, not grown — and decayed into sticks on the street
(the user saw them in the first screenshots); grass, crops, copper and ice would drift the same way. Scheduled
ticks still run: doors, buttons and redstone work.

**No weather in a dream world** (`WorldDreamSceneMixin`): a dimension other than the overworld shares the
overworld's weather in vanilla, so rain outside would have faded the scene's moons and darkened its sky.
`getRainGradient` and `getThunderGradient` are zero there on both sides: no rain, no storm, no lightning.

### Every visit finds the scene as it was built

`WorldDreamSceneMixin` (`World.setBlockState`, HEAD) records every block a visit changes, before the
change, in the dream world's own `SceneState` — saved with that world, so a server that stops mid-dream
still puts the scene back on its next start. When the dreamer leaves, the scene is held for a tick while
every recorded block is put back and every non-player entity in it removed; only then can anyone go in. A
door left open by one dreamer would be exactly the "someone was here" the scenes are meant to have only on
purpose. The builder's own writes and the put-back are not recorded (`SceneBuilder.isWriting`).

### Nothing is lost: the stash lives in the player file

`Dream` holds the scene, where the dreamer will wake, and **everything that was theirs**: inventory (main,
armour, off hand), every trinket slot, effects, health, hunger, experience, game mode and form. Going in:
reading taken, then the player emptied — no items, no trinkets, no effects, no form, no experience, full
health and hunger, Adventure — then the teleport and two seconds of blindness to fade in from.

**The `Dream` is a field on the player, saved in their own player file** (`ServerPlayerEntityDreamMixin`,
`writeCustomDataToNbt`/`readCustomDataFromNbt`). That is the whole of the protection: the emptied inventory
and what was taken out of it are always written by the same save, so no crash can keep one without the
other. Whatever ends a dream finds the stash on the player and puts it back:

| Ends by | What happens |
|---|---|
| The time (`maxMinutes`, 15) | woken, back where they lay down |
| An exit (a box on the scene) | the same |
| Falling 32 below the scene | the same — the dream fall |
| Dying | `ALLOW_DEATH` cancels it at one health and they are woken next tick. It runs inside the damage call, before Incapacitated's own hook on `onDeath`, so a dreamer is never downed |
| Logging out | the dream stays on the player and is saved with them; the scene is freed and put back; they are woken when they join |
| Any other teleport out (a command, another mod) | `AFTER_PLAYER_CHANGE_WORLD`: everything back, where they landed |
| A death that got past all that | `AFTER_RESPAWN`: everything back at the respawn |
| A new player entity (back from the End) | `COPY_FROM` carries the dream over |

Whatever the dream gave is discarded on waking. Health is set again a tick after waking, once the
trinkets' modifiers have landed. **Trinkets go through `CharacterSpellBookAssigner.runInternalBookMutation`**,
because the character's spell book is among them and its slot is locked.

### No powers, abilities or disabilities in a dream (the user's rule)

Three gates, all on `Dreamscape.isDreaming` (a field read):

- **`CharacterSpellBookAssigner.hasEquippedAssignedBook` answers no.** Every character's `isOwner`, the
  ability ticks, the interaction dispatch and `PowerSlots` go through it, so the god set, Scott's
  Nyctophilia and aura, Valtr's spider dread, Parzival's swimming, Grand's cancer, all of it, stops at once.
  Sorcery and Telekinesis tear themselves down within a tick when `PowerSlots.owns` says no.
- **`ensureAssignedBook` does nothing**, so the book is not put back while it sits in the stash.
- **`PowerSlots.granted` gives nothing** (Sorcery's status effect is a grant).

A form is taken off on the way in and put back on waking (`MorphManager.clear` / `apply`; if the form no
longer fits where they wake, they wake as themselves). **`CharacterAppearances.capture` skips dreamers**, or
the periodic capture would record a stripped dreamer as their character's look.

### Getting in

`DreamSleep`: when a sleeper wakes having slept fully (sleep timer 100) and it is morning — the night skip
sets the clock before it wakes everyone, so "up while it is still night" means they got out of bed — they
roll `sleepChance` (0.04, about a night in twenty-five). The night is untouched: the dream begins as they
wake, and they wake from it beside their bed. Going in waits a tick, since waking happens while the world
walks its list of sleepers. The scene is picked by tier weight (current loop 20, previous loops 8, Perfect
Cut 3, Origin 1), **three times as likely if not visited yet** (numbers kept in the player file), never one
that is taken. **One dreamer per scene, always.**

`config/cataclysm/dreamscape.json`: `dreaming` (sleep can lead in at all), `sleepChance`, `maxMinutes`.
Read on server start and `/dreamscape reload`.

**`/dreamscape`** (op): `list` (each scene: ready, building %, not built, dreamt by …), `enter <scene>
[players]`, `wake [players]`, `rebuild <scene>`, `where`, `reload`.

### The sky is the scene's: Berlin's two moons (2026-10-29, user's requests)

**In a dream world the sun, the moons and the stars are the scene's**, not vanilla's and not any sky mod's
(`dreamscape/client/DreamSky`: a `Sky` per dream world — sun or not, stars or not, a list of `Moon`s —
registered in `DreamscapeClient`). Vanilla's sky pass still runs, so the sky's colour, the sunrise fan and the
dark below the horizon are as ever and a shader pack sees the pass it expects. `WorldRendererDreamSkyMixin`
only skips three draws in it, each a `@WrapWithCondition` found by a slice rather than by counting (sun: `SUN`
to `MOON_PHASES`; moon: `MOON_PHASES` to the star brightness, `ClientWorld.method_23787`, unnamed in yarn build
10; stars: the star brightness to `getSkyDarknessHeight`) — and draws the scene's own sky where the moon was,
with everything the moon is drawn with still bound, so Iris gives it the pack's textured-sky program in the
moon's phase as it would the moon.

**Not drawing vanilla's sky in its place was considered and dropped**: Iris sets its sky phases from inside the
pass, and a pass cancelled at its head never reaches the point where Iris sets the phase back — everything
after would be drawn as sky under a pack.

**Where things go is worked out from the camera and the time alone** — the pass's matrix as it came in,
captured at its head, turned by `-90` about Y and `skyAngle × 360` about X as vanilla turns it — never from the
matrices the pass hands over, which a sky mod may have turned elsewhere. A `Moon` is placed by `lead` (degrees
along the sky's path from where vanilla's moon would be, negative to the east) and `tilt` (off it, positive to
the south), with its own phase, size and tint; at a fixed midnight `0, 0` is straight overhead. Stars are
vanilla's own buffer at vanilla's own brightness, worked out here too, since a sky mod may replace the world's.

**Berlin**, as asked — the two moons right above, side by side: the full moon at the top of the sky
(`Moon.of(0, 0, 20, 0)`), and beside it, to its right and a little below as seen from the street looking up, a
waxing crescent three quarters its size and a little colder (`Moon(-8, 10, 15, 5, 0.82, 0.88, 1.0)`). Stars;
**no sun** — the scene floats, and vanilla's would show through the void beneath it at midnight. (An earlier
version, the same day, hung the crescent low in the east down the street; the user wanted them together.)

#### Astrocraft (Reality Libratum's client only — not in Cataclysm Test)

Astrocraft 1.5.1 replaces the sky from inside the same pass: it redirects the sun and moon's matrix to a real,
astronomical one (`MatrixStack.peek` ordinal 2), wraps the sun, moon and star draws (`@WrapOperation`) to hide
vanilla's and draw its own — `SkyRenderer.renderMain` runs from inside its moon wrapper — and changes sky,
cloud, fog and star brightness and the lightmap from its own sun (`LightingManager`, through `ClientWorld` and
`BackgroundRenderer` mixins). Its config has no per-dimension switch, only an observer planet per dimension
type, so it draws in every dimension with an overworld sky; RL runs it with `vanillaSun`, `vanillaMoon` and
`enableVanillaStars` off.

**The sky mixin's priority is 1500**, above the default, so its conditions are the outer wrappers: when a dream
skips a draw, Astrocraft's wrapper inside it is skipped too, `renderMain` and all — no real moon, no planets,
no Milky Way in a dream. The scene's moons don't use the redirected matrix, so they stay where the scene puts
them. Its lighting is left alone, and needs to be: it follows the sky's angle, which is the dream's fixed
time, not the overworld's clock.

**Seen, not reasoned** (dev client, 2026-10-29; Astrocraft and RL's `astrocraft.json` added for the run and
taken out again): looking up from the spawn and straight up, shaders off and under Complementary Reimagined
r5.7.1, with Astrocraft and without, **and with the overworld set to noon** — in every one, the two moons side
by side overhead with stars round them, nothing of Astrocraft's in the sky, and the street at midnight. The
road's dark steps beside the white dashes are the build: the dashes are bottom-half smooth quartz stairs.

**Still Astrocraft's in a dream:** its changes to the sunrise fan (time, direction, brightness). At Berlin's
midnight there is none; a scene at dusk would get them.

### Scenes

| # | Scene | Tier | State |
|---|---|---|---|
| 2 | Berlin street (`berlin_street`): fixed midnight, two moons side by side overhead — the full moon, and a crescent to its right and a little below | Current loop | Built and verified on the dev server, the sky seen in a dev client with and without Astrocraft and shaders; not yet played |

### Verified (2026-10-29), and how

The dev server was driven headless over RCON (see *Testing notes*), with a throwaway `/dreamtest` in
`src/devrun` driving a Fabric `FakePlayer` — removed again afterwards. Blocks checked in the built world
with `execute in … if block` against positions taken from the export: the road, a converted chain, pale oak
and pale moss, an andesite stair from tuff, a cut column empty top to bottom, leftover emerald and the
spawner as stone. The round trip, every check passing: in (stripped, adventure, arrived at the spawn, scene
taken, a second dreamer refused), **the player file saved and loaded mid-dream with the stash intact**, a
dream item and a changed block, out (back where they were, every item in its slot, the armour and off hand,
the trinket, the effect, the experience, survival, the dream item gone), the scene held for a tick and then
put back with nothing left in it, death cancelled at one health and woken, a teleport out restoring in
place. Restarted unchanged: no rebuild. Changed fingerprint: cleared and rebuilt.

### Still open

- **Not yet played.** Seen only in automated dev-client screenshots (the street and its sky). Not tried by
  anyone: the sleep roll, the fall, the time running out, the hotbar powers vanishing on the client, a real
  logout mid-dream.
- **The echoes**, and whatever else scenes do: `SceneFeature`. Baked reverb in the `.ogg`s, positional, by
  area, once a visit.
- **Bewitchment's own vampirism is not suspended** — it is Bewitchment's, not a Cataclysm power, so a
  Bewitchment vampire would still burn in a daytime scene. Berlin is at night.
- **Entities in an export are not placed yet** (logged when there are any). The put-back removes every
  non-player entity, so they will need marking as the scene's when they are.
- **Disguising as somebody who is dreaming** reads them as they are: stripped. Fifteen minutes at most.
- **Platform and porting_lib** both overwrite `Entity.getCustomData`; Platform's is skipped ("Method
  overwrite conflict" at start). Platform came in with VanillaBackport and RL already runs both, so this is
  not new; recorded because it shows on every start now that the dev server has it too.

---

# Villager farming, other mixins and fixes

## Villager farming (`fix/villager`)

Vanilla hardcodes what a villager will touch in several unrelated places — a fixed gatherable-items set, a
fixed food-value map, a hardcoded seed if-chain for replanting — so modded crops like flax and oat were
invisible to villagers, and automatic crop farms stalled. One item tag drives every fix here:
**`cataclysm:villager_shareable_food`** (`VillagerFarmTags`). Mark every modded entry `"required": false` — a
tag that references something absent does not skip the entry, the whole tag fails and resolves empty,
silently disabling all of this with one log line.

| Piece | What it does |
|---|---|
| `VillagerGatherTaggedItemsMixin` | Villagers want and pick up anything in the tag, not only vanilla's fixed set |
| `FarmerNoCropBreakingMixin` + `VillagerCropTending` | **Harvest in place** instead of breaking and replanting: collect the drops, reset the crop to age 0. Vanilla's replant table knows only vanilla seeds, which is why a tomato plant came back as a carrot. A crop is recognised by rolling its own loot and checking the tag, so no block→item table is maintained |
| `FarmerNoBreadMixin` | Farmers stop turning wheat into bread — wheat is in the tag, so it is shared directly, and a farm wants the wheat |
| `VillagerFoodSharing` | Forces the food hand-off vanilla almost never performs. Every downstream condition passes for a stocked farmer; what blocks it is *reaching* that code (IDLE/MEET activity, an interaction pairing, 2.24 blocks). Observed in the wild: a farmer holding 72 carrots that had thrown nothing |
| `CropBlockAccessor` · `ItemEntityThrowerAccessor` | Access for the above |

## Other Mixins and fixes

| Mixin / class | Purpose |
|---|---|
| `compat.ReboundFixMixin` | Disables Malum's Rebound enchantment entirely (table application and right-click use) |
| `compat.BlockedEnchantmentMixin` | Hard-disables enchantments whose own config switch is ignored — currently `spell_power:magic_protection` |
| `compat.CampingBackpackKeybindMixin` | Routes Let's Do Camping's backpack packet to the mod's own orphaned handler, so the B keybind works (server) |
| `compat.CarryOnEnhancedBlockEntityModelMixin` | Falls Carry On back to the item model when a block model has no display transform, so carried chests render under Enhanced Block Entities (client) |
| `fix.RicePanicleGrowthMixin` | Gives Farmer's Delight rice panicles the stem's growth rate |
| `fix.DataTrackerTypeMismatchMixin` | Skips a desynced tracked-data entry instead of throwing, so the rest of the packet still applies (client) |
| `fix.BountyBoardClientNbtMixin` | Stops WilderNature's Bounty Board throwing on the client when Bobby serialises a chunk — which froze world streaming (client) |
| `client.SkinInvisibleAlphaRepairMixin` | Restores skin pixels ETF leaves too faint to draw — Fresh Moves' eye artwork sits in exactly the "extra pixels" ETF lets hold transparency (client) |
| `compat.IncapacitatedDisguisedNameMixin` | Incapacitated's downed, revived and "Reviving X" messages name a disguised player by the borrowed face (`@Pseudo`, `require = 0`) |
| `compat.DiscordMcChatDisguisedAvatarMixin` | Discord-MC-Chat's webhook avatar shows a disguised player's borrowed face (`@Pseudo`, `require = 0`; server only) |
| `compat.GravesGraveDisguiseMixin` · `compat.GravesBlockEntityDisguiseMixin` | Universal Graves shows the face a player died wearing — name, skin, decorative grave — while ownership stays theirs (`@Pseudo`, `require = 0`) |
| `ItemBordersConfigFix` (no mixin) | Breaks ItemBorders 1.2.2's permanent config load/correct/rewrite loop under Forge Config API Port; a no-op when the mod is absent or its file already sound |
| `quirks.FireDamageQuirk` (via `LivingEntityFireDamageMixin`) | All fire damage, for everyone, multiplied by `0.4` (its comment says half — see *Open*) |
| ~~`quirks.SpinKnockbackHandler`~~ | Gone (2026-10-22): the spin is a move of the chain now (`Combo`'s spin, the fifteenth round). It was: every 22.5° of yaw either way a step (so a wiggle counted), +20% knockback a step, no damage |
| `EndCrystalEntityRendererMixin` | Removes bobbing for tagged fake End Crystals (client) |
| `ItemRendererAccessor` · `ItemRendererMixin` · `ModelLoaderMixin` | The `*_pawheld` held-model swap for listed weapons (client) |

### Rice panicle growth (`RicePanicleGrowthMixin`)

Farmer's Delight rice is two blocks, and only the bottom was tuned. `RiceBlock` overrides `randomTick` with a flat `chance = 10.0F` → `(int)(25/10)+1 = 3`, a **1 in 3** roll. `RicePaniclesBlock` overrides nothing, so it inherits `CropBlock`'s moisture-based roll — and moisture is meaningless here: `getAvailableMoisture` scans the 3×3 at `pos.down()` for farmland, but rice is planted *in water* (`RiceBlock#canPlaceAt` demands a full water source) and the block under a panicle is the stem. No farmland is ever found, so moisture sits at its 1.0 floor, and in a real paddy the neighbouring panicles trip the same-crop-adjacency penalty and halve it to 0.5.

| Block | Divisor | Chance per random tick |
|---|---|---|
| Rice stem | `(int)(25/10)+1 = 3` | 1 in 3 |
| Panicles, isolated | `(int)(25/1.0)+1 = 26` | 1 in 26 |
| Panicles, in a paddy | `(int)(25/0.5)+1 = 51` | 1 in 51 |

8.7×–17× slower than the half beneath it, which is why the stem shoots up and then the crop stalls. FD clearly knew moisture was useless for a water crop — hence the stem's hardcoded constant — and just never applied it to the top.

The mixin reuses FD's own constant for the panicles. At `GROWTH_CHANCE = 10.0F` both halves roll 1 in 3, so a full plant costs 3 stem stages + 3 panicle stages ≈ 7 successful rolls — the same random-tick count as wheat's 7 stages on hydrated farmland, which also divides to 3. `GROWTH_CHANCE` is the only knob: 10.0F → 1 in 3 (wheat parity), 5.0F → 1 in 6, 2.5F → 1 in 11.

It targets `CropBlock` because `RicePaniclesBlock` never declares `randomTick` — there is nothing on the class to inject into. The block is matched by registry id (FD isn't a compile dependency) and the result cached on the instance, so every other crop costs one null check and keeps vanilla behaviour.

### Blocking Spell Power / Spell Engine enchantments (`BlockedEnchantmentMixin`)

Spell Power's `config/spell_power/enchantments.json` has an `enabled` flag per enchantment, and for seven of eight it works: `AmplifierEnchantment` folds `config.enabled` into `isAvailableForRandomSelection()`, `isAvailableForEnchantedBookOffer()` and `getMaxLevel()`, which keeps them out of enchanting tables, `enchant_with_levels` loot and villager books. Same for Spell Engine's `infinity`. Those are all handled by config — `"enabled": false` — and are deliberately *not* listed in the mixin, so the config file stays the source of truth for everything that honours it.

**`spell_power:magic_protection` is the exception.** It's a `MagicProtectionEnchantment extends ProtectionEnchantment` and overrides neither availability method; its `getMaxLevel()` returns `config.max_level` with no `enabled` check. Setting `"enabled": false` does nothing — it keeps rolling onto armour, which is the only thing it goes on.

`"max_level": 0` isn't a fix either. It drops the enchantment from `EnchantmentHelper.getPossibleEntries` (that loop counts `maxLevel` down to `minLevel` and never runs), covering tables and `enchant_with_levels`. But `EnchantRandomlyLootFunction` and the villager book factory both call `MathHelper.nextInt(random, minLevel, maxLevel)`, which is `min >= max ? min : …` — with min 1 and max 0 it returns **1**, so those paths keep handing out level-one Magic Protection.

Hence three hooks, since no single one closes every door: `isAvailableForRandomSelection` (tables, `enchant_with_levels`, and `enchant_randomly`'s first filter), `isAvailableForEnchantedBookOffer` (librarian trades), and `isAcceptableItem(ItemStack)` (anvils, `/enchant`, `enchant_randomly`'s second filter). The first is still required because `getPossibleEntries` asks `enchantment.type.isAcceptableItem(Item)` — the `EnchantmentTarget` — not the stack overload. The blocked flag is resolved once per enchantment instance and cached.

Only affects *generation*: enchantments already written into an item's NBT keep working, so existing gear needs a grindstone.

### Camping's backpack keybind (`CampingBackpackKeybindMixin`)

Camping 2.0.0 ships **two** server handlers for `camping:open_backpack` and wires up the wrong one. `FabricCampingNetwork.registerServerPacketReceivers` calls `FabricOpenBackpackC2SPacket.receive`, which is half-written: `getTrinketBackpack()` is a stub returning `ItemStack.EMPTY`, so a backpack worn in a **Trinkets** slot is never found and the key does nothing — no screen, no sound, no log line. The chest-armour branch isn't much better: `openPortable` builds a fresh empty 24-slot container and calls `loadFromItem()`, also an empty method, so it opens a permanently empty bag that never writes back; and `isBackpack` only accepts `BackpackBlockItem`, so the Enderpack/Enderbag do nothing either.

The complete implementation is already in the jar and simply orphaned — nothing in Camping references `OpenBackpackC2SPacketHandler.handle`. It resolves the backpack via `Services.PLATFORM.getEquippedBackpack` (chest slot, then `TrinketsHelper`), opens the ender chest for the Enderpack/Enderbag, reads `BlockEntityTag` into the container, and seeds that tag on first open; contents then persist because `BackpackContainer.markDirty` writes back into the equipped stack. `CampingItems.BACKPACKS` excludes the ender variants, so the two branches can't both fire.

The mixin cancels the stub and delegates. Reflection rather than a direct call because Camping isn't on the compile classpath, and adding it to `libs/` for one static call with a vanilla-only signature would couple the build to a jar it otherwise doesn't need; the lookup is cached and only runs on a keypress. If the lookup fails — a Camping build that renamed or finished the handler — nothing is cancelled and Camping's own path runs unchanged, so this can only add behaviour back, never remove it.

**This one is server-side**, unlike the other two compat fixes — the packet receiver runs on the server, so the mod has to be updated there for it to take effect.

### Carried chests vs Enhanced Block Entities (`CarryOnEnhancedBlockEntityModelMixin`)

`CarryRenderHelper.getRenderBlock` prefers the **block** model and only falls back to the item model when `getRenderType() != MODEL`, the model is builtin, or it has no quads. Vanilla chests are `ENTITYBLOCK_ANIMATED`, so Carry On normally takes the item model — `minecraft:item/chest`, a `builtin/entity` model that routes through `BuiltinModelItemRenderer` to the chest BER.

EBE flips every one of those tests: its `AbstractBlockStateMixin` rewrites `getRenderType()` to `MODEL` for each enhanced block, and its `DynamicBakedModel` is neither builtin nor quad-less. Carry On therefore keeps the block model and feeds it to `ItemRenderer.renderItem`, whose first act is `model.getTransformation().getTransformation(mode).apply(...)` — and `DynamicBakedModel.getTransformation()` returns **null**, because EBE's models only ever serve the block renderer, which never asks for a display transform.

The resulting NPE is swallowed by `renderBakedModel`'s bare `catch (Exception ignored) {}`, so the block silently doesn't draw and **nothing reaches the log** — it reads as "chests don't render" rather than as a crash. Furnaces and other plain block-model blocks are unaffected; every EBE-enhanced block (chests, beds, shulker boxes, bells, signs, decorated pots) hits it.

The mixin intercepts `renderBakedModel` — the single funnel both `drawThirdPerson` and `drawFirstPersonBlock` reach — and draws the item model when `getTransformation()` is null, i.e. exactly what Carry On does without EBE. The chest-BER path stays intact under EBE because EBE only cancels the private static `render(BlockEntityRenderer, BlockEntity, float, MatrixStack, VertexConsumerProvider)`, while `BuiltinModelItemRenderer` goes through `renderEntity(...)` and calls the renderer directly — which is why chests already render fine in the hand and inventory. Keyed on the null transform rather than on EBE or on chests, so any other mod with transform-less block models is covered too.

### Tracked-data desync seatbelt (`DataTrackerTypeMismatchMixin`)

`DataTracker.registerData` hands out **positional** ids — a `TrackedData` key's number depends on how many keys were already registered against that class when its holder was class-initialised. Vanilla's ids are fixed; every mod-registered key lands wherever load order puts it. Client and server therefore only agree if both load the same set of mods that register keys on that class.

When they don't, ids shift and the server writes field *N* with a value the client's field *N* can't hold. Vanilla's `copyToFrom` answers that by throwing — from **inside** `writeUpdatedEntries`' loop over one `EntityTrackerUpdateS2CPacket`, so **every remaining entry in that packet is discarded**. `DataTracker.entries` is an `Int2ObjectOpenHashMap`, so which fields survive is hash order, not id order — i.e. luck.

Seen on the server: **Real Nicknames** (`nicknames`) was installed client-side only. It registers `TrackedData<String> ACTIVE_NICKNAME` on `PlayerEntity`, consuming one player slot the server never allocates, so every mod-registered player key after it sat one id high on the client. Carry On stores its whole carry state in one `PlayerEntity` tracked NBT field (`CarryOnDataManager.CARRY_DATA_KEY`, id 30 server-side, 31 client-side), so every carry update threw — 271 times in one session. Fallout: the client never learned anyone was carrying, so `CarriedObjectRender.drawThirdPerson` drew nothing in the arms; a carried *player* fell back to vanilla passenger placement (`getHeightOffset` ≈ +1.35 instead of Carry On's 0.6-forward `positionRider`), which put them on the carrier's head **and** wrapped the carrier's camera inside their hitbox — `ProjectileUtil.raycast` scores an entity containing the ray origin at distance 0, so the crosshair locked onto the carried player permanently and every right-click became an entity interact, making them impossible to put down. Collaterally, the aborted packets dropped `PlayerEntity.PLAYER_MODEL_PARTS` for players spawning into view, so second skin layers vanished until reconnect.

The mixin cancels the copy on a serializer mismatch and warns once per (entity type, field id). It's a **seatbelt, not a repair** — the mismatched field's value is still lost, so its owning mod stays broken until the client and server mod lists agree. Registered client-side only: `writeUpdatedEntries` is only reached from `ClientPlayNetworkHandler`.

---

## Mixin Count Summary

Counted from `cataclysm.mixins.json`, `cataclysm.etf.mixins.json` **and** `cataclysm.bewitchment.mixins.json`
on 2026-10-17, after the class reduction (see *Fewer classes*): every entry, accessors and invokers
included. The ETF config exists because its one mixin implements an interface from ETF's jar, and the
Bewitchment one because its mixin targets a Bewitchment class; each has a plugin that skips it entirely
when its mod is absent, rather than failing to load. Checked in both directions: 124 entries, 124
`@Mixin` classes; three more since for Sorcery (2026-10-18), 127 (its HUD mixin swapped for a mouse one
2026-10-19, so still 127), and its first-person arm glow, 128; the stun's three (keys, look, ice), 131;
the locked limbs and hidden bodies, 132; the sparring dummies' goals accessor, 133; Spell Engine 1.10's
container source swapped for the slot one (2026-10-21), 133; the thirteenth round's held item's glow,
particle tint, status effects' exception and the combos' swing timing, 137 (counted again from the four json
files: 79 common, 58 client); the fourteenth's first-person arm invoker and the sword's blocking turn, 139; the sixteenth's kinetic pair (every move
watched for a wall, knockback remembered), 141 (counted from the four json files: 81 common, 60 client);
the dreamscapes' four (2026-10-29: the stash in the player file, the visit's changes, still water, still
gravel), 145 — counted from the four json files both ways, 145 entries and 145 classes, 85 common, 60 client;
Berlin's second moon (the sky hook), 146 — again both ways, 85 common, 61 client; no random ticks in dream
worlds (weather went into the existing `World` mixin), 147 — both ways, 86 common, 61 client; Rafiu9's Illager
RTS (merged 2026-11-12), sixteen, 163 — both ways, 99 common, 64 client. The build system's moves (2026-11-13)
left it at 163, both ways. Rafiu9's raid orders, fire volleys and ravager impacts (`3832ddc`) and raid captains,
Royal Guards and terrain impacts (`49c34fe`), merged 2026-12-07: twenty-six, 189 — both ways, 115 common, 74 client,
now from five json files (the fifth, `cataclysm.enchancement.mixins.json`, holds one `@Pseudo` mixin on
Enchancement's brimstone, so it is skipped where Enchancement is not installed). The ETF 7.2 port (2026-12-08):
a second ETF mixin, one per shape of ETF's interface, only one of them ever applied, 190 — both ways, 115 common,
75 client, from all six json files (the sixth, `cataclysm.arsenal.mixins.json` with Arsenal's four, was in the
count already but not named here). The stun's hold (2026-12-12): `ServerPlayNetworkHandlerSorceryMixin`, a stunned
player not counted as flying, 191 — both ways, 116 common, 75 client. The plummet (2026-12-13):
`GameRendererSorceryMixin`, your own view rolled as you fall, 192 — both ways, 116 common, 76 client (the fall's
other hooks went into `LivingEntitySorceryMixin` and `LivingEntityRendererSorceryMixin`).

| System | Common | Client | Total |
|---|---|---|---|
| Character spell books + abilities (incl. Grand-only crafting, Bloodspark shock, Scott's four and his Bewitchment ward) | 15 | 1 | 16 |
| Hotbar powers (incl. the key-hint width, the character-book tooltip, the power spell source in common, and Sorcery's fifteen: client, mouse, arm pose, first-person arm, held item, the arms' invoker, spell particles, status-effect particles, keys, look, bodies, the fall's view roll; the stun's hold and plummet and the chain's hits, a stunned player not counted as flying, and the dummies' goals accessor, in common) | 4 | 17 | 21 |
| Combos for everyone and kinetic damage (the swing's charge; every move watched for a wall, and knockback; the sword's first-person blocking turn) | 3 | 1 | 4 |
| Hurling | 10 | 9 | 19 |
| Loyalty return | 5 | 4 | 9 |
| Egg hunt | 4 | 0 | 4 |
| Morph (incl. block forms, the two ETF mixins (one for ETF 7.1, one for 7.2), the skin-alpha repair in the shared `client` package and LambDynLights' block-form light) | 26 | 23 | 49 |
| Villager farming | 5 | 0 | 5 |
| Dreamscapes (the stash in the player file, a visit's changes and no weather, still fluids, still falling blocks, no random ticks; a scene's sky) | 5 | 1 | 6 |
| Misc / compat / fixes (incl. Incapacitated, Discord-MC-Chat and Graves disguise compat, trinket slot numbering) | 10 | 7 | 17 |
| Illager RTS (Rafiu9's: ravager riding and its rider's AI; the raid manager's accessor, the Seek horn, Seek raids and their raiders' goals, raid TNT's fire, RTS buildings kept from explosions, door-breaking and fire spread and world fire; settlement trading; the victory crossbow; fire arrows, thrown torches and caravan-animal following; the Duskbinder's ward, fangs, golem, pose, projectiles, spell visuals, targeting and totem, and the ward's projectile accessor; the Beast Tamer's roar; the Illusioner's last stand; Starfall's pull; Enchancement's brimstone against the ward (its own config, `@Pseudo`); client: the ravager rider's input, the RTS input, builders eating, incendiary arrows' fire and trail, the ravager's stagger, Starfall's soul tracker and terrain, the Duskbinder's ward model, camera, fangs and sinking, the Illusioner's last-stand model) | 29 | 13 | 42 |
| **Total** | **116** | **76** | **192** |

**A mixin that is not listed in the json is completely silent.** `LivingEntityRendererMorphMixin` was
written, compiled, documented and reasoned about for weeks while never being registered — `isFeature()` was
always false and every entity-format layer was classified as body. No warning, no crash, `BUILD
SUCCESSFUL`; the only symptom was the IDE reporting no usages. That was the second silent failure from this
file in opposite directions. **Re-derive this table from the json rather than editing it by hand.**

Morph is still the largest system by mixin count. Most of what used to make it so were accessors and
invokers, the cost of driving vanilla's animation state on entities that are never ticked; those are the
access widener's now.

---

# Changelog — Problems Solved (July 2026 session)

Every problem hit during the god-powers / hurling overhaul, with the fix.

## God powers

### 1. Malum staves bypassed magic immunity/reduction
Valtr (immunity), Parzival/Kjenta (50%) only checked vanilla `minecraft:magic`/`indirect_magic`. Malum's staves all deal its own `malum:voodoo` type (which also bypasses armor/resistance/i-frames), tagged into the conventional `c:is_magic`. Fix — shared definition in `character.damage.MagicDamage`:
```java
public static final TagKey<DamageType> IS_MAGIC =
        TagKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier("c", "is_magic"));

public static boolean isMagic(DamageSource source) {
    return source.isOf(DamageTypes.MAGIC)
            || source.isOf(DamageTypes.INDIRECT_MAGIC)
            || source.isIn(IS_MAGIC);
}
```

### 2. Gods could be one-shot by falls
Requirement: fall/kinetic damage stops at half a heart, but kills from half a heart. One shared ability (`KineticDeathProtection`) + one `modifyAppliedDamage` mixin:
```java
if (victim instanceof ServerPlayerEntity player && protectedCheck.test(player)
        && isKinetic(source)) {
    float health = player.getHealth();
    if (health > 1.0F) return Math.min(amount, health - 1.0F);
}
return amount;
```
`isKinetic` = `DamageTypeTags.IS_FALL` + `FLY_INTO_WALL`. Predicates from both characters OR together.

## Hurling system cleanup (pre-rework)

### 3. A 562-line mixin into the mod's own entity
`ThrownScytheEntityMixin` patched `ThrownScytheEntity` with `@Shadow`/`@Redirect`/`require=0` — several methods effectively existed twice with different behavior. Folded entirely into the entity; entity implements `PinnedHurledWeaponAccess` directly.

### 4. Thrown weapon dealt 1 damage after chunk reload
The entity recomputed damage from its stored stack — which carries the "thrown" NBT marker, and marked stacks report **no attribute modifiers** (by design, via `DisabledHurledWeaponItemStackMixin`). Fix in `setThrownStack`:
```java
ItemStack unmarked = copy.copy();
HurlingBackSlotHelper.clearThrownMarker(unmarked);
this.setDamage(getAttackDamageFromStack(unmarked));
```
Also unified the two competing damage formulas into one.

### 5. Config stat'd the disk every call
`HurlingConfig.get()` ran `Files.exists` + `getLastModifiedTime` per call — from render/tick loops. Now polls mtime at most every 2s (hot reload retained).

### 6. Phantom item / deleted hotbar slot when pinned holding an Arsenal back weapon
A pinned-tick loop wrote `getStackInHand()` back with `setStackInHand()` — a no-op in vanilla, but Arsenal overrides `getMainHandStack()` to return the *back-slot* stack while drawn, so the loop stamped a copy over the selected hotbar slot every tick. Fix: deleted the loop (it never did anything useful).

### 7. Death handling via mixins
`onDeath` mixins for both systems replaced with Fabric's event:
```java
ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
    if (entity instanceof ServerPlayerEntity player) {
        HurlingBackSlotHelper.restoreThrownStacksForDeath(player);
        discardOwnedHurledWeapons(player);
    }
    return true;
});
```

## Boomerang flight development

### 8. Throw charge time
10-tick trident charge → `if (useTicks < 1) return;` — effectively instant.

### 9. Homing missed moving players
Two causes: pursuit-curve tail-chasing and asymptotic easing never closing the last half-block. Fixes: lead prediction (`aim = center + movementPerTick * ticksToImpact`, movement clamped to 0.35/tick so knockback spikes don't fling the aim), and easing that ramps to full correction close-in:
```java
double effectiveEasing = MathHelper.lerp(closeness, TURN_EASING, 1.0D);
double turnRadians = Math.min(angle * effectiveEasing, maxTurnRadians) * eased;
```

### 10. Flight twitching / "moves toward blocks then snaps back"
Root cause: entity registered with arrow-style networking (`trackingTickInterval(10)`, no velocity sync) — the client extrapolated straight lines between updates while the server curved. Fix:
```java
FabricEntityTypeBuilder.<HurledWeaponEntity>create(SpawnGroup.MISC, HurledWeaponEntity::new)
        .trackRangeBlocks(128)
        .trackedUpdateRate(1)
        .forceTrackedVelocityUpdates(true)
```

### 11. Residual per-tick snap at sharp turns
Even at rate 1, the client's one-tick-stale integration disagrees by up to half a block at 15–40°/tick turns, and vanilla applies packet positions as instant snaps. Fix — ease corrections in:
```java
@Override
public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps, boolean interpolate) {
    if (!getWorld().isClient || shouldFreezeClientWithoutProjectileTick()
            || squaredDistanceTo(x, y, z) > 16.0D) { super...; return; }
    packetTargetX = x; packetTargetY = y; packetTargetZ = z; hasPacketTarget = true;
}
// per client tick: setPos(pos + (target - pos) * 0.4)
```

### 12. Returning-state rotation flickered ("glitching between point of return and player")
The return animation divides `recallRenderTicks / 8` — but the counter only incremented in server-side recall code the client never runs, so client progress sawtoothed 0→⅛ forever. Fix: client mirrors the counter in `tickClientRenderState`, reset on the tracked state transition.

### 13. Pinned player stuck at their standing spot, not at the wall
A player's position is client-owned; the server moved them but never told their client, whose freeze mixins then fought the server. Fix: pin position synced via tracked data (`PINNED_POS_X/Y/Z`), client freeze uses the synced value, and the pin sends a real teleport:
```java
serverPlayer.networkHandler.requestTeleport(pos.x, pos.y, pos.z, clampedYaw, clampedPitch);
```

### 14. Phantom pins / bounce flip-flop around entity hits
`onEntityHit` (and earlier `onBlockHit`) ran on the client, where `damage()` no-ops — the client executed its own pin/bounce with local data and fought the server. Fix: both are server-authoritative (`if (getWorld().isClient) return;`).

### 15. Weapon lodged in the ground, spinning in place
Vanilla `PersistentProjectileEntity` silently latches its own `inGround` when the projectile's *position* ends up inside a block's collision box — no `onBlockHit` call, so deflection logic never ran. Fix (`handleSilentGroundLatch`): read/clear `super.inGround` each flight tick; during no-stick flight pop out (+0.35, upward nudge), during free flight convert to a proper stick.

### 16. Sticking into walls while hunting / returning
Steered flight now deflects off blocks (velocity projected onto the surface plane + small off-face push, ground hits get a skim-hop), with a wedge detector (12 consecutive deflect ticks → recall). Free throws still stick, then auto-recall after 20 ticks (Loyalty-style).

### 17. Return orbiting the player forever
At hover speed with the gentle 15°/tick return cap, the turning circle (~5 blocks) was wider than the catch radius (2) — geometrically unable to converge. Fix: return turn cap eases to 35°/tick inside 5 blocks; catch radius 2.5.

### 18. Spin stopped dead / phantom spin-up on recall
Recall spin now carries the flight's spin rate as decaying momentum (×0.82/tick), settles onto a flat handle-first rest angle, and is seeded **zero** when recall starts from a stuck/pinned state (which wasn't spinning). The recall renders with the *same rotation composition as flight* (yaw + easing bank + winding-down spin) so the state flip can't pop.

### 19. Post-kill float-away
Unlocked kills used to continue the outbound arc. Now any kill flips straight into the return; plus a guard: if too slow to steer while `noGravity`, gravity is restored so it can never hover off.

### 20. Held right-click recall converted into an instant throw
Vanilla cooldowns only gate *starting* a use; a use begun as a recall stayed active across the weapon's return and threw on release. Fix in `onStoppedUsing`:
```java
if (player.getItemCooldownManager().isCoolingDown(sourceStack.getItem())) return;
```

## Features shipped

- **Aim assist** (screen-space): angle off the crosshair minus apparent target size, distance-scaled cone (8° + 15° close bonus), LOS at throw, target-locked for the whole flight.
- **Teardrop boomerang** free flight: tightening outbound turn (3→8°/tick), climb above throw line, lay-over bank (peak ~50°), drift-turn scrub + exit re-acceleration, gravity sag, hover-back, direct-to-hand catch, catch arm-raise inside 10 blocks.
- **Recall polish**: brake-then-accelerate, slight curve, backwards spin wind-down, front-faces-away orientation, recoil hits (half damage, once per entity) on pass-through.
- **Pinning**: any-direction wall fallback (curved approaches often hit parallel to the wall), bank-based pin height (head/feet blacklisted), left-hand mirrored pose, **ground pins** for crawling/sprint-swimming targets (held in crawl pose via `EntityPose.SWIMMING` enforced at all four freeze points), survivor recoil-to-recall (only kills slash through).
- **Cooldowns**: 10s after pin-recalls (`pinnedSomethingThisThrow` flag, NBT-persisted), 2s other recalls, none for natural catches — melee unaffected (vanilla `ItemCooldownManager`).
- **Timers**: ground-stick auto-recall 1s; in-flight failsafe 20s; park-in-wall after a pinned target dies stays until recalled.
- **Balance pass**: aim cone 10°→8°, lock range 128→64, terminal turn 50→40°/tick, recall clip damage ×0.5.

### 21. Recall twitch — the spin *settle* was never frame-interpolated
The wind-down phase interpolated fine (`spin + returnSpinVelocity * tickDelta`), but once the momentum decayed below the threshold, `returnSpinVelocity` is set to **0** and the rest-angle settle takes over — moving up to 14° per tick with nothing for `getReturnSpin` to extrapolate from, so it stepped once per tick. Fix: keep last tick's angle and interpolate across the step (wrapped, so the 360° rollover doesn't flip the model backwards for a frame):
```java
prevReturnSpin = spin;                        // in the client tick, before updating
spin = (spin + returnSpinVelocity) % 360.0F;
...
// renderer:
return prevReturnSpin + MathHelper.wrapDegrees(spin - prevReturnSpin) * tickDelta;
```

### 22. Weapon planted itself in treetops
Leaves have a collision shape, so both the raycast hit *and* vanilla's silent `inGround` latch treated them as walls. Fix: `cataclysm:hurling_pass_through` block tag checked in `onBlockHit` and `handleSilentGroundLatch`.

### 23. Weapon stopped dead in water
`PersistentProjectileEntity.getDragInWater()` returns 0.6 — ~40% of the velocity lost *every tick*. Fix: override to the in-air `0.99F` and apply a single 20% penalty on water entry (`applyWaterEntrySlowdown`, edge-triggered on `isTouchingWater()`), so submerged flight is ~20% slower instead of decaying to nothing.

### 24. The real twitch: vanilla's `inGround` latch, and our field shadowing it
`HurledWeaponEntity` declares `private boolean inGround`, which **shadows** `PersistentProjectileEntity.inGround`. Vanilla's `tick()` sets *its own* field whenever the weapon's position lies inside any collision box, then early-returns without moving:
```java
if (!blockState.isAir() && !bl) {
    VoxelShape voxelShape = blockState.getCollisionShape(world, blockPos);   // leaves = full cube
    for (Box box : voxelShape.getBoundingBoxes())
        if (box.offset(blockPos).contains(this.getPos())) { this.inGround = true; break; }
}
if (this.inGround && !bl) { ++this.inGroundTime; return; }   // never moves again
```
Consequences, both fixed:
- **Client-side** nothing ever cleared it, so any weapon that grazed a wall the server skidded off — or flew through foliage — froze mid-air *spinning* while the server flew on, and the next position packet yanked it. That is the twitch. The client now clears `super.inGround`/`inGroundTime` every tick: the server owns all stick decisions, and genuinely stuck weapons never reach that code (`shouldFreezeClientWithoutProjectileTick`).
- **Server-side** `handleSilentGroundLatch()` cleared the flag but vanilla re-latched it *inside the same* `super.tick()`, before the movement code — so the leaves fix from #22 never actually worked. Fixed with `HurledWeaponFoliageMixin`, redirecting the one `getCollisionShape` call in `tick()` to report an empty shape for `cataclysm:hurling_pass_through` blocks (verified against the mapped jar: exactly one call site, so the redirect is unambiguous). The raycast still reports the hit; `onBlockHit` ignores those blocks.

### 25. Pinned to a wall the weapon was flying away from
The `tryAnyWallPin` fallback (added so curved approaches that hit parallel to a wall could still pin) iterated **all four** horizontal directions, so it happily slammed a target into a wall behind the flight. Replaced with `tryTrajectoryWallPin`: only push directions with a positive dot against the flight qualify, best-aligned first, nearest wall wins.

## Performance / hygiene

- Client pinned-scythe lookup searched a 128-block box several times per frame → capped at 8 blocks.
- Egg-hunt container-NBT scan per item entity per tick → once per second.
- `-Xlint:deprecation` enabled; all 12 warnings audited (benign `AbstractBlock` override idiom + `BLOCK_ATLAS_TEXTURE`).
- Server "Can't keep up" spikes investigated: login chunk-loading + autosave/GC on a shared localhost machine, not mod code. Recommendation: Lithium + FerriteCore + Krypton server-side (none installed).
- Dead code removed: `ExampleMixin`, unused `ServerPlayNetworkHandlerAccessor`, never-registered duplicate `LoyaltyPlayerActionDropProtectionMixin`, never-decremented `pendingPinnedResolveTicks`, write-only `breakFreeJitterDirection`, always-false arm-pose path, unused Malum imports.

### 27. The trail rendered nothing — three stacked bugs, and how they were found
The trails drew *absolutely nothing* — no error, no crash, no log line. Three separate bugs were stacked on top of each other, and each one alone was enough to make the feature invisible. Guessing failed repeatedly; **temporary logging at every stage of the pipeline** (registration → tip scan → per-frame call → first draw, plus a probe dumping `entityPos` / `cameraPos` / `matrixTranslation` side by side) is what actually solved it. Worth remembering: *"renders nothing" has no stack trace, so instrument the pipeline instead of theorising.*

**27a — Unregistered render type.** `VFXBuilders.createWorld()` writes into `RenderHandler.DELAYED_RENDER`, Lodestone's deferred VFX buffer. That buffer only holds a `BufferBuilder` for types passed to **`RenderHandler.addRenderType(...)`**, and `endBatches()` only flushes those. Our type was never registered, so every frame wrote vertices into a buffer nothing ever drew. Fixed in `CataclysmClient` — and the ordering matters: our call must precede Lodestone's `RenderHandler.onClientSetup()`, which builds `DELAYED_RENDER` from those maps (the log confirms it does).

**27b — The entity render matrix is in VIEW space, not just camera-translated.** The tips were being converted to world space with `matrixTransform(tip) + cameraPos`. The diagnostic made it obvious:
```
expected entityPos - cameraPos = (15.78, 68.06,  70.87)   length 99.5
actual   matrixTranslation     = (54.55, 72.16, -41.49)   length 99.5
```
Identical length, different direction ⇒ the vector was **rotated**. `GameRenderer.renderWorld` multiplies the camera's pitch/yaw into the MatrixStack *before* entities render, so the stack is `R_view × T(entity − camera)` — adding a world-space camera position to a view-space vector is meaningless, and the points landed ~200 blocks away, off-screen. Fixed by replaying only the item's rotations onto a **fresh** `MatrixStack` (no view, no translate) to get a clean entity-local offset, then adding the entity's render position. The camera is now out of the maths entirely.

**27c — `NO_LIGHTMAP` made every vertex black.** With the geometry finally in the right place it was *still* invisible. The answer was in Lodestone's own shader, `generic.vsh`:
```glsl
uniform sampler2D Sampler2;
...
vertexColor = Color * texelFetch(Sampler2, UV2 / 16, 0);   // lightmap
```
The vertex shader multiplies vertex colour by the lightmap sample. With `NO_LIGHTMAP` the sampler is unbound, the sample is black, `vertexColor` becomes black — and additive blending of black adds nothing. The trail was drawing correctly, in pure invisible black. Fixed with `.setLightmapState(LIGHTMAP)`; the builder already supplies full-bright light coords (its default is `15728880`).

### 28. RESOLVED: the trail was black because `VFXBuilders.setColor` divides by 255
**The actual bug was one line, and it took an embarrassing number of wrong turns to find because a stale doc note ("silver-white streak") made the colour call the last thing suspected.** `team.lodestar.lodestone...VFXBuilders$WorldVFXBuilder.setColor(float,float,float)` **divides each channel by `255`** — it expects a 0–255 range. The trail called it with 0–1 values:
```java
.setColor(0.97F, 0.97F, 1.0F, 0.9F)   // r,g,b become 0.97/255 ≈ 0.0038; alpha (setAlpha) stays 0.9
```
so the vertex colour was `(0.0038, 0.0038, 0.0039, 0.9)` — an **opaque near-black**. The shader is `texture * vertexColor * ColorModulator`; texture and `ColorModulator` were both white the whole time, so the output was just that black vertex colour. Fix:
```java
.setColorRaw(TRAIL_RED, TRAIL_GREEN, TRAIL_BLUE)   // setColorRaw sets fields directly, no /255
.setAlpha(TRAIL_ALPHA)
```
(`setAlpha` already sets alpha raw, which is why the ribbon was fully opaque rather than discarded — a hint, in hindsight, that RGB and alpha were on different scales.)

**Facts nailed down along the way (all real, none of them the bug):**
- The render shader `position_color_tex_lightmap` (behind `POSITION_COLOR_TEXTURE_LIGHTMAP_PROGRAM`) is, in full, `color = texture(Sampler0,uv) * vertexColor; if (color.a < 0.1) discard; fragColor = color * ColorModulator;` — **no lightmap sample, no fog**. The old note that it "samples the lightmap" was wrong (that was Lodestone's `LODESTONE_TEXTURE`, dropped in #27c). So the "fade to black down the length" seen earlier was just the old texture's V-axis alpha feather going transparent over dark terrain, not a colour effect.
- Lodestone's `renderTrail` maps texture **U across the width**, **V along the length** (decompiled `renderPoints`). The texture is now a flat, fully-opaque white square; a thin ribbon can't carry a cross-width alpha feather (its edges take `u=0/1` and dominate), so all tapering is done by the width function.
- **Rendering was moved off Lodestone's deferred VFX buffer onto the entity's immediate provider** (`consumers.getBuffer(TRAIL)`, a plain vanilla `RenderLayer`), and the layer is flushed synchronously with `ColorModulator` pinned to white. This was originally done chasing a *suspected* stale-`ColorModulator` cause; that turned out not to be the bug (it measured `[1,1,1,1]`), but the change is kept — it's simpler than the Lodestone deferred path, needs no `RenderHandler.addRenderType`, and makes the colour genuinely state-independent. Its one downside is layering (see #30).

Method note (again, cf. #27): the fix came from **decompiling the exact `setColor` body**, after instrumenting the shader colour proved `ColorModulator` was white. When output is wrong, read the exact code that produces it — here, that included the *builder's* colour units, not just the shader.

### 30. RESOLVED: the trail rendered behind water and clouds
The trail was drawn in the **entity pass**, which runs before translucent terrain (water), particles, and clouds (verified from the decompiled `WorldRenderer.render` call order: translucent → particles → `renderClouds` → weather). So anything drawn later blended over it. Fix: **split sampling from drawing.** `sampleTrails(...)` (entity pass) advances history and queues world-space points; a `WorldRenderEvents.LAST` callback drains the queue with `renderQueued(...)` after clouds/weather. `AFTER_TRANSLUCENT` was rejected because it fires before clouds. Positioning is unchanged — in LAST the matrix stack carries only the camera rotation, so points are offset by the camera position, which reduces to the same `R_view · (worldPoint − cameraPos)` as the entity-pass draw. Depth test stays `LEQUAL` (no depth write), so the streak is still correctly occluded by solid terrain — it just no longer loses to water/clouds it is actually in front of.

### 32. RESOLVED: the trail described a different model than the one on screen (`_pawheld`)
Found while checking the trail against the mod's own wooden→netherite scythes. `ItemRendererMixin` swaps in a `<item>_pawheld` model inside `renderItem` for **every** `ModelTransformationMode` except GUI and GROUND — and a thrown weapon renders as `THIRD_PERSON_RIGHT_HAND`, so **the pawheld model is what actually draws**. But `HurledWeaponRenderer` fetched the plain model via `getModel(...)` and handed *that* to the trail, so both the tip pixel-scan and the display transform described a completely different drawing:

- **Different texture** — `netherite_scythe.png` is 16×16, `netherite_scythe_pawheld.png` is 32×32 *different artwork*; the scanned top anchor differs (x −0.156 vs −0.078 in model space).
- **Different display transform** — the plain model is `item/generated` (no rotation, translate 3, scale 0.55); the pawheld one inherits `cataclysm:item/pawheld_weapon` → `thirdperson_righthand` = rotation `[5,-90,55]`, translation `[0,9,1]`, **scale 1.7**. So the trail's tip matrix was rotated ~90° off and roughly **3× the wrong scale**.

Fix: `HurledWeaponRenderer.resolveRenderedModel(...)` looks up `<namespace>:<path>_pawheld#inventory` via `MinecraftClient.getBakedModelManager()` (falling back to the plain model when that returns the missing model), and uses it for `renderItem`, for `tipLocalMatrix`'s display transform, and for the tip scan. `HurlingTipLocator.getTips(stack, model)` now takes the model rather than looking one up itself, so it can never diverge from what's rendered. Resolution is by naming convention, so it covers every `_pawheld` item without duplicating the mixin's if-chain.

### 31. RESOLVED: the trails anchored beside the scythe instead of on it — the tips' X component
**The fix is one line, and it took a debug marker to find after five wrong guesses.**

`HurlingTipLocator` returns the sprite's farthest-apart opaque pixels, which for a scythe are **diagonal corners**: `(-0.47, 0.47, 0)` and `(0.47, -0.47, 0)`. Each therefore carries a large **X** term. Once transformed by the item's render matrix, that X shoved the anchor *sideways off the weapon's centreline*, so the trails streamed from empty air a short distance to either side of the blade. Fix in `tipWorld` — keep only the length axis:
```java
// was: new Vector4f(tip.x, tip.y, tip.z, 1.0F)
Vector4f offset = tipMatrix.transform(new Vector4f(0.0F, tip.y * TIP_SCALE, 0.0F, 1.0F));
```
Both anchors now sit on the model's centreline (its two ends), and the trail lines up with the blade. `TIP_SCALE` is 1.0 (full reach); lower it only if an anchor overshoots the visible tip. `HEAD_NUDGE` is 0 — it pushed the head *outward* and only widened the gap.

**How it was found (the part worth remembering).** Five theories were tried and all were wrong: texture UV axis, shader `ColorModulator`, deferred-vs-immediate pass, Lodestone's screen-space perpendicular degenerating end-on, and scaling the tip offset uniformly (then scaling only Y — which moved the anchor ~0.05 blocks, invisibly). What actually solved it was adding `DEBUG_TIP_MARKERS`: a red `VFXBuilders.renderSphere` drawn at the computed anchor. One screenshot showed the spheres sitting *beside* the blade at mid-height rather than at its ends, which named both the bug and the guilty axis immediately. **Same lesson as #27 and #28 — for "it looks wrong" bugs, render the intermediate value; don't reason about it.** The toggle is kept (default off) for next time.

**Not this bug, still true:** the end-on "splay" when the weapon flies straight at the camera is the *real tip path* — the tip spins 40°/tick and the trail holds 8 ticks, so it sweeps ~320° of a circle; side-on that projects to a line, end-on you see the whole sweep. A hand-built ribbon with a stable camera-facing perpendicular was tried, did **not** fix it (confirming the splay is the point cloud, not the ribbon maths), and was **reverted** — the project deliberately keeps Lodestone's `renderTrail` for geometry, to use and learn the library. If that sweep is ever unwanted, it's a design choice (decouple the anchor from spin / smooth the sampling / shorten the trail), not a bug.

### 29. RESOLVED: the trail head didn't connect to the weapon
The streak lagged a gap behind the blade. Cause: trail points were sampled **once per entity tick**, but the weapon renders at an **interpolated** position every frame — so between ticks the newest sampled point was up to a full tick stale, and at flight speed a tick is several blocks. Fix in `HurlingTrailManager`: keep the per-tick history for the body/tail, but **recompute the live tip every frame** (from the interpolated render position + the item's display-transformed tip offset) and append it as the head of the point list each draw. The head is now glued to the blade; a dedupe guard skips the extra point on the exact frame a tick sample was just taken, so there's no zero-length segment.

### 26. Trail vertex format mismatch (caught before it shipped)
Lodestone's `LODESTONE_TEXTURE` shader is built with `POSITION_COLOR_TEXTURE_LIGHT`. The trail render type was first declared with **`POSITION_TEXTURE_COLOR_LIGHT`** — a different element order, and a near-identical name. Both are just `VertexFormat` values, so it compiled happily and would only have shown up in game as garbage geometry or a crash. Resolved by decompiling the shader's static init (`field_20888`) and looking that intermediary name up in the Yarn mappings rather than trusting the name:
```
f | field_1584  | POSITION_TEXTURE_COLOR_LIGHT     <- what was written
f | field_20888 | POSITION_COLOR_TEXTURE_LIGHT     <- what the shader wants
```

## Concepts / not built yet

*(Nothing outstanding — the trails below were built; kept for the reasoning.)*

### Weapon tip trails (contrails) — original concept, now implemented
Idea: render a ribbon trail from the **tip(s)** of a hurled weapon (blade tip, and possibly a second at the haft) so the teardrop loop, the lay-over and the drift-turn read as a visible arc in the air rather than being inferred from the spinning model.

Proposed approach — use **Lodestone** (`libs/lodestone-1.20.1-1.6.2.3f-fabric.jar`, already an embedded dependency of Malum and on our classpath) *as a library*, rather than hand-rolling a renderer:

- Lodestone ships a trail/ribbon system (`TrailPointBuilder` + `VFXBuilders.WorldVFXBuilder#renderTrail`) that takes a list of world-space points with widths and colours and emits a camera-facing ribbon with a render type. That is exactly this job — no custom `RenderLayer`, buffer or shader work needed on our side.
- Data side: `HurledWeaponEntity` keeps a short client-side ring buffer of tip positions (one entry per client tick, ~10–15 entries ≈ 0.5–0.75s). The tip is derived from the same rotation composition the renderer already builds (yaw → bank → spin), so the trail automatically inherits the bank/lay-over/wind-down and needs no new synced state.
- Render side: `HurledWeaponRenderer` feeds the buffer into Lodestone's trail builder each frame, widths tapering to zero at the tail and alpha fading out, so it dissolves behind the weapon.
- Fits the existing state machine: emit only while `!isStuckRenderState() && !isPinnedRenderState()`, and let the buffer drain (rather than clear) on stick/pin so the trail settles instead of popping out.
- Colour could come from the weapon (e.g. Malum spirit colour) or per-item config, defaulting to a neutral white-ish gradient.
- Risks to check first: Lodestone is a *Malum* dependency, not one of ours — depending on it directly makes hurling require Lodestone at runtime. If that's unacceptable, the fallback is a minimal in-house ribbon renderer (~100 lines) with the same buffer design, or plain particles at the tip (cheapest, but reads as dots rather than a contrail).

Status: **built** — see *Hurling › Tip Trails*.

## The rename (scythe → hurling)

All classes/packages de-scythe'd so the system is weapon-generic: package `scythe` → `hurling`, `ThrownScytheEntity` → `HurledWeaponEntity`, `ScytheHurlingConfig` → `HurlingConfig`, `ScythePinning` → `HurlingPinning`, `ScytheBackSlotHelper` → `HurlingBackSlotHelper`, `CataclysmScytheTags` → `CataclysmHurlingTags`, etc. (17 files renamed, 34 touched). **Deliberately unchanged** for compatibility: entity registry id `cataclysm:thrown_scythe`, NBT marker keys (`CataclysmScytheThrown`, …), network channel ids, config filename and its field names, and `ArsenalScytheHitEffectsMixin` (which genuinely targets Arsenal's `ScytheItem`).

## Power icons: two containers in one slot, and a colour per character

**Asked for:** the form selector and the shapeshift power drawn as separate containers in the
same hotbar slot. It only has to look that way, not work that way. The icons are now greyscale
(`textures/spell/shapeshift.png`, `form_selector.png`, 18×18), and each character gets a colour:
Parzival lime, Kjenta purple.

**Two containers** come from `CharacterPower.secondaryIcon()`. Shapeshift returns
`FORM_SELECTOR_ICON`. `SpellHotbarPowerKeysMixin` splits that power's one view model into two:
selector on the secondary key (Z), then the spell on the primary (X). Each carries one key cap, and
the cooldown sweep stays on the spell. Only the list handed to `SpellHotBarWidget.render` changes.
The widget sizes its frame from that list, and Spell Engine's input still sees one spell. Powers
without a secondary icon (Scorched Earth) keep the single icon with both key caps.

**The colour** is declared with `PowerSlots.colour(BOOK_KEY, 0xRRGGBB)` in the character's
`register()`: Parzival `0x62EB69` (green since 2026-10-19; `0xC4EE3A`, lime, before), Kjenta `0xC878FF`
(her Shapeshift, since 2026-10-17). `PowerSync`
sends it after the slot map, and the compared state includes it, so a colour change alone
resyncs. With no powers it sends `NO_COLOUR`, so a character without a book leaves no tint behind.
`SpellHotbarPowerTintMixin` wraps the widget's `drawTexture` calls and multiplies the shader colour
in only when `ClientPowerSlots.tintFor(texture)` matches one of this player's power icons. It reads
the previous shader colour back rather than assuming white, because Spell Engine fades the bar
through it.

**Cheaper as a side effect.** `isPowerSpellIcon` used to rebuild every spell's icon identifier on
each call. The icon sets are now built once, when the sync packet arrives.

**Watch:** Spell Engine draws icons at 16×16 (`drawTexture(..., 16, 16, 16, 16)`). An 18×18 file is
squeezed to fit, so nearest-neighbour sampling drops two rows and two columns. If a line or an eye
goes missing in game, redraw at 16×16.

**Art, as settled (2026-09-30).** Shapeshift is a Minecraft head block drawn like an inventory
item, in isometric view. Steve's face is on the lit front and a creeper's is on the shaded side, with
one continuous lit seam at the corner where one becomes the other. The form selector is four mob-face
cards (creeper, wolf, bat, pig), the chosen creeper card raised and bright. Both are painted with
many greys (about 130 and 108) and texture grain, because the tint multiplies: a narrow or dark value
range comes out murky in colour. Parzival's tint is `0xC4EE3A`. The generator scripts lived in the
session scratchpad and are not in the repo.

**Colour by ramp, not multiply (2026-09-30).** The lime looked "off" whichever lime was picked,
because multiplying keeps one hue from light to dark, and dark yellow-green is olive. The first
tint, `setShaderColor`, is replaced by `PowerIconColour`, which builds a coloured copy of each icon
once, when the colour arrives. Each grey goes through three stops made from the one character
colour. At grey 158 (`MID = 0.62`) it is exactly the colour. Toward black it shifts up to 28° of hue
toward blue, down to value 0.14. Toward white it shifts up to 16° toward yellow, at 30% of the
saturation. For `0xC4EE3A`: grey 40 → `#2F5713`, 158 → `#C4EE3A`, 255 → `#FFFFC5`. The Java and the
preview script were checked to give identical values. The copies are `registerDynamicTexture`
textures, destroyed on a colour change and on resource reload (`power_icon_colours` listener). The
icon files' corners are now opaque, coloured from the bevel either side of them.

## Block forms: invisible blocks refused, block entities drawn

**Invisible blocks can't be worn.** `MorphTargets.isAllowed(BlockState)` is the one rule, used by
the picker (`FormCatalog.buildBlocks`), the power (`ShapeshiftSelection.isSelectable`), `/morph block`
and a join check in `MorphManager`. Refused: air, anything tagged `cataclysm:morph_blacklisted`
(blocks, currently `moving_piston`), and anything whose render type is `INVISIBLE` with no block
entity to draw it. That catches barrier, light, structure void and the fluids, all of which made the
wearer invisible behind a solid hitbox. Barrier, light and structure void have items, which is how
they were getting into the menu. A stale selection is ignored (`ShapeshiftSelection.get`), and a
stale worn form is dropped on join, so nobody logs back in invisible.

**Why block entities were invisible.** In 1.20.1 `BlockWithEntity.getRenderType()` returns
`INVISIBLE`, and signs, heads, banners, decorated pots and the end portal inherit it. The form was
drawn with `renderBlockAsEntity`, which returns at once for `INVISIBLE`. Blocks that are `MODEL` but
also have a renderer (bell, enchanting table, lectern, campfire, spawner, beacon) drew only their model.

**Now `character/build/power/morphing/client/render/BlockFormRenderer`** (the mixin only delegates):
- **Beds:** drawn by their renderer with no world, the only way it draws both halves. Beds looked like
  this before too, through the item path.
- **Blocks Enhanced Block Entities manages** (read live from its public
  `EnhancedBlockEntityRegistry.BLOCKS`): model only. EBE reports them as `MODEL`, and its
  `DynamicBakedModel.getQuads` returns its first sub-model, a complete static fallback. Adding the
  renderer would draw them twice.
- **`MODEL`:** model, plus the renderer if there is one. **`INVISIBLE`:** renderer only.
  **`ENTITYBLOCK_ANIMATED`:** `renderBlockAsEntity`, as before.
- There is one block entity per block state, shared, with the client world set. It is made on first
  use and cleared on disconnect. A renderer or constructor that throws gets that block skipped from
  then on, logged once. The renderer draws on its own copy of the matrix stack, so a throw can't
  unbalance the caller's.

**Whole forms (2026-09-30, user's call: draw the whole thing).** `BlockFormRenderer.partsOf`
draws a form as a list of parts; the hitbox stays one block:
- Anything with a `DoubleBlockHalf` property draws its upper half too: doors, tall plants, Malum's
  tall calcified blight.
- Model-drawn beds (coffins, sleeping bags, beds under EBE) draw the other `BedPart` one block along
  the facing.
- Lodestone multiblocks (Malum's crucible, catalyzer, repair pylon, obelisks) draw every piece of
  `IMultiBlockCore.getStructure()` at its offset. The core is only the bottom block; the tops are
  separate component blocks with their own models. Lodestone and Malum are required dependencies, so
  this uses them directly.
- Both properties are found by value type, not by vanilla's instance: the sleeping bag declares its
  own `PART`.

**Coffins and sleeping bags were black beds.** Both extend `BedBlock` without overriding
`createBlockEntity`, so they make a vanilla `BedBlockEntity`, whose renderer is vanilla's bed. The bed
renderer is now used only for beds vanilla itself draws that way (`ENTITYBLOCK_ANIMATED`, not EBE's).
Every other bed gets its model and never that renderer.

## Form picker: one row per block, its own versions in the popup, creative order

**Colour grouping was tried and dropped at the user's call.** A colour row fought the other
dimensions: every banner has two placements and every candle has stages. It also swept up pairs that
aren't colours at all, like sand and red sand. Each block is its own row again. A row's popup holds
what you choose to be; what the block *does* in place is switched with sneak (see "Shift" below):
- **Dust shapes moved to sneak** (2026-09-30). Anything with four `WireConnection` properties named
  north/east/south/west (redstone, Bewitchment's salt line, Supplementaries' gunpowder) now steps
  dot, line, corner, T, cross on sneak (`BlockFormToggles.dustShapesOf`), so its row has no popup.
  The `dust_*` lang keys are gone.
- **Stages:** every combination of the int properties `age`, `candles`, `pickles`, `eggs`, `layers`,
  `bites`, `hatch`, `charges`, minus whatever is the block's sneak switch (a crop's age, snow's
  layers). Combinations that share a `BakedModel` instance count once, default first, capped at 32.
  That keeps the rule general: a cactus's age comes out as nothing extra.
- **Stage blocks:** `<x>_cluster` with `small_/medium_/large_<x>_bud` in one namespace join the
  cluster's row (amethyst).
- **Popup scroll:** a popup remembers the scroll it opened at, and any scroll closes it. (Signs
  briefly had a vertical popup; signs no longer have a popup at all.)
- **3D previews:** 10 px per block, the size an inventory block item is drawn at, and clipped to
  their cell. Banners count as two tall. They are lit like the item's own icon
  (`ItemModels.getModel(item).isSideLit()`): a block shown as a flat sprite in the inventory gets
  flat lighting, because its thin faces go nearly black under the side lighting (coral fans).
- **Camping's tent:** the main piece's item places a head behind, a right piece clockwise and a right
  head behind that (from `TentMainBlock.onPlaced`), each two tall. `BlockFormShape.tentPieces`
  adds them, matched by id; the upper-half rule then runs over every piece.
- **Tent fix:** the side piece goes counter-clockwise. The bytecode calls `method_10160`, which the
  mappings name `getCounterClockWise`; it had been read as clockwise, which swapped the halves.
- **Drawn in place, viewed from the block.** A worn block is drawn in its own block space, as it
  sits when placed: a button touches its side, so it touches the wall it's snapped against. The
  *camera* moves onto what is drawn instead (`BlockFormCameraMixin`, after `Camera.update`'s
  `setPos`): `BlockFormRenderer.cameraOffset` is the centre of the parts' outline shapes from the
  middle of the block space, turned with the form, across the ground only (eyes stay mid-block).
  Reach and aim still come from the body, at most half a block away. (One round centred the
  drawing on the outline instead; that pulled buttons off their walls, and was reverted.) Popup
  previews do still centre on the outline.
- **Turning.** `BlockFormRenderer.poseOf`, with the maths in `BlockFormShape` (common).
  **Front = the wearer's front (2026-09-30, user's call).** `orient` gives every horizontal facing
  = look, and rotation = `fromYaw(yaw)`. So a furnace face, a chest latch and a sign's writing point
  where the wearer looks, stairs climb that way, a bed's head lies that way. A wall torch or button
  hangs on the wall *behind* the wearer. The placer's rule (face the placer) had every form standing
  backwards. `orient(state, yaw, world, pos)` then tries the other sides in order (right, left,
  front) for a block that needs something to hang on (`canPlaceAt`). The server writes the facing into
  the worn state when the form is set down (`BlockMorphHandler.snapToGrid` via `BlockFormToggles.settle`,
  and `MorphManager.apply` for a form put on while already snapped), because a bed's box depends on
  it and every side has to agree. Walking: `unoriented` (north / rotation 0) turned by `freeTurn`
  (`180 - yaw`, or `-yaw` for rotation blocks). It uses the **head** yaw (lerped `headYaw`), not the
  body's, which lagged and swung late. Wide forms (bed, tent) turn in quarter steps of the view yaw
  (see "Wide forms"). Snapped, a form is **never turned** (turn 0), so a block with no facing sits
  square to the world like a placed one.
- **Shift.** `BlockMorphHandler`, on the press not the hold. The first press moves a block-form
  player to the centre of their block (`snapToGrid`), only if the box fits there. Standing exactly on
  a block centre *is* snapped (`BlockMorphHandler.isSnapped`, common), so nothing new is synced, and
  walking off un-snaps. Each press after that, while snapped, goes to `BlockFormActions.onSneak`,
  which applies `BlockFormToggles.next(worn, Place)`: **one main switch per block**, the first it has
  of: open; lit (not a redstone torch, which redstone drives); alive (sea pickle `WATERLOGGED`: dry is
  the dead model, and luminance follows); eye (end portal frame); slab bottom/top; stairs `BlockHalf`;
  placement (the blocks sharing its item, times `WallMountLocation`, times a hanging sign's `attached`).
  **Placement only offers what could stand where the wearer is** (`possiblePlacements`: each candidate
  oriented to something it can hang on, kept if `canPlaceAt`), so no wall torch without a wall. The
  current one is matched by block and mount, not facing. Levers and buttons are placement blocks now:
  the wearer moves them between floor, wall and ceiling. Flicking and pressing are other people's
  (`byHand`; a button springs back after its own `pressTicks`, 30 wood / 20 stone). Then growth (a crop's `age`:
  `CropBlock`, stems, nether wart, sweet berries, cocoa, pitcher crop, but not cactus, cane or kelp,
  whose age is a hidden counter); layers (an int named `layers`, i.e. snow); dust shape. The first
  version cycled the full product (a door went open, then the other hinge...), which is browsing a
  block rather than using it. It is computed on the server from the worn state, so a client can only
  step its own block. State changes go through `MorphManager.switchBlock`, a light version of
  `apply` (room check, holder and box, sync, save; no kit, scale or tab-list work), because
  redstone and machines change forms by themselves too.
- **Sounds** (`BlockFormSounds`). Every state change, whether from sneak, a hand, redstone or a
  machine, plays the real block's sound for everyone nearby: door / trapdoor from its
  `BlockSetType`, fence gate from its `WoodType`, lever click (0.3, pitch 0.6 on / 0.5 off), button
  from its set, barrel, flint and steel / candle or campfire extinguish. Vanilla's volumes and
  pitches. A change with no sound of its own (slab flip, snow, growth) plays the place sound to the
  wearer only, and only for a key press.
- **The rest go to the picker** (`BlockFormToggles.setupsOf`): every switch that isn't the main
  one, plus a door's hinge. A door's hinge side, a trapdoor at the top, a lever or button on the wall
  or ceiling. Then the stage numbers of each, minus the main switch's, deduped by (block, model).
  Keying the dedupe on the block as well matters: two renderer-drawn blocks share an empty model.
- **Two-tall forms are two tall; wide forms are wide** (`BlockFormShape`, common). A form's parts
  moved from the renderer into `BlockFormShape.partsOf` (door/tall-plant upper halves, the other bed
  half, Lodestone multiblock pieces, Camping's tent), and `footprintOf` is the cells they fill
  (clamped to 2 blocks from the wearer). Height is its top: `MorphState.dimensions()` uses it for
  the box, and `MorphTraits` for the eyes: mid-block (0.5) for one tall, otherwise height × 0.81, a
  player's proportion, so a door sees from 1.62. The box grows because the eyes can't sit above it.
- **Where a form can be set down** (`BlockMorphHandler.roomFor`). Every cell the form fills must be
  air, water, or something a placed block pushes aside. Grass (`isReplaceable`) is replaced without
  drops. A flower or other plant with no collision is broken with its drops. Anything else refuses
  the snap: no settling into a dust line, a torch or a door. A block the wearer stands *on* (carpet,
  slab, path; collision top ≤ feet) doesn't count as in the way. On a wall, the snap also rounds `y`
  to a whole block.
- **The shapeshift key after a form has changed (fixed 2026-09-30).** The key reverted only if the
  choice `equals` what was worn. A block form that had been set down (turned), switched or powered no
  longer did, so the key "changed" into the chosen dust instead of back to the wearer. The user saw
  this as "I stay redstone, it only happens when locked in place". `ShapeshiftAbility.PUT_ON` now
  records the choice each form was put on from, and the key reverts if nothing new has been chosen
  since. The record is in memory only, trusted only while it's the same block as what is worn. Without
  it, a block is matched by block or by shared item.
- **Breaking a form** now goes back through `MorphManager.beginTransition(victim, NONE)`, rim and
  all, instead of `clear`. The 2001 break event still plays, and a second hit during the transition
  does nothing.
- **Solved: a form seen lifted on one client (2026-10-16, confirmed by the user).** A block form, and
  a player returning from an armour stand, stood raised on the *other* client only for a couple of
  seconds, hitbox and all. `Entity.calculateDimensions` doesn't move players in vanilla, but Pehkui hooks
  it and moves a box that gets wider, from the old box's middle. Every resize of ours now goes through
  `MorphManager.resize`, which puts the player back. The whole account is under *Testing notes*.
- **Collision, second version (2026-09-30).** The first version made block forms solid *entities*
  (`isCollidable`), so the world counted each as a full block everywhere it asks about entity
  collisions: `isSpaceEmpty`, `getCollisions`, and so the server's check of whether a move is allowed.
  A player on a stair form, in an open door form or over dust was standing inside a solid cube as far
  as that check knew, and got thrown back over and over (the user saw the client "glitching like
  crazy"). Cramming also shoved walkers out of forms. Now:
  - `EntityBlockMorphCollidableMixin` is **deleted**. Players are not collidable entities again.
  - `EntityMorphMixin` (on `World.getEntityCollisions` inside
    `Entity.adjustMovementForCollisions`) adds every block form in the way through
    `BlockFormShape.entityCollisions`, walking `world.getPlayers()` rather than searching entities.
    A snapped form gives its blocks' collision shapes, and a passable form (all parts empty
    collision) nothing. **A walking form gives the same shapes too (2026-10-03), placed and turned as
    its box** (`localCollisionOf`, cached per state; `solidBoxesOf`). It used to give its box, at least
    a block tall. People stood a block up on a campfire form, stepped over a fence form, and stood on
    top of a slab. Fence and wall collision reaches half a block above the box, so the early "is it
    near" checks use `reachOf` (the box stretched up 0.5). This is the only place forms are solid. The server's
    re-run of a player's move goes through it too, so both sides agree. The "flying" kick reads
    `groundCollision` from that same move, so standing on a form is fine.
  - `LivingEntityMorphMixin` also cancels `tickCramming` for block forms, so a form shoves
    nobody.
- **Aiming at a form** (`ProjectileUtilFormAimMixin`). The crosshair test (`ProjectileUtil.raycast`,
  the entity's `getBoundingBox()` there) uses `BlockFormShape.outlineBoxFor`: the bounds of the parts'
  outline shapes, placed and turned (nearest quarter while walking). A button is aimed at only where
  the button is. Its outline, clicks and breaking go with it, and the crosshair reaches the wall behind.
- **Camera clamp.** `cameraOffset` is clamped to ±0.2 across the ground. A wall button's middle is
  1/16 from the wall and the camera saw through it.
- **A form is as wide as its body is narrow (2026-10-03)** (`BlockFormShape.widthOf`, used by
  `MorphState.dimensions`). Every block form used to be a whole block wide to the checks that measure
  out from the wearer's middle instead of reading the box. One was the client's
  `ClientPlayerEntity.pushOutOfBlocks`, which probes a third of the width out from the middle. A button
  pressed flat against a wall has its middle an eighth of a block from the wall, so the probe found the
  wall and pushed the button off it every tick. That was the "button pushed away from the wall", and
  why it didn't hang there or climb. The other is suffocation (`isInsideWall`, 0.8 of the width round
  the eyes). Now the width is the narrower side of the body, so both stay inside it.
- **Walking placements: floor, or the wall you're against** (`BlockFormActions.keepUp`, every server
  tick). A walking lever, button, torch, sign or banner whose box touches a wall
  (`BlockFormClimbing.wallOf`) goes onto *that* wall (`BlockFormToggles.hangOn`: its wall placement
  facing out from the wall, if it can stand there). It's moved flush with `requestTeleport`, because
  a floor button touches the wall with its middle and a wall button's back is half a block further
  out (`hang`). While hung it isn't turned by the view (`stanceOf`), so it can't turn away from its
  wall. Off the wall, or on the ground, it takes the first non-wall placement that could stand there
  (`grounded`), so it never floats along on a wall that isn't there. **Under a ceiling** it hangs
  from it (`BlockFormToggles.hangUnder`: a lever or button's `CEILING` face, if it could stand
  there), once it has hung there for 4 ticks (`CEILING_TICKS`), longer than a jump spends against one.
  `grounded` skips ceiling placements too, so a lever that bumps its head stays a floor lever.
- **Inside a form, as inside its block (2026-10-03)** (`BlockFormShape`, `EntityMorphMixin` on
  `Entity.checkBlockCollision` HEAD, both sides as vanilla). Every entity whose box is in one of a
  form's block spaces (on the grid set down, about the wearer walking) gets that block's
  `onEntityCollision`, for vanilla's touch effects that only act on the entity: cobweb (stuck),
  sweet berry bush, lit campfire (standing on one counts, its top being low), cactus, wither rose,
  fire. Not plates, tripwires, portals, powder snow or honey, which act on the world at the block's
  position, where there is no block.
- **Hanging on the wall was refused every time (fixed 2026-10-03).** `hang` changed the form, then
  moved it flush. `MorphManager.switchBlock` asks whether the new form fits where the wearer
  *stands*, and a floor button's wearer stands where the wall button would be half inside the wall.
  The push-off had hidden this. It now moves first (`requestTeleport`, which sets the server's
  position at once), then changes, and moves back if the change is refused.
- **A placement chosen on a wall arrives on the floor** (`MorphManager.beginTransition`). A walking
  block target on the ground is `grounded` before the transition, as a set-down one is `settle`d.
  A wall button chosen while standing on the floor was drawn on the wall all through the transition
  (changes are refused while one runs) and only dropped to the floor after it.
- **A block has no hands (2026-10-16, user's request)** (`BlockMorphHandler`). As a block form you
  can't break or place anything, hit anyone, use an item, or work anything with a click (doors,
  levers, chests, other players or forms). Refused on both sides with `FAIL` on Fabric's attack-block,
  attack-entity, use-block, use-entity and use-item callbacks, registered in a phase ordered before
  the default one so no other click handler (riding a morph, opening a form) runs first. Breaking is
  refused on the server as well (`PlayerBlockBreakEvents.BEFORE`). Sneak, redstone, other people's
  hands and the inventory-key panel still work.
- **The first-person hand is the form's own (2026-10-16, user's request)** (`FirstPersonFormHand`).
  A block shows no hand. A mob shows its own arm or front paw, found on its model: a biped's arm; a
  part named `right_arm`/`right_front_leg` (or left) anywhere under a single-part model's root; failing
  those, the foremost leg on that side of an `AnimalModel`'s body parts by shape (below the body,
  taller than wide, model right = negative x, front = negative z; `AnimalModel.getBodyParts`, opened in the access widener).
  It's posed at rest, lined up so its box hangs where the player's arm box does, and drawn with the
  mob's texture. **Measured with its children (2026-10-17):** with Entity Model Features and Fresh
  Animations, a remodelled mob keeps its boxes in custom child parts under an emptied vanilla part. The
  first version read only the part's own boxes, so every mob Fresh Animations covers (zombie, wolf,
  and so on) showed nothing; only the armour stand, camel and Bewitchment's devils did. **Measured as
  drawn, and lined up at the fist (2026-10-17):** adding up children's pivots by hand still put
  remodelled limbs well off into the screen. `boundsOf` now walks the limb the way it is drawn (each
  part's own `rotate`, so its offset, turn and scale; hidden parts skipped), with the limb's own
  transform cleared. The limb's far end now goes where the player's fist is (12/16 below the
  shoulder), not its top at the shoulder, so a long arm (zombie, golem) doesn't reach off into the
  screen and a short leg isn't left far up by the shoulder. **Always vanilla's limb (2026-10-17,
  user's call):** some remodelled limbs still floated far off in the view, and the user asked for
  vanilla arm models only. EMF keeps the untouched vanilla model each remodelled one was built from
  (`EMFModelPartRoot.vanillaRoot`, with vanilla's part names). A limb found on a remodelled model is
  swapped for vanilla's part of the same name (the EMF part's `name` field), or failing that the
  named right/left arm or front leg, or the foremost leg, under `vanillaRoot` (`vanillaOf`). An
  animal's legs are compared as their vanilla twins (`twinOf`). All by reflection, so EMF isn't a
  dependency. The remodelled limb's visibility still decides whether there is a hand at all
  (setAngles poses that one), and the layers it is drawn in are the mob's own (see *The hand in the
  mob's own look*). A hidden limb stays hidden (an armour
  stand without arms showed arms), except an illager's, which hide while folded. A limb that throws
  while drawn alone (another mod's model) draws nothing. No limb means no hand (a slime, a shulker, a
  silverfish; *More hands* has the names searched now). Hooked where the arm is drawn
  (`PlayerEntityRendererMorphMixin`). During a
  transformation each end's pass (`MorphTransitionRenderer.drawArm`) draws that form's hand, so the
  arm dissolves along the rims into the paw, or into nothing. Held items aren't drawn in first person
  for a block or mob form (`HeldItemRendererMorphMixin`, now letting an empty hand through to the form's hand).
- **Folded arms in the middle (2026-10-17, user's request)** (`FirstPersonFormHand.drawFolded`). A
  villager's, wandering trader's or witch's hand is its `arms` part, one piece folded across the chest
  for both hands; drawn on the arm's side it looked like one odd arm. It is now drawn once, in the
  middle of the view: below centre (0.5 down, 0.8 ahead of the view before the arm's pose), leaned
  back 55° to be seen from above, at 0.65 size, about 42% of the screen wide, its top a fifth of the
  way up the screen. **Lowered the same day (user's call):** first placed with its top level with
  where the player's arm's top was, 28% up, which the user found a bit too far forward. It rises in
  on equip and jabs forward on a swing. `HeldItemRendererMorphMixin` records the view before vanilla poses the arm
  (`renderArmHoldingItem` HEAD, cleared at RETURN), and the arms are drawn from that, so the main hand
  does not matter. Simulated: in right-arm space they sit at y −0.06–0.50 (the arm's own 0–0.75), so
  the transition's rims sweep across them in step; the dev client's log showed the villager's layer
  clipped through a transformation. Illagers (pillager, vindicator, evoker, illusioner)
  have `right_arm` first in the list and keep drawing their real arm. If the pre-pose view was never
  seen (another mod replacing that method), it falls back to the one-side hand.
- **The hand in the mob's own look (2026-10-17, user's request)** (`FirstPersonFormHand.dryRun`,
  `ModelDrawnMixin`). The hand was drawn with the base texture only: a villager's hand had no
  profession sleeves, and a renderer that picks its model per mob had the wrong one. The form's proxy
  is now drawn once through its own renderer into a provider that keeps nothing
  (`DryProvider`/`DryConsumer`), while `ModelDrawnMixin` notes every model drawn and the layer, light
  and tint it went into. It sits at the HEAD of `render` on every vanilla entity model that draws itself
  (`SinglePartEntityModel`, `SinglePartEntityModelWithChildTransform`, `AnimalModel`,
  `CompositeEntityModel`, the two `Tintable*`, camel, llama, rabbit, turtle) and does nothing unless a
  dry run is on. On the models, not the parts, because EMF's parts never run vanilla's part drawing
  but its models are vanilla's classes. Then:
  - *The model is read after the draw* (`getModel()`), so whatever the renderer swapped in for this mob
    is the one used. VanillaBackport (in the RL pack, 1.1.7.10) does exactly that for its pig, cow and
    chicken variants: its renderer mixin sets `this.model` to the variant's model inside `render` and
    never sets it back, and picks the variant texture in `getTextureLocation`. Tropical fish swap their
    two shapes the same way.
  - *The limb is drawn in every layer that model went into*, with the tint and light it had:
    the base texture as the renderer picks it, a villager's or zombie villager's biome and profession
    clothing, a golem's cracks, emissive eyes (transparent on a limb), a tropical fish's colour. A
    tinted model is reached twice, once more through the base it extends, and the second, tinted call
    is kept. A pass whose light was the hand's is drawn in the hand's light at the time.
  - *Models laid over it* (a sheep's wool, a tropical fish's pattern, a drowned's or stray's outer
    layer, a saddle) are matched to the limb by shape (`overlaysOf`): the over-model's part built at
    the same pivot and turn (`getDefaultTransform`), with boxes the limb's own or grown by up to a pixel
    each way. That part is drawn posed and sized as the limb is, in that model's layers. Searched
    among vanilla's parts, as the limb is.
  - *Armour is left off*: any layer whose name or texture says `armor` (armour, trims, horse and wolf
    armour), as a player's first-person arm never shows it either.
  - *Kept a second* (`DRY_RUNS`, weak per proxy, redrawn every 20 ticks or when the renderer changes),
    so it isn't a whole extra mob draw every frame. The model instance is kept with it, since by the
    next frame the shared renderer has been swapped back for some other cow.
  - A renderer that throws on the dry run falls back to the base texture from `getTexture`, as before.
  VanillaBackport isn't in the dev or Test profile, so its variants are reasoned from its bytecode,
  not yet seen in game.
- **More hands, drawn straighter (2026-10-17, user's request)** (`FirstPersonFormHand`). Limbs are found
  by vanilla part names, best first: `right_arm`, `right_front_leg`, `right_fin`, `right_front_fin`,
  `front_legs`, `right_wing_base`, `right_wing`, `arms`, `right_leg`, `tentacle0`, `part0` (left: the
  same with `left_`, `tentacle2`, `part2`). So chickens and parrots show a wing, a bee its front legs,
  a blaze a rod, dolphins and fish a fin, squids and ghasts a tentacle, villagers and witches their
  folded arms, a snow golem its stick, a phantom or bat its wing. Names are searched under a
  single-part model's root, an animal's head and body parts, or any model's `ModelPart` fields
  (llama). A remodelled model searches vanilla's root as well. The foremost-leg-by-shape fallback is
  last. Top-level parts of a non-remodelled `AnimalModel` have no names, so a vanilla-only chicken
  falls back to a leg. Drawn as a hand:
  - *Turned along the arm* (`turnAlongArm`). Whichever way the limb reaches furthest from its pivot
    becomes +y (down the arm, roll or pitch a quarter, or roll half). Mostly-downward limbs (y at
    least 2/3 of the furthest) are left alone, so wings hang. Judged without flat child boxes, or a
    frog's webbed hand turned its arm sideways. This straightened the spider's leg (built lying along
    −x, angled only by animation) and turns a turtle's flipper, a dolphin's fin and a snow golem's
    stick.
  - *Placed:* 8/16 long or more, its far end at the fist (12); shorter, its top at the forearm (4).
    The frog's 3-pixel arm sat out at the fist, "too forward". Centred across on its own boxes.
  - *Never tiny:* scaled so its larger of length and width is at least 6/16, at most 2.5× (fins,
    allay and vex arms).
  - *Facing you:* the first-person arm is seen almost end-on from the shoulder (computed from
    `renderArmHoldingItem`'s turns: toward the camera is about (−0.57, −0.82, 0.07) in right-arm
    space), so a limb's front and back are edge-on. A limb clearly thinner front-to-back than across
    (bee legs, axolotl leg, flat fins, bat wing) is turned a quarter about the arm's long axis.
  Placement was checked offline before deploying: a throwaway tool calls each vanilla model class's
  static `getTexturedModelData` (no bootstrap needed; `EntityModels.getModels` needs registries) on
  the named Minecraft jar plus its libraries from the Gradle cache. It dumps every part's pivot, turn
  and boxes, and runs the same choice and placement maths over all 77 models.
- **Ejected, not transformed (2026-10-16, user's request)** (`MorphManager.eject`,
  `MorphTransition.ofEject`). Being forced out of a form — broken as a block, blown up as TNT — runs
  the transformation back over 5 ticks (`EJECT_TICKS`), with its two halves split as the normal one
  would be, instead of the usual one to three seconds. `beginTransition` takes `EJECTED` (-1) as the
  held time for it.
- **Shift works a set-down lever, button or plate (2026-10-03, user's call)** (`BlockFormActions.onSneak`).
  Where one is mounted now follows where it is, so sneak no longer cycles floor/wall/ceiling for
  these. It flicks the lever, presses the button (`byHand`), or steps on the plate
  (`STEPPED_ON`, which counts as one more entity in `sensed` for 20 ticks). Torches, signs and
  banners keep the placement switch.
- **A form's box is its block's body (2026-10-02).** `BlockFormShape.bodyOf`: the union of the parts'
  outline bounds across the ground, never thinner than 2 px, from the feet to the form's height,
  placed in block space like the drawing. `EntityMorphMixin` now gives every block form this
  box, not just wide ones (`boxFor` = `bodyOf(stance.shown)` turned by `stance.quarter`). A button
  form goes flush against a wall and a torch fits where a torch would. Snapping still checks the full
  cells (`boxAt`).
- **One stance for box, aim and drawing** (`BlockFormShape.stanceOf`). Set down: the worn state,
  square. Hung on a wall while walking: the worn state, square. Otherwise: unturned, its box turned
  by the quarter nearest the *view* yaw. **Drawing:** a one-block form turns smoothly with the head
  again (2026-10-03). Quarter steps were tried for a round so the drawing matched the square box, and
  the user preferred smooth turning with a box that can't be crooked. Wide forms ease round to each
  quarter (`BlockFormRenderer.TURNS`, 45% a tick), as their box can only turn that way. The enchanting
  book adds the drawn turn back so it still faces whoever is near while walking.
- **Standing on, sneaking on, and being inside forms.** `PlayerEntityMorphMixin`: sneak's ledge
  check (`World.isSpaceEmpty` in `adjustMovementForSneaking`) also counts forms, which it didn't since
  they stopped being solid entities. Sneaking on a form had refused every step; now it walks and leans
  to the edge. `LivingEntityMorphMixin` → `BlockFormShape.makeRoom` (on the moving side only;
  never moves a player server-side). A form that rose ≤0.75 into your feet carries you up, so you ride
  a form climbing a wall instead of falling through. Overlapping one any other way pushes you out
  sideways 0.1 a tick.
- **Power from and to walking forms** (`BlockFormAnchors.anchorOf`). A form that gives power, or
  that power does something to (`receives`: dust, lamp, torch, anything with `POWERED` that doesn't
  emit, TNT, dispenser and dropper), is anchored where its box's middle is even while walking
  (`Anchor.setDown` false). No joining and no portal frame, which stay set-down only. A redstone
  block, lever, button, plate or daylight detector form powers what it walks up against. **Walking
  receivers read power anywhere their box is (2026-10-03, user's request)** (`receivingAnywhere`):
  any block the box is in that `isReceivingRedstonePower`, or powered dust lying there. So a lamp
  lights sliding over powered dust, a door opens touching a powered block, and a powered rail lights.
  A walking dust form also takes the power of dust it lies on (`dustUnder`). Moving keeps the last
  reading (`stillReading` in `move`), so only a change in power acts. Nothing is switched back just
  for crossing a block boundary or leaving the grid.
- **Redstone parts that act (2026-10-03, user's request)** (`BlockFormRedstone`). On the rising edge
  of a receiving form's input (`powered`), set down or walking:
  - *TNT* lights: the primed sound, `PRIME_FUSE`, and the `ILLUSION_PRIMED` illusion. Clients draw it
    flashing and swelling as primed TNT (`BlockFormRenderer.drawPrimed`, through
    `TntMinecartEntityRenderer.renderFlashingBlock`). After 80 ticks it's a real
    `createExplosion(wearer, …, 4, TNT)`, which leaves its source (the wearer) out of the damage and
    knockback, and the wearer transitions out. **Now `createExplosion(null, …)` (2026-10-03, user's
    call): the wearer takes the blast too**, all of it, being at its middle (about 57 at the centre,
    lethal without armour). If it kills them, `MorphManager.clear` rather than a transition, so they
    don't respawn as TNT. Flint and steel or a fire charge lights it too
    (`itemUseOf` returns the worn state as a "does something" marker; `useItem` lights). So does
    anything burning shot into it. Stops if they stop being TNT first.
  - *Note block* plays its note: instrument from a head above or the block below, pitch and coloured
    note particle as vanilla. Right-click steps the note (`byHand`) and plays.
  - *Bell* rings: sound, game event, `ILLUSION_RUNG`. Right-click rings too. Clients keep a personal
    `BellBlockEntity` for bell forms (so the bell itself is drawn) and swing it on the illusion.
  - *Dispenser / dropper* fire from the carried contents (`BlockFormContents.carried`), through a
    `BlockPointer` of the form's own (`FormPointer`: the box's middle, its block, the worn state facing
    its set-down facing or, walking, the look direction). Vanilla's behaviour for each item
    (`DispenserBlock.getBehaviorForItem`, opened in the access widener). A dropper passes one into a container in front,
    else drops it. Empty: the fail click.
  - *Observer* (`watch`, every tick): pulses `POWERED` for 2 ticks when the block in front of its
    face changes, compared only while it hasn't moved or turned. Walking, its `FACING` follows the
    look, so the back (its output) is behind the wearer.
  - *Target* (`onHitBy`, from `ProjectileFormHitMixin` on `ProjectileEntity.onCollision`, since
    snowballs never reach `damage` on a player): `POWER` by how near the middle the shot came
    (vanilla's rule over the box), for 20 ticks after an arrow, 8 after anything else.
- **Sensing forms** (`BlockFormActions.sensed`). A pressure plate form is pressed by non-spectator
  entities standing on its box (`canAvoidTraps` excluded). Weighted plates count as vanilla does
  (`cataclysm.accesswidener`: 15 gold, 150 iron) with vanilla click sounds
  (`cataclysm.accesswidener`). A daylight detector form reads sky light, less ambient darkness, by the
  sky angle once a second, inverted or not, as `DaylightDetectorBlock` does.
- **Facing from the start of a transition.** `MorphManager.beginTransition` settles a block target's
  facing (`BlockFormToggles.settle`) when the wearer is set down, *before* the transition, so it
  arrives the right way round. The orient in `apply` is removed: it re-turned the form at the swap
  and snapped it round mid-transition. `BlockFormActions.change` refuses while a transition runs, so
  redstone, machines and water can't send a state over one.
- **Ceiling crawling (2026-10-03, user's request).** Up a wall to a ceiling, a form can go on
  across it: facing away from the wall, it crawls underneath, every way the keys say, at the climbing
  pace, with a 0.02 grip upward (`BlockFormClimbing.crawl`). It only takes to a ceiling it *climbed*
  onto (`CLINGING`: whoever clung to a wall or ceiling last tick, client side), so a jump in a low
  tunnel is still a jump. Facing the wall it came up, forward is still up that wall and back goes
  down it. Off the edge, or holding jump (`cataclysm.accesswidener`), it drops. Sneak there sets
  it down, rounded to the block (`snapToGrid`). The server zeroes fall distance on a ceiling too.
- **Wall climbing (2026-09-30).** `BlockFormClimbing` + `PlayerEntityMorphMixin` (`PlayerEntity.travel`
  HEAD, only where `isLogicalSideForUpdatingMovement`). The wall is a thin probe on each side of the box.
  It attaches when off the ground against a wall, or when walking into the wall you face. Forward is
  up, back is down, strafe runs along the wall. Steps are a flat 0.12 a tick with no momentum and no
  gravity, plus a 0.02 grip into the wall. The server zeroes `fallDistance` while a form touches a
  wall, since it counts falls separately. Being within 0.0625 of the wall also keeps the "flying"
  kick away.
- **Wide forms (2026-09-30).** Beds, coffins, sleeping bags and tents had half their body outside
  the box and went through walls. `EntityMorphMixin` (common, on `Entity.calculateBoundingBox`)
  gives a wide form's wearer the footprint, turned by `BlockFormShape.boxFor`: the baked facing when
  snapped, else the quarter nearest the *view* yaw. The view, because it's what the client sends,
  so every side lands on the same box; the body yaw is worked out per side and drifts.
  `PlayerEntityMorphMixin` re-sets the position each tick so turning on the spot turns the
  box. `MorphManager.fits` and `snapToGrid` check that box. One-block forms are left to vanilla.
  Known: turning a wide form into a wall is allowed. The box then overlaps the wall and you can back
  out of it, as vanilla allows.
- **Connections when snapped** (`BlockFormRenderer.connectedTo`). `Block.postProcessState` against
  the real neighbours, keeping *only* the sides/up booleans, `WallShape` sides and `StairShape`.
  Everything else it decides assumes a real block (it would reset a chosen dust shape, or turn a door
  half or unsupported wall torch to air). A connecting block with no facing stays square to the world
  rather than taking the quarter turn.
- **Anchoring: the world feels a set-down form** (`BlockFormAnchors`, server, 2026-09-30). A snapped,
  living, non-spectator block form is anchored at its block; walking off, changing form, dying or
  leaving un-anchors it and undoes everything:
  - *Real walls join it.* Each tick, each horizontal neighbour with a connecting side is asked
    `getStateForNeighborUpdate` as if the worn state stood there, and only its side/post properties
    are taken; written with `NOTIFY_LISTENERS | FORCE_STATE` so nothing else reacts. Un-anchored, the
    same question about what is really there. A wall that something else resets rejoins next tick.
  - *It gives off power.* `BlockStateFormPowerMixin` (on `AbstractBlockState.getWeak/StrongRedstonePower`,
    RETURN) adds an anchored emitter's power at its position: the worn block's own
    `Block.getWeak/StrongRedstonePower` (so a lever strongly powers its mount and a torch doesn't
    power its own block). A trapped chest gives its viewer count. Anchoring, un-anchoring and state
    changes call `updateNeighborsAlways` on the position and its six neighbours. The fast path is one
    empty-map check.
  - *Power reaches it.* Dust takes the strongest power beside it (one less through dust). Doors,
    trapdoors, gates and anything with `POWERED` that doesn't emit take `POWERED` (and `OPEN`) from
    `isReceivingRedstonePower` (a door also through its top half). A lamp lights. A redstone torch
    goes out while its mount is powered. All of these act on the *edge*, like vanilla: a powered door
    you close by hand stays shut. The first reading only acts on power being there. The form's own
    power is excluded while it reads (`reading`), or dust would feed itself through the block it lies
    on. Real dust counts dust by looking at the dust blocks beside it, not by asking for power, so
    `RedstoneWireFormPowerMixin` (on `RedstoneWireBlock.getReceivedRedstonePower`, RETURN) adds a
    dust form beside it at its power less one. Without it the line stopped at the form. A loop
    through a form decays 2 a tick once its source is cut (vanilla's own loops don't), so it goes dark
    within about 8 ticks.
  - *Walking off* (`settle`): dust goes to 0, and a lamp, door or torch whose last input was
    powered gets the falling edge. A door opened by hand stays open. It used to keep its power until
    the next time it was set down.
  - *A dust form joins up* (`BlockFormRenderer.wiredTo`, client). `postProcessState` is run from a
    **dot**, because vanilla keeps a dot a dot when nothing is there. That's the only way to tell
    "nothing to join" (the sneak shape stands) from "joined on all four sides".
  - *Real dust reaches back* (`rewire` / `shapedToward`). Beside a form that vanilla's
    `RedstoneWireBlock.connectsTo` accepts (dust, emitters such as levers, buttons, plates and
    torches, repeaters, observers), a real dust gets the shape vanilla would give it with a real
    block there. Its real connections come from vanilla's own `getRenderConnectionType`
    (`RedstoneWireRenderConnectionInvoker`), the form's side is `SIDE`, then vanilla's "one way means
    straight through" fill applies. The first version only added a side to the old shape, so a line's
    end beside a lever form kept its straight end as well: the stub the user saw sticking out.
    Otherwise, and on leaving, the dust gets vanilla's own `postProcessState` shape for what is really
    there. Only the four wire sides are written, with `NOTIFY_LISTENERS | FORCE_STATE`.
  - *Water stays where it is* (`BlockFormActions.keepUp`, user's rule 2026-10-02). Only a set-down
    form in water is waterlogged, and only a set-down form takes a water bucket (`itemUseOf(...,
    setDown)`). A walking form is dried, because the water doesn't come with it. Sea pickles are the
    exception: their water is their glow. A lit campfire under water goes out, set down or not. Sneak
    can't light a waterlogged campfire or candle.
  - *Portals and patterns* (`formAt`, a per-world index of every anchored form, read live from
    `MorphManager`). `NetherPortalFormFrameMixin` answers every `getBlockState` the portal's frame
    check makes (`getLowerCorner`, `getWidth(BlockPos, Direction)` by full signature since a no-arg
    `getWidth` exists too, `getPotentialHeight`, `isHorizontalFrameValid`), so obsidian forms count as
    frame. `CachedBlockPositionFormMixin` does the same for block patterns: the end portal ring, golem
    and wither shapes. On leaving, or turning into another block, neighbouring nether portal blocks
    are re-asked `getStateForNeighborUpdate` (`recheckPortals`) and break with `NOTIFY_ALL` if the
    frame is gone.
- **Using a form** (`BlockFormUse`, 2026-09-30). `UseEntityCallback`, both sides deciding with the
  same `canBeUsed` / `itemUseOf`:
  - *With an item* (`itemUseOf`, checked first): water bucket waterlogs (and puts out a campfire), an
    empty bucket takes the water back, flint and steel or a fire charge lights a campfire or candle,
    and an eye of ender goes into an end portal frame. After an eye, the ring is searched as vanilla's
    `EnderEyeItem` does and filled with `END_PORTAL`. Real eyes placed in real frames find forms in the
    ring too, via the pattern hook.
  - *By hand* (`BlockFormToggles.byHand`): wooden doors and trapdoors (`canOpenByHand`), gates, levers,
    buttons.
  - *Chest, trapped chest, barrel:* a 9×3 onto the **wearer's** inventory rows 9–35 (`Backpack` view).
  - *Ender chest:* the opener's own ender chest (its `activeBlockEntity` is nulled first, or a real
    ender chest they used last would animate).
  - *Anything whose block entity is a `LockableContainerBlockEntity`* (shulker boxes, furnaces,
    smokers, blast furnaces, brewing stands, dispensers, hoppers, modded crates): the wearer's carried
    one (`BlockFormContents`), through the block entity's own screen.
  - *Workstations:* `createScreenHandlerFactory` for non-block-entity blocks (crafting, stonecutter,
    loom, smithing, grindstone, cartography, anvils, modded ones built the same way), minus the
    fletching table, which inherits crafting's screen but never shows it. The enchanting table is
    built by hand and reads bookshelves around the wearer.
  - *Crafting table:* the wearer's **shared grid** (`BlockFormCrafting`). `FormCraftingScreenHandler`
    extends `CraftingScreenHandler` built with `ScreenHandlerContext.EMPTY` and swaps its grid slots
    and result slot for slots onto a `SharedGrid` that tells every listening handler when it changes.
    So vanilla's shift-click, recipe book and client screen all still work, and with no context
    nothing is dropped on close. Items stay in the grid. They go back to the wearer (`offerOrDrop`)
    when they stop being a crafting table, or leave.
  - *Staying open:* every container checks its block is still in the world, so the handlers opened
    here are recorded (`BlockFormUse.watched` wraps the factory and records each handler as it's
    made, keeping Fabric's extended opening data), and the server's `ScreenHandler.canUse` calls are
    answered for them. **There are two tick checks**: `ServerPlayerEntity.tick` *and*
    `PlayerEntity.tick` (server side). The first build answered only the first. So crafting tables,
    furnaces and shulker boxes flashed open and shut within a tick, while chests, whose own check
    passes anyway, stayed. Found by scanning every class in the jar for calls to `canUse`: the two
    ticks plus `onClickSlot`, `onButtonClick`, `onCraftRequest`, `onRenameItem`, `onSelectMerchantTrade`
    and `onUpdateBeacon` (the last two don't apply). Usable while the wearer is online, alive, in the
    same world, still that block, and within 8 blocks. A refusal is logged once per screen with its
    reason (`[BlockForm] Closing a screen on a form: ...`).
  - *The wearer's panel* (`BlockFormPanelScreenHandler`, `BlockFormPanelScreenHandler`, client `BlockFormPanelScreen`,
    `InventoryKeyFormPanelMixin`). As a crafting table or a furnace-family block, the inventory key
    sends C2S `cataclysm:form_panel` instead of opening the client-only inventory. The server opens an
    `ExtendedScreenHandlerType` screen: the survival inventory (armour, off hand, pockets, hotbar,
    player model; the 2x2 grid painted out) plus a panel on the left. For a crafting table it holds
    the shared grid and a result; for a furnace, the carried furnace's input, fuel and output, with
    flame and arrow from its `propertyDelegate` (`cataclysm.accesswidener`). Both are drawn
    from the vanilla crafting_table / furnace textures. `isClickOutsideBounds` counts the panel as
    inside. It opens in creative too, taking the creative inventory's place while worn.
  - *Iron Chests: Restocked* (RL only): `GenericChestBlockEntity` is a `LootableContainerBlockEntity`,
    so an iron chest form is carried storage at its own full size through its own screen. No code
    specific to it.
  - *More item uses:* a shovel puts out a lit campfire form (damaging the shovel). A water bucket
    on a form is **not** used up (user's call).
  - *Enchancement:* with it loaded and `ModConfig.overhaulEnchantingTable` on, an enchanting table
    form opens Enchancement's `EnchantingTableScreenHandler(syncId, inventory, context)`, made by
    reflection. Enchancement only swaps its screen in inside `EnchantingTableBlock.createScreenHandlerFactory`'s
    real-block-entity branch, which a form never reaches. Otherwise it's vanilla's.
  - *Looking inside:* viewers are counted each tick from open screens, not open/close calls, so no
    exit path can leave a lid up. First in, last out: chest / ender chest sound plus the
    `ILLUSION_LID_OPEN` illusion (the client keeps a per-wearer chest block entity and steps its lid,
    drawn by its renderer while not shut). A barrel switches `OPEN`.
- **Carried contents** (`BlockFormContents`). One detached block entity per wearer per block id,
  never in the world. Machines (furnace family, brewing stand) run their vanilla static `tick` every
  server tick *while worn*. Their `world.setBlockState` of their own block (lit, bottles) is caught
  by `DetachedMachineMixin` / `DetachedBrewingStandMixin` (`@WrapOperation`, `@Local(argsOnly)`) and
  applied to the worn state instead. A storage block entity is remade at the wearer's block on open
  if nobody is looking inside, so its sounds come from where they are. Saved to
  `cataclysm/block_form_contents.dat` on disconnect, every 30 s while any are live, and at stop.
  Nothing drops on death.
- **Lit like a placed block** (2026-09-30). World drawing goes through `BlockModelRenderer.render`
  with the world and a position into `RenderLayers.getMovingBlockLayer`, as falling blocks do: smooth
  lighting and corner shadows, vanilla face shading, biome tint, each part lit from its own block.
  It had been drawn as an entity, with entity lighting, and stood out from real blocks. The GUI
  (picker previews, and the inventory portrait via `MorphRenderScopes`) keeps the flat full-bright
  entity-layer draw. Vanilla beds and `ENTITYBLOCK_ANIMATED` blocks (chests, shulker boxes) now go
  to their renderer with the world set, a bed one half at a time. That is how those renderers read
  the facing. Without a world they always faced south.
  **This broke the transition for block forms** (they popped in whole, with no cut and no rim). The
  clipper (`FormClipProvider`) and the band (`MorphTransitionRenderer.BandProvider`) only took the
  entity vertex format, and block layers are `POSITION_COLOR_TEXTURE_LIGHT_NORMAL`. Both now go
  through `FormClipProvider.isClippable`, which takes both formats. That's safe because
  `BufferBuilder.setFormat` puts both on the same fast path for the fourteen-argument `vertex` and
  skips the overlay when the format lacks one (checked in the bytecode). With Iris shaders on, block
  layers may come in Iris's own terrain format and pass through uncut again.
- **Lighting a turned form** (`TurnedRenderView`, 2026-09-30). A model drawn a quarter turned still
  asked the world about its own north, so a face turned to open air read the light inside the solid
  block behind it and came out black ("darker side"). A walking form's model now draws through a
  `BlockRenderView` that turns every position, direction (for face shading) and light query about the
  form's block by the same quarter. Snapped forms are never turned, so they need none.
- **Beacon forms (2026-10-02).** A carried `BeaconBlockEntity` per wearer (`BlockFormContents`, a
  machine) runs vanilla's `BeaconBlockEntity.tick` at the wearer's block, **only while set down**. Set
  down on a real pyramid, it gets its level, gives its powers to players in range every 80 ticks, and
  plays its sounds. Right-click or the wearer's inventory key opens vanilla's beacon screen onto it
  (`openBeacon`, watched; `onUpdateBeacon` added to the screen checks). Client: a per-wearer beacon
  block entity ticked at the wearer's block draws the beam. Walking off swaps in a fresh one with no
  beam. **There was never a beam (fixed 2026-10-03)** (`BeaconFormBeamMixin`). A beacon builds its
  beam up from its own block, and the first block it reads is itself, a `Stainable` beacon, which
  starts the first segment. At a form's position it read air, found no beam, never got a level, and
  gave nothing. Where a beacon that isn't the world's own (`world.getBlockEntity(pos) != beacon`) reads
  its own position, it now reads its cached beacon state. Common: the server's powers and each
  client's drawn beam both go through it. The level is worked out every 80 ticks, so allow up to 4 s
  after setting down. Both sides tick from `ofFloored(x, y + 0.5, z)`. **The beam is drawn with the
  world, not with the form (2026-10-16)** (`BlockFormRenderer.drawBeams`, `WorldRenderEvents.AFTER_ENTITIES`,
  through vanilla's public `BeaconBlockEntityRenderer.renderBeam`). The client had worked the beam
  out all along: a 6 s "dark beacon" log never fired on either client. It was drawn as part of the
  form, which is only drawn while its box is in view, and never for its own wearer in first person.
  A placed beacon's beam draws whenever in range. `personalOf` now hands nothing for a beacon, so
  it isn't drawn twice.
- **The wearer's inventory key** (`BlockFormPanelScreenHandler.hasPanel`). It also opens the block's own screen as
  an enchanting table (Enchancement's when its overhaul is on, else vanilla's, reading the
  bookshelves around the wearer) and as a beacon. The crafting table and furnace keep their side
  panel.
- **The enchanting table's slots are shared (2026-10-03, user's request)** (`BlockFormEnchanting`).
  The user wanted it shared like the crafting grid. Each opener had their own slots, so the wearer
  saw an empty table while someone else enchanted. Whichever screen is made (vanilla's or
  Enchancement's), its one `Inventory` field and every slot pointing at it are swapped by reflection
  for the wearer's `SharedTable`. They're found by type, not name, which differs between the two
  screens and between mappings; `Slot.inventory` is final and set through reflection. The table tells
  every screen on it to `onContentChanged` when it changes (re-entry guarded), so each works its
  offers out again. `ScreenHandlerSharedTableMixin` cancels `dropInventory` for it, the one method
  both screens hand their slots back through. Items stay in the table and go back to the wearer when
  they stop being an enchanting table, or leave. Each opener still gets their own offers, from their
  own enchanting seed, as at a real table.
- **A wearer's own block entity** (`BlockFormRenderer.tickPersonal` / `personalOf`, client). Chest, ender
  chest and **shulker box** forms get a per-wearer block entity whose lid opens while someone looks
  inside. Shulker boxes now count as lidded server-side and broadcast `ILLUSION_LID_OPEN`; their
  sound is the block entity's own. The lid is stepped with vanilla's own tick, told only when "open"
  changes, and placed at `NOWHERE` (y -10000), so a shulker box opening has nothing to push. An
  **enchanting table** form's book runs vanilla's `EnchantingTableBlockEntity.tick` logic, copied
  with the wearer left out of the "nearest player within 3" search (vanilla's would always find the
  wearer). The book opens and turns toward whoever comes near.
- **Water in waterlogged forms** (`drawFluid`). The fluid's own sprite and biome colour from
  Fabric's `FluidRenderHandlerRegistry`, 8/9 full, on `RenderLayer.getTranslucentMovingBlock`. Sides
  against the same fluid in the world are culled when set down. Without it a waterlogged form looked
  dry, which is why waterlogging "only worked on the second click".
- **Ground shading around set-down solid forms** (`drawGroundShadow`). Vanilla's smooth-lighting
  sum is laid over each full-topped ground patch beside the form's full opaque foot-level parts. Each
  of the four block spaces over a corner that is solid blocks 80% of its share, and two solid on a
  diagonal count the third as solid. It's drawn as black at `1 - brightness` on `RenderLayer.getDebugQuads`,
  only with smooth lighting on. That's the soft darkening at the foot of every real block, which the
  user noticed was missing.
- **Outline** (`BlockFormRenderer.drawOutline`, `WorldRenderEvents.BEFORE_DEBUG_RENDER`). When the
  crosshair is on another player's block form, every part's outline shape is drawn as vanilla's block
  outline: black at 40%, lines layer, edge-direction normals, turned and placed as the form is.
- **Light and particles.** Particles: the block's own `randomDisplayTick` for every block-form player,
  at about vanilla's per-block rate (1 in 48 ticks), skipped for your own form in first person. A lit
  campfire also smokes every tick (0.11 chance, 2 to 3 puffs, signal fire honoured) through
  `CampfireBlock.spawnSmokeParticle`, because its smoke is its block entity's, not a display tick.
  Light: `compat/LambDynLightsBlockFormMixin` (`@Pseudo`, `require = 0`, intermediary name with
  remapping off) raises `LambDynLights.getLuminanceFrom` to the worn state's `getLuminance()`. The
  shipped handler takes `class_1297`, which was checked against the jar. LambDynamicLights 4.4.0 is
  in both profiles; its old `DynamicLightHandlers.registerDynamicLightHandler` no longer exists.
- **Blocks with no item of their own** (`FormCatalog.iconItem`) take the item of the same name: own
  namespace first, then vanilla's. This is for Supplementaries' gunpowder dust (`supplementaries:gunpowder`,
  `placeable_gunpowder` on in RL), which is placed with vanilla gunpowder and never linked to it,
  so it was missing from the menu. Not to be confused with Blast's `gunpowder_block`, which is a
  solid falling block; its lit state shares one model, so it gets no popup.
- **Order:** the creative search tab's (`ItemGroups.updateDisplayContext` with the player's features
  and op setting, then `getSearchTabStacks`). Anything creative doesn't list goes last,
  alphabetically. Mobs stay alphabetical.
- **The popup now holds `FormCatalog.Entry`s, not mob variants.** Mob variants are built as entries by
  `FormCatalog.variantsOf`, once per hovered cell. Block variants draw as 3D blocks
  (`BlockFormRenderer.renderInGui`), because an item icon can't tell a top slab from a bottom one. A
  row shows as chosen if any of its variants is. A starred variant resolves to itself on the
  favourites tab. No server change was needed: the full `BlockState` already travels as NBT.
