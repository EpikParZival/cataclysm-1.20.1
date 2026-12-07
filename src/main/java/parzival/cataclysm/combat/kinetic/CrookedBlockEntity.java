package parzival.cataclysm.combat.kinetic;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

/**
 * What a {@link CrookedBlock} was, and how it is crooked: pushed by {@link #offset}, tilted by {@link #tilt}
 * (degrees about x, y and z), since when, and until when ({@code -1} for good). Saved with the world and
 * sent to the clients, which draw it.
 */
public class CrookedBlockEntity extends BlockEntity {

    private BlockState original = Blocks.STONE.getDefaultState();
    private Vec3d offset = Vec3d.ZERO;
    private float tiltX;
    private float tiltY;
    private float tiltZ;
    private float roarSlopeX,roarSlopeZ;
    public float roarSlopeX(){return roarSlopeX;}
    public float roarSlopeZ(){return roarSlopeZ;}
    private void updateSlopes(){
        roarSlopeX=(float)Math.tan(Math.toRadians(tiltZ));
        roarSlopeZ=(float)-Math.tan(Math.toRadians(tiltX));
    }
    public static final int ROAR_RISE_TICKS=12;
    private boolean roarDent;
    private boolean roarStructure;
    private boolean wallImpact;
    public boolean isWallImpact(){return wallImpact;}
    private int frontClaims;
    private boolean scheduledRecovery;
    private long committedEnd;
    private long since;
    private long until = -1L;

    public CrookedBlockEntity(BlockPos pos, BlockState state) {
        super(KineticBlocks.CROOKED_ENTITY, pos, state);
    }

    public BlockState original() {
        return original;
    }

    public Vec3d offset() {
        return offset;
    }

    public float tiltX() {
        return tiltX;
    }

    public float tiltY() {
        return tiltY;
    }

    public float tiltZ() {
        return tiltZ;
    }

    public long since() {
        return since;
    }

    public long until() {
        return until;
    }

    public boolean isRoarDent() { return roarDent; }

    public boolean isRoarStructure() { return roarDent && roarStructure; }

    /** A non-final wave uses a finite saved expiry as a fallback across unloads and stops. */
    void claimRoar() {frontClaims++;}
    public void finishRoar(long end){
        if(!roarDent)return;
        committedEnd=Math.max(committedEnd,end);
        if(frontClaims>0)frontClaims--;
        scheduledRecovery=true;
        if(frontClaims==0)until=committedEnd;
        else until=Math.max(until,committedEnd);
        markDirty();
    }
    /** Server collision and the client use the same easing, including the final rise. */
    public double roarFraction(double now){
        double in=MathHelper.clamp((now-since)/1.5,0,1);
        double out=MathHelper.clamp((until-now)/ROAR_RISE_TICKS,0,1);
        return in*out*out*(3-2*out);
    }
    public double roarTop(double now){return MathHelper.clamp(1+offset.y*roarFraction(now),0,1);}

    /** Compact tracked-chunk snapshots use the same presentation as ordinary kinetic dents. */
    public void setRoarPresentation(BlockState surface,double depth,float pitch,float roll,long started,long expires) {
        this.original=surface;this.offset=new Vec3d(0,-depth,0);
        tiltX=pitch;tiltY=0;tiltZ=roll;updateSlopes();since=started;until=expires;roarDent=true;roarStructure=depth==0;
        if(world!=null && !world.isClient)markDirty();
    }

    public void setRoarStructure(BlockState surface,Vec3d push,float pitch,float roll,long started,long expires) {
        setRoarPresentation(surface,0,pitch,roll,started,expires);
        offset=push;
    }

    /** It is {@code original}, knocked as {@link CrookedBlock#crook} says. */
    void become(BlockState original, Vec3d offset, float tilt, long until, Random random) {
        this.original = original;
        this.offset = offset;
        this.tiltX = (random.nextFloat() * 2.0F - 1.0F) * tilt;
        this.tiltY = (random.nextFloat() * 2.0F - 1.0F) * tilt;
        this.tiltZ = (random.nextFloat() * 2.0F - 1.0F) * tilt;
        this.since = world != null ? world.getTime() : 0L;
        this.until = until;
        changed();
    }

    void wallImpact(BlockState state, Vec3d inward, long end, Random random) {
        if(wallImpact && offset.dotProduct(inward)>0 && offset.lengthSquared()>inward.lengthSquared())inward=offset;
        wallImpact=true;
        roarDent=false;
        frontClaims=0;
        scheduledRecovery=false;
        become(state,inward,(float)(2+9*inward.length()),end,random);
    }

    /** Struck again: deeper (up to half a block), more tilted, and as lasting as the harder of the two. */
    void strike(Vec3d more, float tilt, long until) {
        roarDent=false; // A conventional impact takes back the normal renderer and update stream.
        Vec3d deeper = offset.add(more.multiply(0.5D));
        if (deeper.length() > 0.5D) deeper = deeper.normalize().multiply(0.5D);
        this.offset = deeper;
        this.tiltX = MathHelper.clamp(tiltX * 1.3F, -15.0F, 15.0F);
        this.tiltZ = MathHelper.clamp(tiltZ * 1.3F, -15.0F, 15.0F);
        if (this.until >= 0L) this.until = until < 0L ? -1L : Math.max(this.until, until);
        changed();
    }

    public boolean readyToRise(long now,long deadline){
        return roarDent && !isRemoved() && frontClaims==0 && until==deadline && now>until-ROAR_RISE_TICKS;
    }
    /** Used by a chunk-wide query and the chunk reload fallback. This also handles a missed rise. */
    public static void raiseEntity(World world,net.minecraft.entity.Entity entity,double surfaceY){
        var box=entity.getBoundingBox();
        double lift=surfaceY-box.minY;
        if(lift<=.000001 || entity.noClip || entity.hasVehicle())return;
        // SELF movement is ignored by some entities and a normal collision sweep intersects
        // the floor now occupying the feet. Only the space *above* the head needs to be clear.
        var headroom=new net.minecraft.util.math.Box(box.minX+.00001,box.maxY,box.minZ+.00001,box.maxX-.00001,box.maxY+lift,box.maxZ-.00001);
        if(!world.getBlockCollisions(entity,headroom).iterator().hasNext()){
            entity.setPosition(entity.getX(),entity.getY()+lift,entity.getZ());
            entity.fallDistance=0;
        }
    }
    private void recoverUnscheduled(long now){
        if(isRoarStructure() || !readyToRise(now,until) || world==null)return;
        double y=pos.getY(),top=y+roarTop(now);
        var layer=new net.minecraft.util.math.Box(pos.getX()+.00001,y-.055,pos.getZ()+.00001,
            pos.getX()+.99999,top+.00001,pos.getZ()+.99999);
        for(var e:world.getOtherEntities(null,layer,e->!e.noClip && !e.hasVehicle() && e.getBoundingBox().minY>=y-.055))
            raiseEntity(world,e,top);
    }
    public void restoreRoarIfExpired(long now){
        if(roarDent && frontClaims==0 && until>=0 && now>=until && world!=null && !isRemoved())
            world.setBlockState(pos,original,Block.NOTIFY_LISTENERS | (isRoarStructure() ? Block.FORCE_STATE : 0));
    }
    /** After a reload the saved finite deadline still restores the block without an active wave. */
    void serverTick(){
        if(world==null || until<0L)return;
        long now=world.getTime();
        if(roarDent){
            if(frontClaims>0){if(until-now<40){until=now+240;markDirty();}return;}
            if(scheduledRecovery)return; // The per-chunk pass raises occupants before restoring ANY floor blocks.
            recoverUnscheduled(now);
            restoreRoarIfExpired(now);
        }else if(now>=until)world.setBlockState(pos,original,wallImpact ? Block.NOTIFY_LISTENERS | Block.FORCE_STATE : Block.NOTIFY_ALL);
    }

    private void changed() {
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_ALL);
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        if(roarDent)nbt.putBoolean("RoarDent",true);
        if(isRoarStructure())nbt.putBoolean("RoarStructure",true);
        if(wallImpact)nbt.putBoolean("WallImpact",true);
        nbt.put("Original", NbtHelper.fromBlockState(original));
        nbt.putDouble("OffsetX", offset.x);
        nbt.putDouble("OffsetY", offset.y);
        nbt.putDouble("OffsetZ", offset.z);
        nbt.putFloat("TiltX", tiltX);
        nbt.putFloat("TiltY", tiltY);
        nbt.putFloat("TiltZ", tiltZ);
        nbt.putLong("Since", since);
        nbt.putLong("Until", until);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        if (nbt.contains("Original")) original = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), nbt.getCompound("Original"));
        offset = new Vec3d(nbt.getDouble("OffsetX"), nbt.getDouble("OffsetY"), nbt.getDouble("OffsetZ"));
        tiltX = nbt.getFloat("TiltX");
        tiltY = nbt.getFloat("TiltY");
        tiltZ = nbt.getFloat("TiltZ");
        wallImpact = nbt.getBoolean("WallImpact");
        roarDent = nbt.getBoolean("RoarDent");
        roarStructure = nbt.getBoolean("RoarStructure") || (roarDent && offset.y==0);
        updateSlopes();
        frontClaims=0;scheduledRecovery=false;
        since = nbt.getLong("Since");
        until = nbt.contains("Until") ? nbt.getLong("Until") : -1L;
        committedEnd=roarDent?until:0L;
    }

    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return roarDent ? null : BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return createNbt();
    }
}
