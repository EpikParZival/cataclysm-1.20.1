package parzival.cataclysm.character.damage;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

/**
 * Shared definition of what counts as "magic damage" for character abilities
 * (Valtr's immunity, Parzival's and Kjenta's reduction).
 *
 * <p>Vanilla has no {@code is_magic} damage-type tag in 1.20.1, so its two
 * magic types are checked explicitly. Modded magic damage is caught through
 * the conventional {@code c:is_magic} tag instead — mods register their own
 * damage types (e.g. Malum's staves all deal {@code malum:voodoo}, which is
 * neither vanilla type) and tag them into {@code c:is_magic}.</p>
 */
public final class MagicDamage {

    /** Conventional cross-mod magic damage tag ({@code c:is_magic}). */
    public static final TagKey<DamageType> IS_MAGIC = TagKey.of(
            RegistryKeys.DAMAGE_TYPE,
            new Identifier("c", "is_magic")
    );

    private MagicDamage() {}

    public static boolean isMagic(DamageSource source) {
        return source.isOf(DamageTypes.MAGIC)
                || source.isOf(DamageTypes.INDIRECT_MAGIC)
                || source.isIn(IS_MAGIC);
    }
}
