package parzival.cataclysm.gametest;

import com.mojang.authlib.GameProfile;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.JumpingMount;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.CharacterSpellBookRegistry;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;

/** Runs in an isolated game-test world with the real Fabric loader and transformed entities. */
public final class RavagerRidingGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ravager_controls", tickLimit = 160)
    public void ownerControlsBiteAndRoar(TestContext context) {
        ServerPlayerEntity owner = player(context, UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"), "Rafiu9");
        ServerPlayerEntity stranger = player(context, UUID.randomUUID(), "Rafiu9");
        // Real players receive playerTick through a live network handler. Schedule this
        // fixture's updates before test callbacks execute (the scheduler uses a live iterator).
        context.runAtEveryTick(() -> { if (!stranger.isRemoved()) stranger.playerTick(); });
        RavagerEntity ravager = context.spawnEntity(EntityType.RAVAGER, 3, 2, 3);
        ravager.setNoGravity(true);
        ravager.setPersistent();
        owner.refreshPositionAndAngles(ravager.getX(), ravager.getY(), ravager.getZ(), 0, 0);
        stranger.refreshPositionAndAngles(ravager.getX(), ravager.getY(), ravager.getZ(), 0, 0);

        context.assertTrue(CharacterSpellBookRegistry.canPlay(owner.getUuid(), "illager"), "Rafiu9 must own the Illager character");
        context.assertTrue(!RavagerRiding.tryMount(owner, ravager), "Owner without equipped book must not mount");
        equip(stranger, book(owner.getUuid()));
        context.assertTrue(RavagerRiding.tryMount(stranger, ravager), "The book must grant mounting to its current wearer, regardless of an old owner tag");
        stranger.stopRiding();
        equip(stranger, ItemStack.EMPTY);
        equip(owner, book(stranger.getUuid()));
        context.assertTrue(RavagerRiding.tryMount(owner, ravager), "Old bound-owner metadata must not prevent using an equipped Illager book");
        owner.stopRiding();
        equip(owner, book(owner.getUuid()));
        context.assertTrue(CharacterSpellBookAssigner.hasEquippedAssignedBook(owner, "illager"), "Real character-book slot must be recognised");
        context.assertTrue(RavagerRiding.tryMount(owner, ravager), "Owner with equipped book should mount");
        context.assertTrue(ravager.getControllingPassenger() == owner, "Owner should control the mount");
        context.assertTrue(!RavagerRiding.tryMount(stranger, ravager), "An occupied mount must not be taken over");
        context.assertTrue(ravager instanceof JumpingMount && ((JumpingMount) ravager).canJump(), "Mounted ravager should support horse-style jumping");

        Vec3d beforeMovement = ravager.getPos();
        owner.setYaw(90.0F);
        owner.forwardSpeed = 1.0F;
        ravager.setOnGround(true);
        ravager.tickMovement();
        context.assertTrue(ravager.getX() < beforeMovement.x, "W and rider yaw should move the ravager west");
        context.assertTrue(Math.abs(ravager.getYaw() - 90.0F) < 0.01F, "Mount rotation must follow its rider");
        ravager.setOnGround(true);
        ((JumpingMount) ravager).setJumpStrength(90);
        double beforeJump = ravager.getY();
        ravager.tickMovement();
        context.assertTrue(ravager.getY() > beforeJump, "Charged horse-style jump must lift the mount");
        owner.forwardSpeed = 0.0F;
        owner.setYaw(0.0F);
        ravager.setVelocity(Vec3d.ZERO);
        ravager.setYaw(0.0F);

        VillagerEntity front = villager(context, ravager.getPos().add(0, 0, 3));
        VillagerEntity behind = villager(context, ravager.getPos().add(0, 0, -3));
        context.assertTrue(RavagerRiding.useAbility(owner, RavagerRiding.BITE), "Mounted bite should be accepted");
        context.assertTrue(front.getHealth() < 100.0F, "Bite must damage the nearby target in front");
        context.assertTrue(behind.getHealth() == 100.0F, "Bite must not hit a target behind the mount");
        float afterBite = front.getHealth();
        context.assertTrue(!RavagerRiding.useAbility(owner, RavagerRiding.BITE), "Repeated packets must respect bite cooldown");
        context.assertTrue(front.getHealth() == afterBite, "Rejected bite must not deal damage");
        context.assertTrue(!RavagerRiding.useAbility(stranger, RavagerRiding.ROAR), "Unmounted stranger cannot command a roar");
        context.assertTrue(!RavagerRiding.useAbility(owner, (byte) 99), "Unknown actions must be ignored");

        equip(owner, ItemStack.EMPTY);
        context.assertTrue(!RavagerRiding.useAbility(owner, RavagerRiding.ROAR), "Losing the book must immediately revoke abilities");
        ravager.tickMovement();
        context.assertTrue(!owner.hasVehicle(), "Losing the book must dismount its rider");
        equip(owner, book(owner.getUuid()));
        context.assertTrue(RavagerRiding.tryMount(owner, ravager), "Re-equipped owner must be able to remount");
        front.discard();
        behind.discard();

        context.waitAndRun(22, () -> {
            Vec3d center = ravager.getPos();
            VillagerEntity inside = villager(context, center.add(9.9, 0, 0));
            VillagerEntity boundary = villager(context, center.add(10.0, 0, 0));
            VillagerEntity outside = villager(context, center.add(10.01, 0, 0));
            VillagerEntity corner = villager(context, center.add(8, 0, 8));
            VillagerEntity close = villager(context, center.add(0, 0, 3));
            stranger.refreshPositionAndAngles(center.x + 2, center.y, center.z, 0, 0);
            context.getWorld().spawnEntity(stranger);
            context.getWorld().spawnEntity(owner);

            boolean pvp=context.getWorld().getServer().isPvpEnabled();
            context.getWorld().getServer().setPvpEnabled(true);
            try{context.assertTrue(RavagerRiding.useAbility(owner, RavagerRiding.ROAR), "Roar should be accepted");}
            finally{context.getWorld().getServer().setPvpEnabled(pvp);}
            assertStun(context, inside.getStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT));
            assertStun(context, boundary.getStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT));
            assertStun(context, stranger.getStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT));
            context.assertTrue(inside.getHealth() == 94.0F && boundary.getHealth() == 94.0F,
                    "Roar must deal six damage through the full ten-block radius");
            context.assertTrue(outside.getHealth() == 100.0F && corner.getHealth() == 100.0F,
                    "Roar must not damage targets outside its spherical radius");
            context.assertTrue(close.getVelocity().z > 0.0 && close.getVelocity().y > 0.0,
                    "Roar must knock targets outward and upward");
            context.assertTrue(outside.getVelocity().lengthSquared() == 0.0,
                    "Roar must not knock back targets outside its radius");
            close.setVelocity(Vec3d.ZERO);
            context.assertTrue(!outside.hasStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT), "10.01 blocks is outside the radius");
            context.assertTrue(!corner.hasStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT), "Range must be spherical, not a bounding cube");
            context.assertTrue(owner.hasStatusEffect(StatusEffects.STRENGTH) && owner.hasStatusEffect(StatusEffects.RESISTANCE)
                    && ravager.hasStatusEffect(StatusEffects.RESISTANCE) && !stranger.hasStatusEffect(StatusEffects.RESISTANCE),
                    "The mounted Arch-Illager and ravager receive the rally, the hostile player does not");
            context.assertTrue(!owner.hasStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT), "Rider must be excluded from its own roar");
            context.assertTrue(!ravager.hasStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT), "Mount must be excluded from its own roar");
            context.assertTrue(!RavagerRiding.useAbility(owner, RavagerRiding.ROAR), "Roar packets must respect cooldown");

            // Dismount during the animation: the delayed vanilla roar must not deal a second hit.
            owner.stopRiding();
            ravager.setAiDisabled(true);
            context.waitAndRun(12, () -> {
                context.assertTrue(close.getHealth() == 94.0F, "Commanded roar must deal damage only once");
                ravager.setAiDisabled(false);
                owner.refreshPositionAndAngles(ravager.getX(), ravager.getY(), ravager.getZ(), 0, 0);
                context.assertTrue(RavagerRiding.tryMount(owner, ravager), "Owner should remount after roar");
            });
            context.waitAndRun(23, () -> context.assertTrue(
                    !RavagerRiding.useAbility(owner, RavagerRiding.ROAR), "Roar cooldown must outlast its animation"));
            context.waitAndRun(42, () -> {
                context.assertTrue(!inside.hasStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT), "Stun must expire after 40 ticks");
                context.assertTrue(!stranger.hasStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT), "Player stun must also expire");
                context.assertTrue(RavagerRiding.useAbility(owner, RavagerRiding.ROAR), "Roar should become available again");
                owner.stopRiding();
                owner.discard();
                stranger.discard();
                context.complete();
            });
        });
    }

    private static ServerPlayerEntity player(TestContext context, UUID uuid, String name) {
        ServerPlayerEntity player = new ServerPlayerEntity(context.getWorld().getServer(), context.getWorld(), new GameProfile(uuid, name)) {
            @Override public boolean isMainPlayer() { return true; } // Simulate the local rider's movement side.
        };
        player.networkHandler = new ServerPlayNetworkHandler(context.getWorld().getServer(),
                new ClientConnection(NetworkSide.SERVERBOUND), player);
        player.setNoGravity(true);
        return player;
    }

    private static ItemStack book(UUID owner) {
        ItemStack stack = new ItemStack(Registries.ITEM.get(new Identifier("cataclysm", "character/illager_spell_book")));
        stack.getOrCreateNbt().putBoolean("CataclysmAssignedSpellBook", true);
        stack.getOrCreateNbt().putString("CataclysmSpellBookKey", "Illager");
        stack.getOrCreateNbt().putUuid("CataclysmBoundOwner", owner);
        return stack;
    }

    private static void equip(ServerPlayerEntity player, ItemStack book) {
        TrinketInventory slot = TrinketsApi.getTrinketComponent(player).orElseThrow().getInventory().get("spell").get("book");
        CharacterSpellBookAssigner.runInternalBookMutation(() -> slot.setStack(0, book));
    }

    private static VillagerEntity villager(TestContext context, Vec3d position) {
        VillagerEntity villager = EntityType.VILLAGER.create(context.getWorld());
        villager.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(100);
        villager.setHealth(100);
        villager.setNoGravity(true);
        villager.setAiDisabled(true);
        villager.refreshPositionAndAngles(position.x, position.y, position.z, 0, 0);
        context.getWorld().spawnEntity(villager);
        return villager;
    }

    private static void assertStun(TestContext context, StatusEffectInstance effect) {
        context.assertTrue(effect != null && effect.getAmplifier() == 0, "Expected custom Ravager Stun");
        context.assertTrue(effect.getDuration() == 40, "Expected exactly two seconds of stun");
    }
}
