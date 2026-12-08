package parzival.cataclysm.gametest;

import java.util.UUID;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.power.illagerrts.IllagerBook;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.raid.CommandedRaid;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.RaidManagerAccessor;

public final class IllagerBookGameTest implements FabricGameTest {
    private static final UUID RAFIU = UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa");
    private static TrinketInventory slot(ServerPlayerEntity player) {
        return TrinketsApi.getTrinketComponent(player).orElseThrow().getInventory().get("spell").get("book");
    }
    private static ItemStack book() {
        return new ItemStack(Registries.ITEM.get(new Identifier("cataclysm", "character/illager_spell_book")));
    }
    /** The Illager's book stamped for {@code owner}, as every character's book is. */
    private static ItemStack stamped(UUID owner) {
        ItemStack stack = book();
        stack.getOrCreateNbt().putBoolean(CharacterSpellBookAssigner.ASSIGNED_TAG, true);
        stack.getOrCreateNbt().putString(CharacterSpellBookAssigner.BOOK_KEY_TAG, "Illager");
        stack.getOrCreateNbt().putUuid(CharacterSpellBookAssigner.OWNER_UUID_TAG, owner);
        return stack;
    }
    private static void ensure(ServerPlayerEntity player) throws Exception {
        var method = CharacterSpellBookAssigner.class.getDeclaredMethod("ensureAssignedBook", ServerPlayerEntity.class);
        method.setAccessible(true);
        if (!(boolean) method.invoke(null, player)) throw new AssertionError("Initial book assignment failed");
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "illager_book_access", tickLimit = 100)
    public void permissionsFollowTheEquippedItem(TestContext context) throws Exception {
        var world = context.getWorld();
        var pos = context.getAbsolutePos(new BlockPos(0, 190, 1700));
        SeekRaidGameTest.floor(world, pos.down(), 36);
        var rafiu = SeekRaidGameTest.player(world, RAFIU, "Rafiu9", pos);
        var wearer = SeekRaidGameTest.player(world, UUID.randomUUID(), "DifferentAccount", pos);
        var oldState = RtsState.get(world.getServer());
        var state = new RtsState();
        world.getPersistentStateManager().set("cataclysm_illager_rts", state);
        var ravager = EntityType.RAVAGER.create(world);
        ravager.setPosition(pos.toCenterPos());
        var manager = (RaidManagerAccessor) world.getRaidManager();
        Raid raid = null;
        try {
            context.assertTrue(!RtsEngine.authorized(rafiu) && !RavagerRiding.isOwnerWithBook(rafiu), "Rafiu's UUID alone must grant no powers");
            context.assertTrue(!SeekHornRaid.isProtected(rafiu), "Rafiu without the book must have no automatic raid protection");
            ItemStack forged = new ItemStack(Items.PAPER);
            forged.getOrCreateNbt().putString("CataclysmSpellBookKey", "Illager");
            forged.getOrCreateNbt().putBoolean("CataclysmAssignedSpellBook", true);
            slot(wearer).setStack(0, forged);
            context.assertTrue(!RtsEngine.authorized(wearer), "A forged book tag on another item must not grant powers");
            slot(wearer).setStack(0, ItemStack.EMPTY);
            slot(wearer).setStack(0, book());
            context.assertTrue(!RtsEngine.authorized(wearer), "An unstamped book grants nothing, as for every character");
            slot(wearer).setStack(0, ItemStack.EMPTY);
            ItemStack actual = stamped(RAFIU);
            wearer.getInventory().setStack(5, actual);
            context.assertTrue(!RtsEngine.authorized(wearer), "Carrying the book in the inventory is not wearing it");
            wearer.getInventory().setStack(5, ItemStack.EMPTY);
            slot(wearer).setStack(0, actual);
            context.assertTrue(RtsEngine.authorized(wearer) && SeekHornRaid.isProtected(wearer), "Another account wearing Rafiu's stamped book gets RTS and raid protection");
            context.assertTrue(parzival.cataclysm.character.CharacterFaces.activeFace(wearer)
                    .map(face -> face.getId().equals(parzival.cataclysm.character.CharacterFaces.faceUuid("Illager"))).orElse(false),
                    "Whoever wears the book is shown as its character");
            context.assertTrue(RavagerRiding.tryMount(wearer, ravager), "An unregistered wearer must control the ravager");
            wearer.stopRiding();
            var dispatcher = world.getServer().getCommandManager().getDispatcher();
            context.assertTrue(dispatcher.execute("illagerrts materials add 25", wearer.getCommandSource().withLevel(0)) == 25 && state.materials == 25,
                    "Commands must follow the current book wearer and update the shared kingdom");
            raid = new Raid(manager.cataclysm$nextRaidId(), world, pos);
            ((CommandedRaid) raid).cataclysm$setCommander(rafiu.getUuid());
            manager.cataclysm$getRaids().put(raid.getRaidId(), raid);
            context.assertTrue(dispatcher.execute("seekraid stop", wearer.getCommandSource().withLevel(0)) == 1 && raid.hasStopped(),
                    "A new wearer must be able to stop the previous wearer's character raid");
            var victim = EntityType.VILLAGER.create(world);
            RtsVillageRewards.death(victim, wearer.getDamageSources().playerAttack(wearer));
            context.assertTrue(state.villagerKills == 1, "Population credit must follow the book wearer");
            ItemStack removed = slot(wearer).removeStack(0);
            context.assertTrue(IllagerBook.isBook(removed) && slot(wearer).getStack(0).isEmpty(), "The real inventory removal path must allow unequipping");
            context.assertTrue(!RtsEngine.authorized(wearer) && !SeekHornRaid.isProtected(wearer) && !RavagerRiding.tryMount(wearer, ravager),
                    "Removing the book must immediately revoke RTS, protection and mount access");
            boolean denied = false;
            try { dispatcher.execute("illagerrts materials add 25", wearer.getCommandSource().withLevel(0)); }
            catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { denied = true; }
            context.assertTrue(denied && state.materials == 25, "A former wearer must not retain command access");
            RtsVillageRewards.death(victim, wearer.getDamageSources().playerAttack(wearer));
            context.assertTrue(state.villagerKills == 1, "A former wearer must no longer gain population credit");
            slot(rafiu).setStack(0, removed);
            context.assertTrue(RtsEngine.authorized(rafiu) && state.materials == 25, "Handing the book back restores access without resetting the kingdom");
        } finally {
            if (raid != null) { raid.invalidate(); manager.cataclysm$getRaids().remove(raid.getRaidId()); }
            rafiu.discard(); wearer.discard(); ravager.discard(); oldState.markDirty();
            world.getPersistentStateManager().set("cataclysm_illager_rts", oldState);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "illager_book_like_the_rest", tickLimit = 100)
    public void illagerBookIsBoundAndKeptOnLikeTheRest(TestContext context) throws Exception {
        var world = context.getWorld();
        var rafiu = SeekRaidGameTest.player(world, RAFIU, "Rafiu9", context.getAbsolutePos(BlockPos.ORIGIN));
        try {
            ensure(rafiu);
            ItemStack worn = slot(rafiu).getStack(0);
            context.assertTrue(IllagerBook.isBook(worn) && EnchantmentHelper.hasBindingCurse(worn)
                    && RAFIU.equals(worn.getNbt().getUuid(CharacterSpellBookAssigner.OWNER_UUID_TAG)),
                    "Playing the Illager puts on a stamped, bound book owned by its player, as for every character");
            context.assertTrue(CharacterSpellBookAssigner.shouldLockCharacterSpellBookInventory(slot(rafiu)), "The book slot is locked, as for every character");
            context.assertTrue(RtsEngine.authorized(rafiu) && CharacterSpellBookAssigner.hasEquippedAssignedBook(rafiu, "Illager"), "Wearing it makes them the Illager");
            CharacterSpellBookAssigner.runInternalBookMutation(() -> slot(rafiu).removeStack(0));
            ensure(rafiu);
            context.assertTrue(IllagerBook.isBook(slot(rafiu).getStack(0)), "A book gone from the slot comes back, as for every character");
            // An old portable book: stamped, its owner taken off it, unbound, with data of its own.
            ItemStack old = book();
            old.getOrCreateNbt().putBoolean(CharacterSpellBookAssigner.ASSIGNED_TAG, true);
            old.getOrCreateNbt().putString(CharacterSpellBookAssigner.BOOK_KEY_TAG, "Illager");
            old.getOrCreateNbt().putString("CustomRetainedData", "keep me");
            old.addEnchantment(Enchantments.UNBREAKING, 2);
            CharacterSpellBookAssigner.runInternalBookMutation(() -> slot(rafiu).setStack(0, old));
            IllagerBook.update(rafiu);
            context.assertTrue(RAFIU.equals(old.getNbt().getUuid(CharacterSpellBookAssigner.OWNER_UUID_TAG)) && EnchantmentHelper.hasBindingCurse(old),
                    "An old portable book is given its owner and its binding back");
            context.assertTrue("keep me".equals(old.getNbt().getString("CustomRetainedData")) && EnchantmentHelper.getLevel(Enchantments.UNBREAKING, old) == 2,
                    "Migration keeps the rest of the book's data and enchantments");
            ensure(rafiu);
            context.assertTrue(slot(rafiu).getStack(0) == old, "The migrated book stays on as the player's own");
        } finally { rafiu.discard(); }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "illager_book_switch", tickLimit = 100)
    public void switchingAwayTakesTheIllagerBookLikeTheRest(TestContext context) {
        var player = SeekRaidGameTest.player(context.getWorld(), UUID.randomUUID(), "CharacterTester", context.getAbsolutePos(BlockPos.ORIGIN));
        parzival.cataclysm.character.CharacterSpellBookRegistry.register(player.getUuid(), "Illager");
        parzival.cataclysm.character.CharacterSpellBookRegistry.register(player.getUuid(), "Grand");
        try {
            context.assertTrue(CharacterSpellBookAssigner.switchActiveCharacter(player, "Illager"), "Switching to the Illager should succeed");
            context.assertTrue(RtsEngine.authorized(player) && IllagerBook.isBook(slot(player).getStack(0)), "Switching to the Illager puts its book on");
            context.assertTrue(CharacterSpellBookAssigner.switchActiveCharacter(player, "Grand"), "Switching to Grand should succeed");
            context.assertTrue(!RtsEngine.authorized(player) && CharacterSpellBookAssigner.hasEquippedAssignedBook(player, "Grand"), "Switching characters must replace the worn powers");
            int left = 0;
            for (int i = 0; i < player.getInventory().size(); i++) if (IllagerBook.isBook(player.getInventory().getStack(i))) left++;
            context.assertTrue(left == 0, "The Illager's book is taken away on a switch, as every character's is");
        } finally { player.discard(); }
        context.complete();
    }

}
