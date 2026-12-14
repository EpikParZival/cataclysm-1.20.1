package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusRegistry.PillagerPlusState;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.index.CataclysmEntities;

public final class StarfallGameTest implements FabricGameTest {
    private static <T extends MobEntity> T place(ServerWorld w, EntityType<T> type, BlockPos p, List<Entity> cleanup) {
        T mob = type.create(w);
        mob.setPosition(Vec3d.ofBottomCenter(p));
        mob.setAiDisabled(true);
        mob.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(100);
        mob.setHealth(100);
        w.spawnEntity(mob);
        cleanup.add(mob);
        return mob;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_distribution")
    public void bowsSurroundTheCasterAndLockDifferentTargets(TestContext c) {
        var w = c.getWorld();
        BlockPos p = c.getAbsolutePos(new BlockPos(0, 170, 5900));
        SeekRaidGameTest.floor(w, p.down(), 32);
        List<Entity> cleanup = new ArrayList<>();
        try {
            var caster = place(w, EntityType.ILLUSIONER, p, cleanup);
            caster.addCommandTag(IllusionerCaptain.TAG);
            var villager = place(w, EntityType.VILLAGER, p.east(8), cleanup);
            var husk = place(w, EntityType.HUSK, p.west(8), cleanup);
            var golem = place(w, EntityType.IRON_GOLEM, p.south(8), cleanup);
            var friend = place(w, EntityType.PILLAGER, p.north(6), cleanup);
            caster.age = 100;
            caster.setOnGround(true);
            c.assertTrue(caster.getTarget() == null && new IllusionerCaptain.DomainGoal(caster).canStart(),
                    "A standalone captain must recognize enemies without a vanilla combat target");
            var cow = place(w, EntityType.COW, p.north(3), cleanup);
            c.assertTrue(!StarfallTargets.canHit(caster, cow), "Starfall must spare grazing animals even in attacking mode");
            caster.addCommandTag(RaidOrders.DEFENSIVE);
            c.assertTrue(!StarfallTargets.canEngage(caster, cow) && !StarfallTargets.volleyTargetAllowed(caster, cow),
                    "A defensive captain must not open fire on a passing animal");
            caster.getCommandTags().remove(RaidOrders.DEFENSIVE);
            caster.setTarget(villager);
            var origin = caster.getPos();
            var first = StarfallVolley.create(caster, origin);
            var second = StarfallVolley.create(caster, origin);
            Set<BlockPos> positions = new HashSet<>();
            Set<Integer> quadrants = new HashSet<>();
            Set<Entity> aimedAt = new HashSet<>();
            boolean varied = false;
            for (int i = 0; i < IllusionerCaptain.BOWS; i++) {
                var b = first.bow(i);
                c.assertTrue(b != null, "Open ground with targets must provide a spot for every floating bow");
                var off = b.position().subtract(origin);
                c.assertTrue(off.x*off.x + off.z*off.z <= IllusionerCaptain.RADIUS*IllusionerCaptain.RADIUS
                        && off.y > 0, "Bows must form above the ground inside the open domain");
                positions.add(BlockPos.ofFloored(b.position()));
                quadrants.add((off.x < 0 ? 1 : 0) | (off.z < 0 ? 2 : 0));
                for (var target : List.of(villager, husk, golem))
                    if (target.getBoundingBox().expand(0.65).contains(b.aim())) aimedAt.add(target);
                c.assertTrue(!friend.getBoundingBox().expand(0.65).contains(b.aim()), "Pillagers must never be selected");
                if (b.position().squaredDistanceTo(second.bow(i).position()) > 1) varied = true;
            }
            c.assertTrue(IllusionerCaptain.BOWS == 18 && positions.size() == 18 && quadrants.size() == 4 && varied,
                    "Eighteen distinct bow positions must surround the caster and change between casts");
            c.assertTrue(aimedAt.size() == 3, "The volley should distribute its arrows among the three enemies");
        } finally { cleanup.forEach(Entity::discard); }
        c.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_ward")
    public void hoveringBowDefendsTheUnarmedCaptain(TestContext c) {
        ServerWorld world = c.getWorld();
        BlockPos at = c.getAbsolutePos(new BlockPos(2, 70, 2));
        List<Entity> cleanup = new ArrayList<>();
        var manager = world.getServer().getOverworld().getPersistentStateManager();
        var previous = parzival.cataclysm.character.build.power.illagerrts.rts.RtsState.get(world.getServer());
        manager.set("cataclysm_illager_rts", new parzival.cataclysm.character.build.power.illagerrts.rts.RtsState());
        try {
            var caster = place(world, EntityType.ILLUSIONER, at, cleanup);
            var ward = new IllusionerCaptain.WardBowGoal(caster);
            c.assertTrue(!ward.canStart(), "Ordinary illusioners must not gain the captain's ward");
            caster.addCommandTag(IllusionerCaptain.TAG);
            caster.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.BOW));
            var other = place(world, EntityType.VILLAGER, at.south(5), cleanup);
            caster.setTarget(other);
            var attacker = place(world, EntityType.ZOMBIE, at.east(8), cleanup);
            attacker.setTarget(caster);
            var ally = place(world, EntityType.PILLAGER, at.east(4).up(), cleanup);
            c.assertTrue(ward.canStart() && ward.getControls().isEmpty(),
                    "The defensive bow must operate independently while the captain casts his domain");
            ward.start();
            c.assertTrue(caster.getMainHandStack().isEmpty(), "An older captain's hand bow must be removed");
            for (int i = 0; i <= IllusionerCaptain.WARD_DRAW; i++) ward.tick();
            var shots = world.getEntitiesByClass(CaptainArrowEntity.class, new net.minecraft.util.math.Box(at).expand(8),
                    a -> a.getOwner() == caster && a.ward());
            c.assertTrue(shots.size() == 3, "The ward must fire exactly three real projectiles in one draw");
            cleanup.addAll(shots);
            var fan = new ArrayList<>(shots);
            var wings = new ArrayList<LivingEntity>();
            fan.sort(java.util.Comparator.comparingDouble(a -> a.getPos().z + a.getVelocity().z
                    * (attacker.getX()-a.getX()) / a.getVelocity().x));
            for (int lane=0;lane<fan.size();lane++) {
                var arrow=fan.get(lane);
                c.assertTrue(!arrow.finisher() && arrow.getY() > caster.getBoundingBox().maxY + .9 && arrow.getVelocity().x > 0
                                && arrow.getVelocity().length()<=CaptainArrowEntity.WARD_SPEED+.00001,
                        "All three ward arrows must start over the caster and fly toward the independent threat");
                if(lane!=1){
                    double endZ=arrow.getZ()+arrow.getVelocity().z*(attacker.getX()-arrow.getX())/arrow.getVelocity().x;
                    c.assertTrue(Math.abs(endZ-attacker.getZ())>.6, "The two wing arrows need distinct, readable flight paths");
                    var wing=place(world,EntityType.HUSK,at.east(8),cleanup);
                    wing.setPosition(attacker.getX(),attacker.getY(),endZ);
                    wings.add(wing);
                }
            }
            for (int i=0;i<12;i++) for(var arrow:fan) if(!arrow.isRemoved())arrow.tick();
            c.assertTrue(fan.stream().allMatch(Entity::isRemoved) && attacker.getHealth()<100
                            && wings.stream().allMatch(w->w.getHealth()<100) && ally.getHealth()==100 && other.getHealth()==100,
                    "Three independent guard arrows must hit all three lanes, pass their ally and spare the bystander");
            ward.stop();
            c.complete();
        } finally {
            cleanup.forEach(Entity::discard);
            manager.set("cataclysm_illager_rts",previous);
        }
    }

    private static void impact(ServerWorld w, IllusionerEntity caster, Vec3d origin, boolean large) {
        var arrow = CataclysmEntities.CAPTAIN_ARROW.create(w);
        NbtCompound saved = new NbtCompound();
        saved.putBoolean("Finisher", large);
        saved.putInt("Remaining", 1);
        arrow.readCustomDataFromNbt(saved);
        arrow.setOwner(caster);
        arrow.setPosition(origin.add(0, 0.6, 0));
        arrow.setVelocity(0, -0.6, 0);
        w.spawnEntity(arrow);
        arrow.tick();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_blast")
    public void bothImpactsDealExplosionDamageRespectingAlliesAndCover(TestContext c) {
        var w = c.getWorld();
        BlockPos p = c.getAbsolutePos(new BlockPos(0, 170, 6050));
        SeekRaidGameTest.floor(w, p.down(), 12);
        SeekRaidGameTest.whenArenaReady(c,p,12,()->{
            List<Entity> cleanup = new ArrayList<>();
            var manager = w.getServer().getOverworld().getPersistentStateManager();
            var roster = manager.getOrCreate(PillagerPlusState::fromNbt, PillagerPlusState::new, "cataclysm_pillager_plus");
            var prior = roster.writeNbt(new NbtCompound());
            try {
                var caster = place(w, EntityType.ILLUSIONER, p.west(6), cleanup);
                caster.addCommandTag(IllusionerCaptain.TAG);
                var near = place(w, EntityType.VILLAGER, p.east(), cleanup);
                var other = place(w, EntityType.VILLAGER, p.north(2), cleanup);
                var outer = place(w, EntityType.VILLAGER, p.south(4), cleanup);
                var shielded = place(w, EntityType.VILLAGER, p.west(3), cleanup);
                for (int z=-1; z<=1; z++) for (int y=0; y<3; y++)
                    w.setBlockState(p.west().add(0, y, z), Blocks.STONE_BRICKS.getDefaultState());
                var friendly = place(w, EntityType.PILLAGER, p.east().north(), cleanup);
                var book = SeekRaidGameTest.player(w, UUID.randomUUID(), "BlastBook", p.south());
                var member = SeekRaidGameTest.player(w, UUID.randomUUID(), "BlastMember", p.east().south());
                cleanup.add(book); cleanup.add(member);
                SeekRaidGameTest.equipBook(book);
                roster.setMembers(Set.of(member.getUuid()));
                w.spawnEntity(book); w.spawnEntity(member);
                float bookHealth = book.getHealth(), memberHealth = member.getHealth();
                var origin = Vec3d.ofBottomCenter(p).add(0, 1, 0);
                impact(w, caster, origin, false);
                float afterSmall = near.getHealth();
                c.assertTrue(afterSmall < 100 && other.getHealth() < 100 && outer.getHealth() == 100,
                        "Small explosion health (near, second, outside): " + afterSmall + ", " + other.getHealth()
                                + ", " + outer.getHealth() + "; eligible=" + StarfallTargets.canHit(caster,near)
                                + "; exposure=" + net.minecraft.world.explosion.Explosion.getExposure(origin, near));
                var small = near.getRecentDamageSource();
                c.assertTrue(small != null && small.isIn(DamageTypeTags.IS_EXPLOSION) && small.getAttacker() == caster,
                        "The engine must classify the small blast as an explosion caused by the captain");
                impact(w, caster, origin, true);
                var big = outer.getRecentDamageSource();
                c.assertTrue(near.getHealth() < afterSmall && outer.getHealth() < 100 && big != null
                        && big.isIn(DamageTypeTags.IS_EXPLOSION) && big.getAttacker() == caster,
                        "The great arrow must deal stronger, wider explosion damage even after the small blast");
                c.assertTrue(friendly.getHealth() == 100 && shielded.getHealth() == 100 && book.getHealth() == bookHealth
                        && member.getHealth() == memberHealth && w.getBlockState(p.west().up()).isOf(Blocks.STONE_BRICKS),
                        "Both blasts must spare allied troops, book wearers, Pillager Plus, covered targets and terrain");
            } finally {
                manager.set("cataclysm_pillager_plus", PillagerPlusState.fromNbt(prior));
                cleanup.forEach(Entity::discard);
            }
            c.complete();
        });
    }
}
