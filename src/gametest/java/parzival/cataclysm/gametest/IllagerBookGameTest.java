package parzival.cataclysm.gametest;

import java.util.UUID;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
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
    private static void ensure(ServerPlayerEntity player) throws Exception {
        var method = CharacterSpellBookAssigner.class.getDeclaredMethod("ensureAssignedBook", ServerPlayerEntity.class);
        method.setAccessible(true);
        if (!(boolean) method.invoke(null, player)) throw new AssertionError("Initial book assignment failed");
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "portable_illager_access", tickLimit = 100)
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
            ItemStack actual = book();
            wearer.getInventory().setStack(5, actual);
            context.assertTrue(!RtsEngine.authorized(wearer), "Carrying the book in the inventory is not wearing it");
            wearer.getInventory().setStack(5, ItemStack.EMPTY);
            slot(wearer).setStack(0, actual);
            context.assertTrue(RtsEngine.authorized(wearer) && SeekHornRaid.isProtected(wearer), "An unregistered account wearing the actual book gets RTS and raid protection");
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

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "portable_illager_lifecycle", tickLimit = 100)
    public void existingBooksUnlockAndStayUnequippedAcrossReload(TestContext context) throws Exception {
        var world = context.getWorld();
        var rafiu = SeekRaidGameTest.player(world, RAFIU, "Rafiu9", context.getAbsolutePos(BlockPos.ORIGIN));
        var reloaded = SeekRaidGameTest.player(world, RAFIU, "Rafiu9", context.getAbsolutePos(BlockPos.ORIGIN));
        try {
            ensure(rafiu);
            ItemStack initial = slot(rafiu).getStack(0);
            context.assertTrue(IllagerBook.isBook(initial) && rafiu.getCommandTags().contains(IllagerBook.ISSUED), "The roster grants one initial portable book");
            initial.getOrCreateNbt().putUuid("CataclysmBoundOwner", RAFIU);
            initial.getOrCreateNbt().putString("CustomRetainedData", "keep me");
            initial.addEnchantment(Enchantments.BINDING_CURSE, 1);
            initial.addEnchantment(Enchantments.UNBREAKING, 2);
            IllagerBook.update(rafiu);
            context.assertTrue(!initial.getNbt().contains("CataclysmBoundOwner") && !EnchantmentHelper.hasBindingCurse(initial), "Old owner binding and Curse of Binding must migrate away");
            context.assertTrue("keep me".equals(initial.getNbt().getString("CustomRetainedData")) && EnchantmentHelper.getLevel(Enchantments.UNBREAKING, initial) == 2, "Migration must retain unrelated book data and enchantments");
            context.assertTrue(!CharacterSpellBookAssigner.shouldLockCharacterSpellBookInventory(slot(rafiu)), "The character slot must be unlocked");
            context.assertTrue(TrinketsApi.getTrinket(initial.getItem()).canUnequip(initial, new SlotReference(slot(rafiu), 0), rafiu), "Trinkets must allow survival unequip too");
            ItemStack removed = slot(rafiu).removeStack(0);
            rafiu.getInventory().setStack(8, removed);
            for (int i = 0; i < 40; i++) ensure(rafiu);
            context.assertTrue(slot(rafiu).getStack(0).isEmpty() && rafiu.getInventory().getStack(8) == removed, "Automatic assignment must not re-equip or erase an inventory book");
            rafiu.getInventory().setStack(8, ItemStack.EMPTY); // A chest or another player now holds the book.
            for (int i = 0; i < 40; i++) ensure(rafiu);
            context.assertTrue(slot(rafiu).getStack(0).isEmpty(), "Storing the book elsewhere must not generate a replacement");
            reloaded.readNbt(rafiu.writeNbt(new NbtCompound()));
            ensure(reloaded);
            context.assertTrue(reloaded.getCommandTags().contains(IllagerBook.ISSUED) && slot(reloaded).getStack(0).isEmpty(), "Unequipped state must survive player NBT reload without issuing another book");
            slot(reloaded).setStack(0, removed);
            context.assertTrue(RtsEngine.authorized(reloaded), "The same book must be manually equippable again");
        } finally { rafiu.discard(); reloaded.discard(); }
        context.complete();
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "portable_illager_character_switch", tickLimit = 100)
    public void explicitCharacterSwitchPutsPortableBookAway(TestContext context) {
        var player = SeekRaidGameTest.player(context.getWorld(), UUID.randomUUID(), "CharacterTester", context.getAbsolutePos(BlockPos.ORIGIN));
        parzival.cataclysm.character.CharacterSpellBookRegistry.register(player.getUuid(), "Illager");
        parzival.cataclysm.character.CharacterSpellBookRegistry.register(player.getUuid(), "Grand");
        try {
            ItemStack portable = book();
            portable.getOrCreateNbt().putString("HandoffMarker", "same book");
            slot(player).setStack(0, portable);
            IllagerBook.update(player);
            context.assertTrue(CharacterSpellBookAssigner.switchActiveCharacter(player, "Grand"), "An explicit character switch should succeed");
            context.assertTrue(!RtsEngine.authorized(player) && CharacterSpellBookAssigner.hasEquippedAssignedBook(player, "Grand"), "Switching characters must replace the worn powers");
            int kept = 0;
            for (int i = 0; i < player.getInventory().size(); i++) {
                ItemStack stored = player.getInventory().getStack(i);
                if (IllagerBook.isBook(stored) && stored.hasNbt() && "same book".equals(stored.getNbt().getString("HandoffMarker"))) kept += stored.getCount();
            }
            context.assertTrue(kept == 1, "The same portable book must be preserved exactly once when inventory insertion copies the stack");
        } finally { player.discard(); }
        context.complete();
    }

}
