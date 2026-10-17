package parzival.cataclysm.devrun.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Lets Pehkui start in a dev run, and with it Bewitchment.
 *
 * <p>Pehkui 3.8.3 finds {@code MobEntity#getHoldingEntity} by its intermediary name, {@code method_5933},
 * but asks the loader to map it with {@code mapFieldName} rather than {@code mapMethodName}. In a real
 * install nothing is mapped and the name comes back right by accident. In a dev run the loader knows no
 * <i>field</i> by that name, returns it unmapped, and a named {@code MobEntity} has no such method. That
 * throws away Pehkui's whole reflection table, including its 1.20.1 way of building an {@code Identifier},
 * so the first {@code Pehkui.id(..)} falls through to 1.21's {@code Identifier.of} and dies with
 * {@code NoSuchMethodError: Identifier.method_60655} — in Bewitchment's init, where its scale types are
 * made.</p>
 *
 * <p>A method by the name Pehkui looks for, doing what the real one does, makes the lookup succeed.</p>
 */
@Mixin(MobEntity.class)
public abstract class MobEntityPehkuiMixin {

    public Entity method_5933() {
        return ((MobEntity) (Object) this).getHoldingEntity();
    }
}
