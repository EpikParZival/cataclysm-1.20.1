package parzival.cataclysm.character.build.power.morphing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * What a player is currently morphed into. Immutable.
 *
 * <p>One of three payloads depending on {@link Kind}: an {@link EntityType}, a
 * {@link GameProfile} (the vanilla skin cache resolves a texture from it), or a
 * {@link BlockState}.</p>
 */
public final class MorphState {

    public enum Kind { NONE, ENTITY, PLAYER, BLOCK }

    public static final MorphState NONE = new MorphState(Kind.NONE, null, null, null);

    /** Below this in either axis a form has no body worth standing in; see {@link #usable}. */
    private static final float MIN_USABLE_SIZE = 0.1F;

    private final Kind kind;
    private final EntityType<?> entityType;
    private final GameProfile profile;
    private final BlockState blockState;

    /**
     * Which variant of {@link #entityType} this is — a sheep's colour, a cat's breed — or null for
     * the mob's default look. See {@code MorphVariants} for why this is a name and not an index.
     */
    private final String variant;

    private MorphState(Kind kind, EntityType<?> entityType, GameProfile profile, BlockState blockState) {
        this(kind, entityType, profile, blockState, null);
    }

    private MorphState(Kind kind, EntityType<?> entityType, GameProfile profile, BlockState blockState,
                       String variant) {
        this.kind = kind;
        this.entityType = entityType;
        this.profile = profile;
        this.blockState = blockState;
        this.variant = variant;
    }

    public static MorphState ofEntity(EntityType<?> type) {
        return new MorphState(Kind.ENTITY, type, null, null, null);
    }

    /** The same mob in a particular variant; {@code variant} is a {@code MorphVariants.Variant} key. */
    public static MorphState ofEntity(EntityType<?> type, String variant) {
        return new MorphState(Kind.ENTITY, type, null, null, variant);
    }

    public static MorphState ofPlayer(GameProfile profile) {
        return new MorphState(Kind.PLAYER, null, profile, null);
    }

    public static MorphState ofBlock(BlockState state) {
        return new MorphState(Kind.BLOCK, null, null, state);
    }

    public Kind kind() { return kind; }
    public boolean isActive() { return kind != Kind.NONE; }
    public EntityType<?> entityType() { return entityType; }
    public GameProfile profile() { return profile; }
    public BlockState blockState() { return blockState; }

    /** The variant key, or null for the form's default look. */
    public String variant() { return variant; }

    // -------------------------------------------------------------------------
    // Physical form — used by PlayerEntityMorphMixin on BOTH sides
    // -------------------------------------------------------------------------

    /**
     * The bounding box this form should have, or {@code null} to keep the player's own.
     *
     * <p>A player morph deliberately returns null rather than the player dimensions: they
     * are already identical, and returning null lets vanilla keep its pose-specific boxes
     * (sneaking, swimming, elytra) instead of pinning one fixed size.</p>
     */
    public EntityDimensions dimensions() {
        return switch (kind) {
            case ENTITY -> usable(entityType.getDimensions());
            // As tall as it is drawn (a door or a tall flower is two), and as wide as its body is narrow.
            case BLOCK -> EntityDimensions.fixed(parzival.cataclysm.character.build.power.morphing.block.BlockFormShape.widthOf(blockState),
                    parzival.cataclysm.character.build.power.morphing.block.BlockFormShape.heightOf(blockState));
            case PLAYER, NONE -> null;
        };
    }

    /**
     * Rejects a form's own size when it is too small to stand a camera in, falling back to the
     * player's box and eye height.
     *
     * <p>Some entity types measure zero by zero — a lightning bolt is the one anybody actually wants
     * to wear — and adopting that literally puts the eye at foot level, which reads as being buried
     * to the waist in the ground. Keeping the player's real body under a degenerate costume is the
     * fix, and it costs nothing for every form with a sensible size.</p>
     */
    private static EntityDimensions usable(EntityDimensions dimensions) {
        return dimensions.width < MIN_USABLE_SIZE || dimensions.height < MIN_USABLE_SIZE
                ? null
                : dimensions;
    }

    // -------------------------------------------------------------------------
    // Serialisation
    // -------------------------------------------------------------------------

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putString("Kind", kind.name());

        switch (kind) {
            case ENTITY -> {
                nbt.putString("Entity", Registries.ENTITY_TYPE.getId(entityType).toString());
                if (variant != null) {
                    nbt.putString("Variant", variant);
                }
            }
            case PLAYER -> {
                nbt.putString("Name", profile.getName() == null ? "" : profile.getName());
                nbt.putUuid("Id", profile.getId());
            }
            case BLOCK -> nbt.put("Block", NbtHelper.fromBlockState(blockState));
            case NONE -> { }
        }

        return nbt;
    }

    public static MorphState fromNbt(NbtCompound nbt) {
        Kind kind;
        try {
            kind = Kind.valueOf(nbt.getString("Kind"));
        } catch (IllegalArgumentException malformed) {
            return NONE;
        }

        return switch (kind) {
            case ENTITY -> {
                EntityType<?> type = Registries.ENTITY_TYPE.get(new Identifier(nbt.getString("Entity")));
                yield type == null
                        ? NONE
                        : ofEntity(type, nbt.contains("Variant") ? nbt.getString("Variant") : null);
            }
            case PLAYER -> ofPlayer(new GameProfile(nbt.getUuid("Id"), nbt.getString("Name")));
            case BLOCK -> ofBlock(NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), nbt.getCompound("Block")));
            case NONE -> NONE;
        };
    }

    public void write(PacketByteBuf buf) {
        buf.writeEnumConstant(kind);

        switch (kind) {
            case ENTITY -> {
                buf.writeIdentifier(Registries.ENTITY_TYPE.getId(entityType));
                // Nullable rather than an empty string: "no variant" and "a variant named nothing"
                // must stay distinguishable, since the key is looked up by exact match.
                buf.writeNullable(variant, (out, value) -> out.writeString(value));
            }
            case PLAYER -> {
                buf.writeUuid(profile.getId());
                buf.writeString(profile.getName() == null ? "" : profile.getName());
            }
            // By name, not by the raw state id: a form sent in the join event can reach a client before
            // Fabric has told it the server's block numbering. See MorphLoadout.writeStack.
            case BLOCK -> buf.writeNbt(NbtHelper.fromBlockState(blockState));
            case NONE -> { }
        }
    }

    public static MorphState read(PacketByteBuf buf) {
        Kind kind = buf.readEnumConstant(Kind.class);

        return switch (kind) {
            case ENTITY -> {
                EntityType<?> type = Registries.ENTITY_TYPE.get(buf.readIdentifier());
                String variant = buf.readNullable(PacketByteBuf::readString);
                yield type == null ? NONE : ofEntity(type, variant);
            }
            case PLAYER -> {
                UUID id = buf.readUuid();
                yield ofPlayer(new GameProfile(id, buf.readString()));
            }
            case BLOCK -> {
                NbtCompound block = buf.readNbt();
                yield block == null ? NONE : ofBlock(NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), block));
            }
            case NONE -> NONE;
        };
    }

    // -------------------------------------------------------------------------
    // Identity
    // -------------------------------------------------------------------------

    /**
     * Value equality, so a form that arrives twice over the wire compares equal to the one already
     * held. {@code ClientMorphs} relies on this to decide whether a cached proxy entity is still the
     * right one — with identity equality it happens to work today only because the receiver caches
     * the very object it decoded, which is a trap waiting for the first caller that rebuilds a state.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MorphState that) || kind != that.kind) return false;

        return switch (kind) {
            case ENTITY -> entityType == that.entityType && java.util.Objects.equals(variant, that.variant);
            case PLAYER -> profile.equals(that.profile);
            case BLOCK -> blockState == that.blockState;
            case NONE -> true;
        };
    }

    @Override
    public int hashCode() {
        return switch (kind) {
            case ENTITY -> 31 * (31 * kind.hashCode() + entityType.hashCode())
                    + (variant == null ? 0 : variant.hashCode());
            case PLAYER -> 31 * kind.hashCode() + profile.hashCode();
            case BLOCK -> 31 * kind.hashCode() + blockState.hashCode();
            case NONE -> kind.hashCode();
        };
    }

    /**
     * A human-readable name for this form, translated client-side.
     *
     * <p>Distinct from {@link #toString()}, which is deliberately id-shaped for logs and command
     * feedback. This is what a player reads in the picker and in action-bar messages, so it goes
     * through the same translation keys vanilla uses for spawn eggs and block names — a modded mob
     * therefore names itself correctly with nothing added here.</p>
     */
    public Text displayName() {
        return switch (kind) {
            case ENTITY -> entityType.getName();
            case BLOCK -> blockState.getBlock().getName();
            case PLAYER -> Text.literal(profile.getName() == null ? "?" : profile.getName());
            case NONE -> Text.translatable("morph.cataclysm.form.none");
        };
    }

    @Override
    public String toString() {
        return switch (kind) {
            case ENTITY -> "entity " + Registries.ENTITY_TYPE.getId(entityType)
                    + (variant == null ? "" : " (" + variant + ")");
            case PLAYER -> "player " + profile.getName();
            case BLOCK -> "block " + Registries.BLOCK.getId(blockState.getBlock());
            case NONE -> "none";
        };
    }
}
