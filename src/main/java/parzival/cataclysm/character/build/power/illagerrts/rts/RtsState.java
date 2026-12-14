package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.PersistentState;

public final class RtsState extends PersistentState {
    public int materials, villagerKills, passivePopulation, grantedPopulation, growthTicks, materialsTicks;
    public RaidOption selectedRaid=RaidOption.FREE;
    public boolean defensiveRaid;
    public final Map<BuildingKind, RtsTemplate> templates = new EnumMap<>(BuildingKind.class);
    public final List<Construction> buildings = new ArrayList<>();
    public final List<Settlement> areas = new ArrayList<>();
    public final List<Campaign> campaigns = new ArrayList<>();
    public final Map<String, Set<Long>> scaffoldCleanup = new HashMap<>();
    public final Map<String, Set<Long>> raidFires = new HashMap<>();

    public static RtsState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(RtsState::load, RtsState::new, "cataclysm_illager_rts");
    }
    public int population() {
        RtsConfig c = RtsConfig.INSTANCE;
        long area = areas.stream().filter(a -> !a.defense).mapToLong(Settlement::size).sum();
        return (int)Math.min(c.maxPopulation, (long)passivePopulation + grantedPopulation + area / c.areaBlocksPerPopulation
                + materials / c.materialsPerPopulation + villagerKills / c.villagerKillsPerPopulation);
    }
    public int raidCost() { return selectedRaid.cost(); }

    public static final class Construction {
        public String id = UUID.randomUUID().toString(), dimension;
        public BuildingKind kind;
        public BlockPos origin;
        public RtsTemplate template;
        public int workTicks, cursor;
        public int workersIssued;
        public final BitSet placed = new BitSet();
        public final Set<Long> scaffolding = new HashSet<>();
        public final Map<Integer, UUID> assignments = new HashMap<>();
        public final Map<Integer, Long> retryAfter = new HashMap<>();
        public final Map<UUID, Map<Integer, Long>> workerRetry = new HashMap<>();
        public long lastSoundTick=-100;
        public boolean complete, blocked, destroyed;
        public long nextGarrison;
        public final Set<UUID> garrison = new HashSet<>();
        public Box box() { return new Box(origin, origin.add(template.width, template.height, template.length)); }
        public NbtCompound save() {
            NbtCompound n = new NbtCompound(); n.putString("Id", id); n.putString("Dimension", dimension);
            n.putString("Kind", kind.name()); n.putLong("Origin", origin.asLong()); n.put("Template", template.save());
            n.putInt("Work", workTicks); n.putInt("Cursor", cursor); n.putBoolean("Complete", complete);
            n.putBoolean("Destroyed",destroyed);n.putLong("NextGarrison",nextGarrison);n.put("Garrison",uuids(garrison));
            n.putInt("WorkersIssued",workersIssued);n.putLongArray("Placed",placed.toLongArray());
            n.putLongArray("Scaffolding",scaffolding.stream().mapToLong(Long::longValue).toArray());return n;
        }
        public static Construction load(NbtCompound n) {
            Construction b = new Construction(); b.id = n.getString("Id"); b.dimension = n.getString("Dimension");
            b.kind = BuildingKind.valueOf(n.getString("Kind")); b.origin = BlockPos.fromLong(n.getLong("Origin"));
            b.template = RtsTemplate.load(n.getCompound("Template")); b.workTicks = n.getInt("Work");
            b.cursor = n.getInt("Cursor"); b.complete = n.getBoolean("Complete");
            b.destroyed=n.getBoolean("Destroyed");b.nextGarrison=n.getLong("NextGarrison");readUuids(n.getList("Garrison",NbtElement.INT_ARRAY_TYPE),b.garrison);
            b.workersIssued=n.contains("WorkersIssued")?n.getInt("WorkersIssued"):4;
            if(n.contains("Placed"))b.placed.or(BitSet.valueOf(n.getLongArray("Placed")));else b.placed.set(0,b.cursor);
            for(long pos:n.getLongArray("Scaffolding"))b.scaffolding.add(pos);return b;
        }
    }
    public static final class Settlement {
        public String id = UUID.randomUUID().toString(), dimension;
        public BlockPos min, max, bell;
        public UUID threat, messenger;
        public boolean bellRung, defense;
        public long alarmUntil, nextSpawn;
        public final Set<UUID> militia = new HashSet<>();
        // Count sentries even when only part of the selected area is loaded.
        public final Map<UUID, BlockPos> posts = new HashMap<>();
        // Keep the selected rectangles: an L-shaped settlement must not claim its empty corner.
        public final List<GroundRegion> regions = new ArrayList<>();
        public final Set<String> mergedIds = new HashSet<>();
        public record GroundRegion(BlockPos min, BlockPos max) {
            boolean overlaps(GroundRegion other) { return min.getX()<=other.max.getX()&&max.getX()>=other.min.getX()
                    &&min.getZ()<=other.max.getZ()&&max.getZ()>=other.min.getZ(); }
            Box box() { return new Box(min.add(0,-4,0),max.add(1,24,1)); }
        }
        public List<GroundRegion> footprint() { return regions.isEmpty()?List.of(new GroundRegion(min,max)):regions; }
        public boolean matches(String group) { return id.equals(group)||mergedIds.contains(group); }
        public boolean overlaps(Settlement other) { return defense == other.defense && dimension.equals(other.dimension)
                &&footprint().stream().anyMatch(a->other.footprint().stream().anyMatch(a::overlaps)); }
        public boolean contains(net.minecraft.util.math.Vec3d pos) { return footprint().stream().anyMatch(r->r.box().contains(pos)); }
        public BlockPos randomGround(net.minecraft.util.math.random.Random random) {
            var parts=footprint();var r=parts.get(random.nextInt(parts.size()));
            return new BlockPos(r.min.getX()+random.nextInt(r.max.getX()-r.min.getX()+1),r.min.getY(),r.min.getZ()+random.nextInt(r.max.getZ()-r.min.getZ()+1));
        }
        public long size() {
            var parts=footprint();var edges=new TreeSet<Integer>();
            for(var r:parts){edges.add(r.min.getX());edges.add(r.max.getX()+1);}
            Integer previous=null;long total=0;
            for(int x:edges){if(previous!=null){final int start=previous;
                var spans=parts.stream().filter(r->r.min.getX()<=start&&r.max.getX()>=start).sorted(Comparator.comparingInt(r->r.min.getZ())).toList();
                long length=0;int end=Integer.MIN_VALUE;
                for(var r:spans){int from=Math.max(end,r.min.getZ()),to=r.max.getZ()+1;if(to>from)length+=(long)to-from;end=Math.max(end,to);}
                total+=(long)(x-start)*length;
            }previous=x;}return total;
        }
        public void merge(Settlement other) {
            if(regions.isEmpty())regions.add(new GroundRegion(min,max));
            for(var r:other.footprint())if(!regions.contains(r))regions.add(r);
            min=new BlockPos(Math.min(min.getX(),other.min.getX()),Math.min(min.getY(),other.min.getY()),Math.min(min.getZ(),other.min.getZ()));
            max=new BlockPos(Math.max(max.getX(),other.max.getX()),Math.max(max.getY(),other.max.getY()),Math.max(max.getZ(),other.max.getZ()));
            mergedIds.add(other.id);mergedIds.addAll(other.mergedIds);militia.addAll(other.militia);
            posts.putAll(other.posts);
            if(other.alarmUntil>alarmUntil){alarmUntil=other.alarmUntil;threat=other.threat;messenger=other.messenger;bell=other.bell;bellRung=other.bellRung;}
            nextSpawn=Math.max(nextSpawn,other.nextSpawn);
        }
        public BlockPos center() { var r=footprint().get(0);return new BlockPos((r.min.getX()+r.max.getX())/2,r.min.getY(),(r.min.getZ()+r.max.getZ())/2); }
        public Box box() { return new Box(min.add(0,-4,0), max.add(1,24,1)); }
        public NbtCompound save() {
            NbtCompound n = new NbtCompound(); n.putString("Id", id); n.putString("Dimension", dimension);
            n.putLong("Min", min.asLong()); n.putLong("Max", max.asLong()); n.putLong("Alarm", alarmUntil); n.putLong("NextSpawn", nextSpawn); n.putBoolean("BellRung", bellRung);
            n.putBoolean("Defense", defense);
            NbtList sentries = new NbtList();
            posts.forEach((id, post) -> {
                NbtCompound entry = new NbtCompound();
                entry.putUuid("Guard", id);
                entry.putLong("Post", post.asLong());
                sentries.add(entry);
            });
            n.put("Sentries", sentries);
            if (bell != null) n.putLong("Bell", bell.asLong()); if (threat != null) n.putUuid("Threat", threat);
            if (messenger != null) n.putUuid("Messenger", messenger); n.put("Militia", uuids(militia));
            NbtList parts=new NbtList();for(var r:footprint()){NbtCompound part=new NbtCompound();part.putLong("Min",r.min.asLong());part.putLong("Max",r.max.asLong());parts.add(part);}n.put("Regions",parts);
            NbtList aliases=new NbtList();for(String alias:mergedIds)aliases.add(NbtString.of(alias));n.put("MergedIds",aliases);return n;
        }
        public static Settlement load(NbtCompound n) {
            Settlement a = new Settlement(); a.id = n.getString("Id"); a.dimension = n.getString("Dimension");
            a.min = BlockPos.fromLong(n.getLong("Min")); a.max = BlockPos.fromLong(n.getLong("Max"));
            a.alarmUntil = n.getLong("Alarm"); a.nextSpawn = n.getLong("NextSpawn"); a.bellRung=n.getBoolean("BellRung");
            a.defense = n.getBoolean("Defense");
            for (var element : n.getList("Sentries", NbtElement.COMPOUND_TYPE)) {
                var entry = (NbtCompound) element;
                if (entry.containsUuid("Guard")) a.posts.put(entry.getUuid("Guard"), BlockPos.fromLong(entry.getLong("Post")));
            }
            if (n.contains("Bell")) a.bell = BlockPos.fromLong(n.getLong("Bell"));
            if (n.containsUuid("Threat")) a.threat = n.getUuid("Threat"); if (n.containsUuid("Messenger")) a.messenger = n.getUuid("Messenger");
            readUuids(n.getList("Militia", NbtElement.INT_ARRAY_TYPE), a.militia);
            for(var part:n.getList("Regions",NbtElement.COMPOUND_TYPE)){var r=(NbtCompound)part;a.regions.add(new GroundRegion(BlockPos.fromLong(r.getLong("Min")),BlockPos.fromLong(r.getLong("Max"))));}
            for(var alias:n.getList("MergedIds",NbtElement.STRING_TYPE))a.mergedIds.add(alias.asString());return a;
        }
    }
    public static final class Campaign {
        public int raidId;
        public String dimension;
        public BlockPos center;
        public int radius;
        public boolean failed, rewarded, stopped;
        public int aftermathTicks;
        public boolean processionStarted;
        public final Set<UUID> procession = new HashSet<>(), livestock = new HashSet<>();
        public boolean retreat;
        public int stage, stageTicks;
        public BlockPos exit;
        public final Map<UUID,UUID> animalClaims=new HashMap<>();
        public final Set<UUID> victims = new HashSet<>(), killed = new HashSet<>();
        public final Set<Long> fire = new HashSet<>();
        public Box box() { return new Box(center).expand(radius, 48, radius); }
        public NbtCompound save() {
            NbtCompound n = new NbtCompound(); n.putInt("Raid", raidId); n.putString("Dimension", dimension); n.putLong("Center", center.asLong());
            n.putInt("Radius", radius); n.putBoolean("Failed", failed); n.putBoolean("Rewarded", rewarded); n.putBoolean("Stopped", stopped);
            n.putBoolean("Retreat",retreat);n.putInt("Stage",stage);n.putInt("StageTicks",stageTicks);if(exit!=null)n.putLong("Exit",exit.asLong());
            NbtCompound claims=new NbtCompound();animalClaims.forEach((a,m)->claims.putUuid(a.toString(),m));n.put("AnimalClaims",claims);
            n.putInt("AftermathTicks", aftermathTicks); n.putBoolean("ProcessionStarted", processionStarted); n.put("Procession", uuids(procession)); n.put("Livestock", uuids(livestock));
            n.put("Victims", uuids(victims)); n.put("Killed", uuids(killed)); n.putLongArray("Fire", fire.stream().mapToLong(Long::longValue).toArray()); return n;
        }
        public static Campaign load(NbtCompound n) {
            Campaign c = new Campaign(); c.raidId=n.getInt("Raid"); c.dimension=n.getString("Dimension"); c.center=BlockPos.fromLong(n.getLong("Center"));
            c.retreat=n.getBoolean("Retreat");c.stage=n.getInt("Stage");c.stageTicks=n.getInt("StageTicks");c.exit=n.contains("Exit")?BlockPos.fromLong(n.getLong("Exit")):null;
            NbtCompound claims=n.getCompound("AnimalClaims");for(String key:claims.getKeys())try{c.animalClaims.put(UUID.fromString(key),claims.getUuid(key));}catch(IllegalArgumentException ignored){}
            c.aftermathTicks=n.getInt("AftermathTicks"); c.processionStarted=n.getBoolean("ProcessionStarted"); readUuids(n.getList("Procession", NbtElement.INT_ARRAY_TYPE),c.procession); readUuids(n.getList("Livestock", NbtElement.INT_ARRAY_TYPE),c.livestock);
            c.radius=n.getInt("Radius"); c.failed=n.getBoolean("Failed"); c.rewarded=n.getBoolean("Rewarded"); c.stopped=n.getBoolean("Stopped");
            readUuids(n.getList("Victims", NbtElement.INT_ARRAY_TYPE), c.victims); readUuids(n.getList("Killed", NbtElement.INT_ARRAY_TYPE), c.killed);
            for(long p:n.getLongArray("Fire")) c.fire.add(p); return c;
        }
    }
    static NbtList uuids(Collection<UUID> ids) { NbtList list=new NbtList(); for(UUID id:ids) list.add(NbtHelper.fromUuid(id)); return list; }
    static void readUuids(NbtList list, Set<UUID> ids) { for(NbtElement e:list) ids.add(NbtHelper.toUuid(e)); }
    @Override public NbtCompound writeNbt(NbtCompound n) {
        NbtCompound fires=new NbtCompound();raidFires.forEach((dimension,positions)->fires.putLongArray(dimension,positions.stream().mapToLong(Long::longValue).toArray()));n.put("RaidFires",fires);
        NbtCompound cleanup=new NbtCompound();scaffoldCleanup.forEach((dimension,positions)->cleanup.putLongArray(dimension,positions.stream().mapToLong(Long::longValue).toArray()));n.put("ScaffoldCleanup",cleanup);
        n.putInt("Materials",materials); n.putInt("Kills",villagerKills); n.putInt("Passive",passivePopulation); n.putInt("GrantedPopulation",grantedPopulation); n.putInt("Growth",growthTicks); n.putInt("MaterialsTicks",materialsTicks);
        n.putBoolean("DefensiveRaid",defensiveRaid);n.putString("SelectedRaid",selectedRaid.name());
        NbtCompound t=new NbtCompound(); templates.forEach((k,v)->t.put(k.name(),v.save())); n.put("Templates",t);
        NbtList b=new NbtList(),a=new NbtList(),c=new NbtList(); buildings.forEach(v->b.add(v.save())); areas.forEach(v->a.add(v.save())); campaigns.forEach(v->c.add(v.save()));
        n.put("Buildings",b); n.put("Areas",a); n.put("Campaigns",c); return n;
    }
    public static RtsState load(NbtCompound n) {
        RtsState s=new RtsState(); s.materials=n.getInt("Materials"); s.villagerKills=n.getInt("Kills"); s.passivePopulation=n.getInt("Passive"); s.grantedPopulation=n.getInt("GrantedPopulation"); s.growthTicks=n.getInt("Growth"); s.materialsTicks=Math.max(0,n.getInt("MaterialsTicks"));
        NbtCompound cleanup=n.getCompound("ScaffoldCleanup");for(String dimension:cleanup.getKeys()){Set<Long> positions=new HashSet<>();for(long pos:cleanup.getLongArray(dimension))positions.add(pos);s.scaffoldCleanup.put(dimension,positions);}
        NbtCompound fires=n.getCompound("RaidFires");for(String dimension:fires.getKeys()){Set<Long> positions=new HashSet<>();for(long pos:fires.getLongArray(dimension))positions.add(pos);s.raidFires.put(dimension,positions);}
        s.defensiveRaid=n.getBoolean("DefensiveRaid");
        if(n.contains("SelectedRaid")) s.selectedRaid=RaidOption.valueOf(n.getString("SelectedRaid"));
        NbtCompound t=n.getCompound("Templates"); for(String k:t.getKeys()) s.templates.put(BuildingKind.valueOf(k),RtsTemplate.load(t.getCompound(k)));
        for(NbtElement e:n.getList("Buildings",NbtElement.COMPOUND_TYPE)) s.buildings.add(Construction.load((NbtCompound)e));
        for(NbtElement e:n.getList("Areas",NbtElement.COMPOUND_TYPE)) s.areas.add(Settlement.load((NbtCompound)e));
        for(NbtElement e:n.getList("Campaigns",NbtElement.COMPOUND_TYPE)) s.campaigns.add(Campaign.load((NbtCompound)e)); return s;
    }
}
