package parzival.cataclysm.mixin.character.build.power.morphing;

import net.minecraft.entity.passive.TropicalFishEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Sets a tropical fish's <b>whole</b> appearance, colours included.
 *
 * <p>The public {@code setVariant} takes a {@link TropicalFishEntity.Variety}, which is only the
 * <em>pattern</em> — kob, snooper, glitter. Base and pattern colour live alongside it in one packed
 * int, and nothing public writes that. So setting the variety alone leaves both colours at their
 * default white, which is why every tropical fish came out washed out: the pattern was right and
 * invisible against its own colours.</p>
 *
 * <p>The packed value comes from {@code TropicalFishEntity.Variant#getId()}, and vanilla's own
 * {@code COMMON_VARIANTS} is the list of the twenty-two that occur naturally — the ones with names
 * like "Clownfish" — so the menu offers real fish rather than the full 3,000-odd combinations.</p>
 */
@Mixin(TropicalFishEntity.class)
public interface TropicalFishVariantInvoker {

    @Invoker("setTropicalFishVariant")
    void cataclysm$setPackedVariant(int variant);
}
