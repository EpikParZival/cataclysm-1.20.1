package parzival.cataclysm.mixin.fix;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Brings Farmer's Delight rice panicles up to the growth rate of the rice stem beneath them.
 *
 * <h2>Why rice crawls</h2>
 * <p>Rice is two blocks: {@code RiceBlock} at the bottom, {@code RicePaniclesBlock} on top once the
 * stem is fully grown. Only the bottom half got tuned.</p>
 *
 * <p>{@code RiceBlock} overrides {@code randomTick} with a flat, hardcoded chance:</p>
 * <pre>{@code
 * float chance = 10.0F;
 * if (random.nextInt((int)(25.0F / chance) + 1) == 0) { ... }   // (int)(25/10)+1 = 3  →  1 in 3
 * }</pre>
 *
 * <p>{@code RicePaniclesBlock} overrides no such thing, so it inherits {@link CropBlock}'s:</p>
 * <pre>{@code
 * float moisture = getAvailableMoisture(this, world, pos);
 * if (random.nextInt((int)(25.0F / moisture) + 1) == 0) { ... }
 * }</pre>
 *
 * <p>and that is where it falls apart. {@code getAvailableMoisture} scans the 3×3 at
 * {@code pos.down()} looking for farmland — but rice is planted <em>in water</em>
 * ({@code RiceBlock#canPlaceAt} demands a full water source), and the block under a panicle is the
 * rice stem, not soil. No farmland is ever found, so moisture stays at its 1.0 floor. Worse, in an
 * actual paddy the neighbouring panicles trip {@code getAvailableMoisture}'s same-crop-adjacency
 * penalty and it halves to 0.5.</p>
 *
 * <table>
 *   <tr><th>Block</th><th>Divisor</th><th>Chance per random tick</th></tr>
 *   <tr><td>Rice stem</td><td>{@code (int)(25/10)+1 = 3}</td><td>1 in 3</td></tr>
 *   <tr><td>Panicles, isolated</td><td>{@code (int)(25/1.0)+1 = 26}</td><td>1 in 26</td></tr>
 *   <tr><td>Panicles, in a paddy</td><td>{@code (int)(25/0.5)+1 = 51}</td><td>1 in 51</td></tr>
 * </table>
 *
 * <p>So the top half is 8.7×–17× slower than the bottom, which is exactly how it reads in game: the
 * stem shoots up and then the panicles sit there. Farmer's Delight clearly knew moisture was
 * meaningless for a water crop — that's why the stem got a hardcoded constant — and simply never
 * applied the same treatment to the half that needed it more.</p>
 *
 * <h2>The fix</h2>
 * <p>Give the panicles the stem's own constant. This is not an arbitrary buff: at
 * {@value #GROWTH_CHANCE} both halves roll 1 in 3, so a full rice plant costs 3 stem stages + 3
 * panicle stages ≈ 7 successful rolls — the same number of random ticks as wheat's 7 stages on
 * hydrated farmland, which also divides to 3. Rice ends up on par with a normal crop rather than
 * roughly an order of magnitude behind it.</p>
 *
 * <p>To tune it, {@link #GROWTH_CHANCE} is the only knob, and it reads the same way FD's does:
 * chance is {@code 1 / ((int)(25 / GROWTH_CHANCE) + 1)}. 10.0F → 1 in 3 (wheat parity); 5.0F → 1 in
 * 6; 2.5F → 1 in 11; the vanilla-inherited behaviour was effectively 1.0F–0.5F.</p>
 *
 * <h2>Why this targets CropBlock</h2>
 * <p>{@code RicePaniclesBlock} doesn't declare {@code randomTick}, so there is nothing to inject
 * into on the class itself — the method only exists on {@link CropBlock}. The block is identified by
 * registry id rather than by type because Farmer's Delight isn't on the compile classpath, and the
 * result is cached on the block instance: blocks are singletons, so the lookup happens once per
 * block and every later random tick costs one null check. Every other crop returns immediately and
 * keeps vanilla behaviour untouched.</p>
 */
@Mixin(CropBlock.class)
public abstract class RicePanicleGrowthMixin {

    /**
     * Farmer's Delight's own {@code RiceBlock} growth constant, reused verbatim for the panicles.
     * Higher grows faster; see the class doc for the resulting odds.
     */
    @Unique
    private static final float GROWTH_CHANCE = 10.0F;

    @Unique
    private static final Identifier CATACLYSM$RICE_PANICLES =
            new Identifier("farmersdelight", "rice_panicles");

    /** Null until first resolved. Blocks are singletons, so this settles after one random tick. */
    @Unique
    private Boolean cataclysm$isRicePanicles;

    @Shadow
    public abstract int getAge(BlockState state);

    @Shadow
    public abstract int getMaxAge();

    @Shadow
    public abstract BlockState withAge(int age);

    @Unique
    private boolean cataclysm$isRicePanicles() {
        if (this.cataclysm$isRicePanicles == null) {
            Identifier id = Registries.BLOCK.getId((Block) (Object) this);
            this.cataclysm$isRicePanicles = CATACLYSM$RICE_PANICLES.equals(id);
        }

        return this.cataclysm$isRicePanicles;
    }

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void cataclysm$growRicePaniclesLikeTheStem(BlockState state, ServerWorld world, BlockPos pos,
                                                       Random random, CallbackInfo ci) {
        if (!cataclysm$isRicePanicles()) {
            return;
        }

        // Take the whole tick over — the inherited moisture roll is what we're replacing.
        ci.cancel();

        if (world.getBaseLightLevel(pos, 0) < 9) {
            return;
        }

        int age = getAge(state);
        if (age >= getMaxAge()) {
            return;
        }

        if (random.nextInt((int) (25.0F / GROWTH_CHANCE) + 1) == 0) {
            world.setBlockState(pos, withAge(age + 1), Block.NOTIFY_LISTENERS);
        }
    }
}
