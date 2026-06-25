package parzival.cataclysm.egghunt.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Random;

public final class BlastCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("cataclysm/egghunt/blast_compat");

    private static final String BLAST_MOD_ID = "blast";
    private static final Identifier CONFETTI_BOMB_ENTITY_ID = new Identifier(BLAST_MOD_ID, "confetti_bomb");
    private static final Identifier CONFETTI_BOMB_ITEM_ID = new Identifier(BLAST_MOD_ID, "confetti_bomb");

    private static final int MIN_FUSE_TICKS = 12;
    private static final int MAX_EXTRA_FUSE_TICKS = 18;

    private static boolean warnedMissingRegistry = false;

    private BlastCompat() {
    }

    public static boolean isBlastLoaded() {
        return FabricLoader.getInstance().isModLoaded(BLAST_MOD_ID);
    }

    public static boolean spawnConfettiBombNear(ServerPlayerEntity player, Random random) {
        if (!isBlastLoaded()) {
            return false;
        }

        ServerWorld world = player.getServerWorld();
        Optional<EntityType<?>> optionalEntityType = Registries.ENTITY_TYPE.getOrEmpty(CONFETTI_BOMB_ENTITY_ID);
        Optional<Item> optionalItem = Registries.ITEM.getOrEmpty(CONFETTI_BOMB_ITEM_ID);

        if (optionalEntityType.isEmpty() || optionalItem.isEmpty()) {
            if (!warnedMissingRegistry) {
                warnedMissingRegistry = true;
                LOGGER.warn("BLAST is loaded, but {} or {} could not be found. Falling back to vanilla confetti.", CONFETTI_BOMB_ENTITY_ID, CONFETTI_BOMB_ITEM_ID);
            }
            return false;
        }

        Entity entity = optionalEntityType.get().create(world);
        if (entity == null) {
            return false;
        }

        double angle = random.nextDouble() * Math.PI * 2.0D;
        double radius = 1.0D + random.nextDouble() * 4.0D;
        double x = player.getX() + Math.cos(angle) * radius;
        double y = player.getY() + 0.8D + random.nextDouble() * 2.0D;
        double z = player.getZ() + Math.sin(angle) * radius;

        entity.refreshPositionAndAngles(x, y, z, random.nextFloat() * 360.0F, 0.0F);
        entity.setVelocity(
                (random.nextDouble() - 0.5D) * 0.45D,
                0.25D + random.nextDouble() * 0.55D,
                (random.nextDouble() - 0.5D) * 0.45D
        );

        if (entity instanceof ProjectileEntity projectile) {
            projectile.setOwner(player);
        }

        if (entity instanceof ThrownItemEntity thrownItem) {
            thrownItem.setItem(new ItemStack(optionalItem.get()));
        }

        setFuseIfPresent(entity, MIN_FUSE_TICKS + random.nextInt(MAX_EXTRA_FUSE_TICKS + 1));
        return world.spawnEntity(entity);
    }

    private static void setFuseIfPresent(Entity entity, int fuseTicks) {
        try {
            Method setFuse = entity.getClass().getMethod("setFuse", int.class);
            setFuse.invoke(entity, fuseTicks);
        } catch (ReflectiveOperationException ignored) {
            // Older/newer BLAST builds may rename or remove this method. The default fuse still works.
        }
    }
}
