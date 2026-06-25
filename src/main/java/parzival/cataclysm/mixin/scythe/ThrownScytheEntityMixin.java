package parzival.cataclysm.mixin.scythe;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.PinnedScytheAccess;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.ScythePinnedPlayerPersistence;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

@SuppressWarnings({
        "UnresolvedMixinReference",
        "InvalidInjectorMethodSignature",
        "MixinAnnotationTarget",
        "ConstantValue",
        "unchecked"
})
@Mixin(value = ThrownScytheEntity.class, remap = false)
public abstract class ThrownScytheEntityMixin implements PinnedScytheAccess {
    @Shadow @Final private static TrackedData<Boolean> PINNED;
    @Shadow @Final private static TrackedData<Integer> PINNED_ENTITY_ID;
    @Shadow @Final private static TrackedData<Integer> RENDER_STATE;
    @Shadow @Final private static int RENDER_STATE_PINNED;

    @Shadow @Final private List<LivingEntity> pinnedEntities;
    @Shadow @Final private List<UUID> pinnedEntityUuids;
    @Shadow @Final private Map<UUID, Integer> pinnedEscapeJumps;

    @Shadow private boolean recalling;
    @Shadow private int returnHotbarSlot;
    @Shadow private int pendingPinnedResolveTicks;
    @Shadow private double scytheLoosenDistance;
    @Shadow private int breakFreeJitterTicksRemaining;
    @Shadow private Vec3d pinnedEntityPosition;
    @Shadow private int recallRenderTicks;
    @Shadow private BlockPos stuckPos;
    @Shadow private int pinnedWallHeight;

    @Shadow public abstract boolean hasPinnedEntities();

    @Shadow public abstract Direction getStuckFace();

    @Dynamic
    @Invoker(value = "holdPinnedEntity", remap = false)
    protected abstract void cataclysm$invokeHoldPinnedEntity(LivingEntity pinned);

    @Dynamic
    @Invoker(value = "updatePinnedScythePositionFromConfig", remap = false)
    protected abstract void cataclysm$invokeUpdatePinnedScythePositionFromConfig();

    @Dynamic
    @Invoker(value = "freezeInPlace", remap = false)
    protected abstract void cataclysm$invokeFreezeInPlace();

    @Unique
    private final Map<UUID, Integer> cataclysm$escapeInputCooldowns = new java.util.HashMap<>();

    @Unique
    private final Map<UUID, Integer> cataclysm$pendingEscapeFeedbackJumps = new java.util.HashMap<>();

    @Override
    public void cataclysm$restorePinnedPlayer(ServerPlayerEntity player, Vec3d position) {
        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (player == null || scythe.getWorld().isClient || scythe.isRemoved()) return;

        UUID uuid = player.getUuid();
        if (!pinnedEntities.contains(player)) {
            pinnedEntities.add(player);
        }
        if (!pinnedEntityUuids.contains(uuid)) {
            pinnedEntityUuids.add(uuid);
        }

        pinnedEscapeJumps.putIfAbsent(uuid, 0);
        pinnedEntityPosition = position == null ? player.getPos() : position;
        pendingPinnedResolveTicks = 0;
        breakFreeJitterTicksRemaining = 0;

        DataTracker tracker = scythe.getDataTracker();
        tracker.set(PINNED, true);
        tracker.set(PINNED_ENTITY_ID, player.getId());
        tracker.set(RENDER_STATE, RENDER_STATE_PINNED);

        ScythePinning.registerPinned(player, scythe, pinnedEntityPosition);
        cataclysm$invokeHoldPinnedEntity(player);
        cataclysm$invokeUpdatePinnedScythePositionFromConfig();
        cataclysm$invokeFreezeInPlace();
    }

    @Override
    public boolean cataclysm$isProtectingPinnedBlock(BlockPos pos) {
        if (pos == null || stuckPos == null || !hasPinnedEntities()) {
            return false;
        }

        int height = Math.max(1, pinnedWallHeight);
        for (int y = 0; y < height; y++) {
            if (stuckPos.up(y).equals(pos)) {
                return true;
            }
        }
        return false;
    }

    @Dynamic
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void cataclysm$returnDisabledScytheWithoutDuplicating(CallbackInfo ci) {
        if (!recalling) return;

        ThrownScytheEntity self = (ThrownScytheEntity) (Object) this;
        if (self.getWorld().isClient) return;

        Entity ownerEntity = self.getOwner();
        if (!(ownerEntity instanceof PlayerEntity owner)) return;

        double distance = owner.getEyePos().subtract(self.getPos()).length();
        if (distance >= 1.5D) return;

        ItemStack returningStack = self.getStack().copy();
        if (returningStack.isEmpty()) return;

        if (ScytheBackSlotHelper.isThrownDisabledStack(returningStack)) {
            boolean restoredOriginal = ScytheBackSlotHelper.returnToOriginalThrownSlot(owner, returningStack, returnHotbarSlot);
            if (!restoredOriginal) {
                ScytheBackSlotHelper.clearThrownMarker(returningStack);
                if (!owner.getInventory().insertStack(returningStack)) {
                    owner.dropItem(returningStack, false);
                }
            }

            self.getWorld().playSound(
                    null,
                    owner.getX(),
                    owner.getY(),
                    owner.getZ(),
                    SoundEvents.ENTITY_ITEM_PICKUP,
                    SoundCategory.PLAYERS,
                    0.2F,
                    2.0F
            );

            self.discard();
            ci.cancel();
        }
    }

    @Dynamic
    @Inject(method = "removeDeadPinnedEntities", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void cataclysm$removeDeadButRememberLoggedOutPinnedPlayers(CallbackInfo ci) {
        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (scythe.getWorld().isClient) return;

        boolean changed = false;
        for (LivingEntity entity : new ArrayList<>(pinnedEntities)) {
            if (entity == null) continue;

            UUID uuid = entity.getUuid();
            boolean loggedOutPinnedPlayer = entity instanceof ServerPlayerEntity && entity.isRemoved() && entity.getHealth() > 0.0F;

            if (loggedOutPinnedPlayer) {
                ScythePinnedPlayerPersistence.rememberOfflinePin(entity, scythe, pinnedEntityPosition);
                pinnedEntities.remove(entity);
                pinnedEscapeJumps.remove(uuid);
                if (!pinnedEntityUuids.contains(uuid)) {
                    pinnedEntityUuids.add(uuid);
                }
                changed = true;
                continue;
            }

            if (entity.isRemoved() || !entity.isAlive()) {
                ScythePinning.unregisterPinned(entity, scythe);
                entity.setVelocity(Vec3d.ZERO);
                entity.fallDistance = 0.0F;
                entity.setNoGravity(false);
                entity.noClip = false;
                pinnedEntities.remove(entity);
                pinnedEscapeJumps.remove(uuid);
                pinnedEntityUuids.remove(uuid);
                changed = true;
            }
        }

        if (!changed) return;

        if (pinnedEntities.isEmpty() && !pinnedEntityUuids.isEmpty()) {
            pendingPinnedResolveTicks = Math.max(pendingPinnedResolveTicks, 40);
            DataTracker tracker = scythe.getDataTracker();
            tracker.set(PINNED, true);
            tracker.set(PINNED_ENTITY_ID, -1);
            tracker.set(RENDER_STATE, RENDER_STATE_PINNED);
            cataclysm$invokeUpdatePinnedScythePositionFromConfig();
            cataclysm$invokeFreezeInPlace();
        }

        ci.cancel();
    }

    @Dynamic
    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/List;removeIf(Ljava/util/function/Predicate;)Z",
                    remap = false
            ),
            require = 0,
            remap = false
    )
    private boolean cataclysm$keepOfflinePinnedUuidsUntilResolved(List<UUID> uuidList, Predicate<? super UUID> filter) {
        if (hasPinnedEntities()) {
            return false;
        }
        return uuidList.removeIf(filter);
    }

    @Dynamic
    @Inject(method = "startRecall", at = @At("HEAD"), require = 0, remap = false)
    private void cataclysm$releaseOfflinePinnedPlayersWhenRecalled(CallbackInfo ci) {
        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;

        if (!recalling && !scythe.getWorld().isClient) {
            Entity ownerEntity = scythe.getOwner();
            double x = ownerEntity == null ? scythe.getX() : ownerEntity.getX();
            double y = ownerEntity == null ? scythe.getY() : ownerEntity.getY();
            double z = ownerEntity == null ? scythe.getZ() : ownerEntity.getZ();

            scythe.getWorld().playSound(
                    null,
                    x,
                    y,
                    z,
                    SoundEvents.ITEM_TRIDENT_RETURN,
                    SoundCategory.PLAYERS,
                    1.0F,
                    1.0F
            );
        }

        ScythePinnedPlayerPersistence.releaseOfflinePinsForScythe(scythe);
    }

    @Dynamic
    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/World;playSound(Lnet/minecraft/entity/player/PlayerEntity;DDDLnet/minecraft/sound/SoundEvent;Lnet/minecraft/sound/SoundCategory;FF)V",
                    remap = true
            ),
            require = 0,
            remap = false
    )
    private void cataclysm$replaceRecallSoundOnInventoryRestore(
            World world,
            PlayerEntity except,
            double x,
            double y,
            double z,
            SoundEvent sound,
            SoundCategory category,
            float volume,
            float pitch
    ) {
        if (sound == SoundEvents.ITEM_TRIDENT_RETURN && recalling) {
            world.playSound(except, x, y, z, SoundEvents.ENTITY_ITEM_PICKUP, category, 0.2F, 2.0F);
            return;
        }

        world.playSound(except, x, y, z, sound, category, volume, pitch);
    }

    @Dynamic
    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/math/Vec3d;multiply(D)Lnet/minecraft/util/math/Vec3d;",
                    remap = true
            ),
            require = 0,
            remap = false
    )
    private Vec3d cataclysm$rampRecallVelocity(Vec3d direction, double requestedSpeed) {
        if (!recalling) {
            return direction.multiply(requestedSpeed);
        }
        double ramp = MathHelper.clamp((recallRenderTicks + 1) / 12.0D, 0.22D, 1.0D);
        double speed = Math.min(requestedSpeed, 0.55D + (1.45D * ramp));
        return direction.multiply(speed);
    }

    @Dynamic
    @Inject(method = "pinEntity", at = @At("TAIL"), require = 0, remap = false)
    private void cataclysm$playPinImpactSoundAndParticles(LivingEntity entity, BlockPos wallPos, Direction wallFace, int wallHeight, CallbackInfo ci) {
        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (scythe.getWorld().isClient) return;

        scythe.getWorld().playSound(
                null,
                scythe.getX(),
                scythe.getY(),
                scythe.getZ(),
                SoundEvents.ITEM_TRIDENT_HIT_GROUND,
                SoundCategory.PLAYERS,
                0.9F,
                0.65F
        );

        scythe.getWorld().playSound(
                null,
                scythe.getX(),
                scythe.getY(),
                scythe.getZ(),
                SoundEvents.BLOCK_ANVIL_LAND,
                SoundCategory.PLAYERS,
                0.35F,
                1.6F
        );

        cataclysm$spawnPinParticles(scythe, entity);
    }

    @Dynamic
    @Inject(method = "recordPinnedJumpEscape", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void cataclysm$requireFreshJumpPress(PlayerEntity player, CallbackInfo ci) {
        if (player == null) return;

        UUID uuid = player.getUuid();
        int now = player.age;
        int last = cataclysm$escapeInputCooldowns.getOrDefault(uuid, -20);

        if (last == now) {
            cataclysm$pendingEscapeFeedbackJumps.remove(uuid);
            ci.cancel();
            return;
        }

        cataclysm$escapeInputCooldowns.put(uuid, now);
        cataclysm$pendingEscapeFeedbackJumps.put(uuid, pinnedEscapeJumps.getOrDefault(uuid, 0) + 1);
    }

    @Dynamic
    @Inject(method = "recordPinnedJumpEscape", at = @At("TAIL"), require = 0, remap = false)
    private void cataclysm$makeBreakoutFeedbackProgressive(PlayerEntity player, CallbackInfo ci) {
        if (player == null) return;

        UUID uuid = player.getUuid();
        Integer predictedJumps = cataclysm$pendingEscapeFeedbackJumps.remove(uuid);
        int jumps = predictedJumps == null ? pinnedEscapeJumps.getOrDefault(uuid, 0) : predictedJumps;
        if (jumps <= 0) return;

        ScytheHurlingConfig config = ScytheHurlingConfig.get();
        int jumpsToEscape = Math.max(1, config.escape.jumpsToEscape);
        int soundInterval = MathHelper.clamp(config.escape.jumpSoundInterval, 1, jumpsToEscape);
        double progress = MathHelper.clamp(jumps / (double) jumpsToEscape, 0.0D, 1.0D);
        boolean escaped = jumps >= jumpsToEscape;
        boolean intervalMoved = jumps % soundInterval == 0 || escaped;

        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (intervalMoved) {
            double maxLoosenDistance = Math.max(0.0D, config.pinning.maximumScytheLoosenDistance);
            scytheLoosenDistance = Math.max(scytheLoosenDistance, progress * progress * maxLoosenDistance);
            breakFreeJitterTicksRemaining = Math.max(breakFreeJitterTicksRemaining, 2 + (int) Math.round(progress * 7.0D));
            cataclysm$invokeUpdatePinnedScythePositionFromConfig();
        }

        if (!scythe.getWorld().isClient && intervalMoved) {
            if (config.escape.playBreakFreeCrunchSound) {
                scythe.getWorld().playSound(
                        null,
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        SoundEvents.ENTITY_WITHER_BREAK_BLOCK,
                        SoundCategory.PLAYERS,
                        config.escape.breakFreeCrunchVolume,
                        config.escape.breakFreeCrunchPitch
                );

                if (player instanceof ServerPlayerEntity serverPlayer) {
                    cataclysm$playLocalSound(serverPlayer, SoundEvents.ENTITY_WITHER_BREAK_BLOCK, config.escape.breakFreeCrunchVolume, config.escape.breakFreeCrunchPitch);
                }
            }

            if (config.escape.playBreakFreeWorldSound) {
                scythe.getWorld().playSound(
                        null,
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        escaped ? SoundEvents.ENTITY_ITEM_BREAK : SoundEvents.BLOCK_STONE_BREAK,
                        SoundCategory.PLAYERS,
                        escaped ? config.escape.breakFreeFinalWorldSoundVolume : config.escape.breakFreeIntervalWorldSoundVolume,
                        escaped ? config.escape.breakFreeFinalWorldSoundPitch : config.escape.breakFreeIntervalWorldSoundPitch
                );

                if (escaped) {
                    scythe.getWorld().playSound(
                            null,
                            player.getX(),
                            player.getY(),
                            player.getZ(),
                            SoundEvents.ENTITY_WITHER_BREAK_BLOCK,
                            SoundCategory.PLAYERS,
                            Math.max(config.escape.breakFreeFinalWorldSoundVolume, 1.0F),
                            0.85F
                    );
                }
            }

            cataclysm$spawnBreakFreeParticles(scythe, player, progress, escaped);
        }
    }

    @Dynamic
    @Redirect(
            method = "holdPinnedEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/LivingEntity;refreshPositionAndAngles(DDDFF)V",
                    remap = true
            ),
            require = 0,
            remap = false
    )
    private void cataclysm$holdPinnedPositionWithoutLockingPlayerHead(LivingEntity entity, double x, double y, double z, float yaw, float pitch) {
        if (!(entity instanceof PlayerEntity player)) {
            entity.refreshPositionAndAngles(x, y, z, yaw, pitch);
            return;
        }

        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());
        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);

        player.refreshPositionAndAngles(x, y, z, clampedYaw, clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;
    }

    @Unique
    private void cataclysm$playLocalSound(ServerPlayerEntity player, SoundEvent sound, float volume, float pitch) {
        player.networkHandler.sendPacket(new PlaySoundS2CPacket(
                Registries.SOUND_EVENT.getEntry(sound),
                SoundCategory.PLAYERS,
                player.getX(),
                player.getY(),
                player.getZ(),
                volume,
                pitch,
                player.getWorld().getRandom().nextLong()
        ));
    }

    @Unique
    private void cataclysm$spawnPinParticles(ThrownScytheEntity scythe, LivingEntity entity) {
        if (!(scythe.getWorld() instanceof ServerWorld serverWorld)) return;

        double x = scythe.getX();
        double y = scythe.getY();
        double z = scythe.getZ();

        serverWorld.spawnParticles(ParticleTypes.CRIT, x, y, z, 14, 0.18D, 0.18D, 0.18D, 0.08D);
        serverWorld.spawnParticles(ParticleTypes.POOF, x, y, z, 10, 0.15D, 0.15D, 0.15D, 0.04D);

        BlockPos particleBlockPos = stuckPos != null ? stuckPos : BlockPos.ofFloored(scythe.getPos());
        BlockState state = serverWorld.getBlockState(particleBlockPos);
        if (!state.isAir()) {
            serverWorld.spawnParticles(
                    new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                    x,
                    y,
                    z,
                    18,
                    0.22D,
                    0.22D,
                    0.22D,
                    0.05D
            );
        }

        if (entity != null) {
            serverWorld.spawnParticles(ParticleTypes.DAMAGE_INDICATOR, entity.getX(), entity.getBodyY(0.55D), entity.getZ(), 5, 0.18D, 0.25D, 0.18D, 0.04D);
        }
    }

    @Unique
    private void cataclysm$spawnBreakFreeParticles(ThrownScytheEntity scythe, PlayerEntity player, double progress, boolean escaped) {
        if (!(scythe.getWorld() instanceof ServerWorld serverWorld)) return;

        double x = player.getX();
        double y = player.getBodyY(0.55D);
        double z = player.getZ();
        double spread = escaped ? 0.42D : 0.18D + (0.16D * progress);
        int critCount = escaped ? 28 : 8 + (int) Math.round(10.0D * progress);
        int poofCount = escaped ? 24 : 5 + (int) Math.round(8.0D * progress);

        serverWorld.spawnParticles(ParticleTypes.CRIT, x, y, z, critCount, spread, spread * 0.7D, spread, 0.10D);
        serverWorld.spawnParticles(ParticleTypes.POOF, x, y, z, poofCount, spread, spread * 0.55D, spread, 0.06D);

        if (stuckPos != null) {
            BlockState state = serverWorld.getBlockState(stuckPos);
            if (!state.isAir()) {
                serverWorld.spawnParticles(
                        new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                        scythe.getX(),
                        scythe.getY(),
                        scythe.getZ(),
                        escaped ? 32 : 10,
                        escaped ? 0.35D : 0.18D,
                        escaped ? 0.35D : 0.18D,
                        escaped ? 0.35D : 0.18D,
                        escaped ? 0.08D : 0.04D
                );
            }
        }

        if (escaped) {
            serverWorld.spawnParticles(ParticleTypes.CLOUD, x, y, z, 18, 0.35D, 0.25D, 0.35D, 0.08D);
            serverWorld.spawnParticles(ParticleTypes.EXPLOSION, scythe.getX(), scythe.getY(), scythe.getZ(), 2, 0.08D, 0.08D, 0.08D, 0.0D);
        }
    }
}
