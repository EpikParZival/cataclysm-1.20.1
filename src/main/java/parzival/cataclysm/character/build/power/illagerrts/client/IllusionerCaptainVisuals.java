package parzival.cataclysm.character.build.power.illagerrts.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.util.math.Box;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import parzival.cataclysm.character.build.power.illagerrts.raid.CaptainArrowEntity;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallVolley;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryStrokes;
import parzival.cataclysm.compat.IrisCompat;
import parzival.cataclysm.index.CataclysmEntities;

import static parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain.*;

public final class IllusionerCaptainVisuals {
    private static final RenderLayer FISSURE_DEPTH = layer("cataclysm:fissure_bed", false, false);
    private static final RenderLayer FISSURE_DEPTH_SHADER_PACK = layer("cataclysm:fissure_bed_shader", false, true);
    private static final StarfallFissureVisuals.Frame fissureFrame = new StarfallFissureVisuals.Frame();
    private static final StarfallInscriptions inscriptions = new StarfallInscriptions();
    private static final RenderLayer LIGHT = layer("cataclysm:captain_light", true, false);
    private static final RenderLayer LIGHT_SHADER_PACK = layer("cataclysm:captain_light_shader", true, true);
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private record Ward(int target, long release, Vec3d from, Vec3d direction) {}
    private static final Map<Integer, Ward> wards = new HashMap<>();
    private static final Map<Integer, Domain> domains = new HashMap<>();
    private static final List<CaptainArrowEntity> arrows = new ArrayList<>();
    private static final List<Burst> bursts = new ArrayList<>();
    private static ClientWorld activeWorld;
    private static final Color TRAIL_START = new Color(130, 224, 255), TRAIL_END = new Color(34, 63, 238);
    /** His Sorcery colours, as his beam and duel are drawn in ({@code IllusionerCounterClash.COLOURS}). */
    private static final int CAPTAIN = 0x398DFF, CAPTAIN_LIGHT = 0xCBF8FF;
    private static final Vec3d INNER_RING = new Vec3d(1, 0.3, 0.4).normalize(), OUTER_RING = new Vec3d(0.3, -0.5, 1).normalize();

    private IllusionerCaptainVisuals() {}

    private static RenderLayer layer(String name, boolean additive, boolean shaderPack) {
        // Use the same eyes-program fallback as Sorcery when Iris supplies a shader pack.
        var phases = RenderLayer.MultiPhaseParameters.builder()
                .program(shaderPack ? RenderPhase.EYES_PROGRAM : RenderPhase.LIGHTNING_PROGRAM)
                .transparency(additive ? RenderPhase.LIGHTNING_TRANSPARENCY : RenderPhase.TRANSLUCENT_TRANSPARENCY)
                .cull(RenderPhase.DISABLE_CULLING).writeMaskState(RenderPhase.COLOR_MASK);
        if (shaderPack) {
            phases.texture(new RenderPhase.Texture(new Identifier("minecraft", "textures/misc/white.png"), false, false))
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP);
        }
        var format = shaderPack ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : VertexFormats.POSITION_COLOR;
        return RenderLayer.of(name, format, VertexFormat.DrawMode.QUADS, 16384, false, false, phases.build(false));
    }

    private record Burst(Vec3d at, long born, boolean large) {}
    static final class Domain {
        final Vec3d origin;
        /** The age {@link StarfallMoments} last saw it at (NaN before it has), and whether it saw the recall begin. */
        double seenAge = Double.NaN;
        boolean released;
        final StarfallVolley.Bow[] bows = new StarfallVolley.Bow[BOWS];
        StarfallFissureVisuals.Trace[] fissures = StarfallFissureVisuals.EMPTY;
        Vec3d aim;
        long started, recalledAt=-1;
        int soulSequence;
        double recallRadius, recallAge;
        final int casterId;
        final StarfallDomainSurface surface;
        void recall(long now, double castingAge) {
            if (recalledAt >= 0) return;
            recalledAt=now;
            recallAge=Math.min(RELEASE-.01, Math.max(0,castingAge));
            recallRadius=StarfallDomainSurface.wave(recallAge);
        }
        double progress(double time) { return recalledAt<0?0:MathHelper.clamp((time-recalledAt)/DOMAIN_RECALL,0,1); }
        double radius(double time) {
            return recalledAt<0?StarfallDomainSurface.wave(time-started):recallRadius*(1-StarfallRecall.smooth(progress(time)));
        }
        Vec3d chest(ClientWorld world,float delta) {
            var caster=world.getEntityById(casterId);
            return caster!=null?caster.getLerpedPos(delta).add(0,caster.getHeight()*.64,0):origin.add(0,1.3,0);
        }
        double shift(double diff,double t){return MathHelper.clamp(diff,-7,7)*StarfallRecall.smooth(t);}
        Domain(int casterId,Vec3d origin, Vec3d aim, long started) {
            this.casterId=casterId;
            soulSequence=(casterId*67)&4095;
            this.origin = origin;
            this.aim = aim;
            this.started = started;
            surface = new StarfallDomainSurface(origin);
        }
    }

    public static void register() {
        StarfallDomainMaterial.register();
        StarfallLastStandVisuals.register();
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> chunkChanged(world, chunk.getPos().x, chunk.getPos().z));
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> chunkChanged(world, chunk.getPos().x, chunk.getPos().z));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> switchWorld(null));
        ClientTickEvents.END_CLIENT_TICK.register(client -> switchWorld(client.world));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> switchWorld(null));
        EntityRendererRegistry.register(CataclysmEntities.CAPTAIN_ARROW, EmptyEntityRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(WARD_PACKET, (client, handler, buffer, sender) -> {
            int id = buffer.readVarInt(), target = buffer.readVarInt();
            long release = buffer.readVarLong();
            client.execute(() -> {
                if (client.world == null) return;
                switchWorld(client.world);
                long now=client.world.getTime(); var old=wards.get(id);
                if (target<=0 && (release>0 || target<0)) {
                    var caster=client.world.getEntityById(id);
                    if (caster == null) {wards.remove(id);return;}
                    Vec3d grip=wardPosition(caster.getPos(),caster.getHeight(),release>0?release:now,id);
                    var marked=old!=null&&old.target()>0?client.world.getEntityById(old.target()):null;
                    Vec3d forward=marked!=null?marked.getBoundingBox().getCenter().subtract(grip).normalize():Vec3d.fromPolar(-3,caster.getYaw());
                    if (target<0 && old!=null && old.from()!=null) {
                        wards.put(id,new Ward(-1,old.release(),old.from(),old.direction()));
                    } else wards.put(id,new Ward(target,release>0?release:now,grip,forward));
                } else if (target>0 || old==null || old.from()==null || now-old.release()>WARD_RECALL+WARD_REFORM+3) {
                    wards.put(id,new Ward(target,release,null,null));
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(DOMAIN_PACKET, (client, handler, buffer, sender) -> {
            int id = buffer.readVarInt(), age = buffer.readVarInt();
            Vec3d origin = vector(buffer), aim = vector(buffer);
            var volleyUpdates = StarfallVolley.readUpdates(buffer);
            var fissures = StarfallFissures.readSnapshot(buffer, origin);
            client.execute(() -> {
                if (client.world == null) return;
                switchWorld(client.world);
                if (age >= RELEASE) {
                    var existing=domains.get(id);
                    if (existing!=null) {
                        existing.aim=aim;
                        existing.recall(client.world.getTime(),age==RELEASE?RELEASE:client.world.getTime()-existing.started);
                    }
                    return;
                }
                // Commands can start a new cast while the previous cast is still retracting.
                var previous = domains.get(id);
                if (previous != null && previous.recalledAt >= 0) {
                    // Only a fresh cast/observer snapshot includes its fissure plan (even an empty plan).
                    if (fissures == null) return;
                    domains.remove(id);
                }
                Domain domain = domains.computeIfAbsent(id, key -> {
                    Domain fresh = new Domain(id, origin, aim, client.world.getTime() - age);
                    StarfallDomainAudio.start(origin, () -> domains.get(id) == fresh && fresh.recalledAt<0 && client.world != null
                            ? (int) (client.world.getTime() - fresh.started) : END);
                    return fresh;
                });
                volleyUpdates.applyTo(domain.bows);
                if (fissures != null) domain.fissures = StarfallFissureVisuals.prepare(fissures);
                domain.aim = aim;
                // Late snapshots may advance the cast but must never resurrect a bow that already fired.
                domain.started = Math.min(domain.started, client.world.getTime() - age);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(BURST_PACKET, (client, handler, buffer, sender) -> {
            Vec3d at = vector(buffer);
            boolean large = buffer.readBoolean();
            client.execute(() -> {
                if (client.world == null) return;
                switchWorld(client.world);
                Vec3d eye = client.gameRenderer.getCamera().getPos();
                if (eye.squaredDistanceTo(at) > 80 * 80) return;
                // Keep larger impacts in preference to ordinary arrows when several captains fire together.
                if (bursts.size() >= 12) {
                    int replace = -1;
                    for (int i = 0; i < bursts.size(); i++) if (!bursts.get(i).large()) { replace = i; break; }
                    if (replace < 0 && !large) return;
                    bursts.remove(Math.max(0, replace));
                }
                bursts.add(new Burst(at, client.world.getTime(), large));
                StarfallArmory.impact(client.world, at, large, 0);
                // Sorcery's impact over his own (2026-12-08): a flash, and rings thrown off flat along the ground.
                SorceryStrokes.flash(at, CAPTAIN_LIGHT, large ? 7 : 3, large ? 2.8F : 0.9F);
                SorceryStrokes.ring(at.add(0, 0.05, 0), UP, CAPTAIN, large ? 2.6F : 0.8F);
                if (large) {
                    SorceryStrokes.ring(at.add(0, 0.05, 0), UP, CAPTAIN_LIGHT, 2, 3.8F);
                    SorceryStrokes.wave(at.add(0, 0.05, 0), UP, CAPTAIN, 14.0F, (float) BURST_RADIUS);
                    // The great arrow's landing, further (2026-12-08: "make it awsome"): a burst flung out, a column of
                    // light, and lightning thrown out along the ground to the edge of its blast.
                    SorceryStrokes.burstOut(at.add(0, 0.6, 0), (float) BURST_RADIUS, CAPTAIN, CAPTAIN_LIGHT);
                    SorceryStrokes.pillar(at, CAPTAIN_LIGHT, 0);
                    for (int i = 0; i < 6; i++) {
                        double angle = i * Math.PI / 3 + client.world.random.nextDouble() * 0.6;
                        Vec3d to = at.add(Math.cos(angle) * BURST_RADIUS, 0.1, Math.sin(angle) * BURST_RADIUS);
                        SorceryStrokes.strike(at.add(0, 0.3, 0), to, i % 2 == 0 ? CAPTAIN : CAPTAIN_LIGHT, i / 2);
                    }
                } else {
                    SorceryStrokes.burst(at.add(0, 0.2, 0), CAPTAIN_LIGHT, 6, 0.16);
                }
            });
        });
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            switchWorld(world);
            if (entity instanceof CaptainArrowEntity arrow) arrows.add(arrow);
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (world != activeWorld) return;
            if (entity instanceof CaptainArrowEntity arrow) arrows.remove(arrow);
            if (entity instanceof net.minecraft.entity.mob.IllusionerEntity) { removeDomain(entity.getId()); wards.remove(entity.getId()); }
        });
        ClientTickEvents.END_WORLD_TICK.register(world -> {
            switchWorld(world);
            Vec3d eye = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
            domains.values().removeIf(domain -> {
                if (domain.recalledAt<0 && world.getTime()-domain.started>=RELEASE) domain.recall(world.getTime(), RELEASE);
                // Its great moments in Sorcery's strokes, the last of them on the tick it is gone (2026-12-08).
                StarfallMoments.tick(world, domain, eye);
                if (domain.recalledAt<0 || world.getTime()-domain.recalledAt<=DOMAIN_RECALL) return false;
                domain.surface.close();
                return true;
            });
            wards.values().removeIf(w -> w.target()<0 && world.getTime()-w.release()>WARD_RECALL);
            for (Domain domain : domains.values()) if(domain.recalledAt<0)domain.surface.tick(world, domains.size()+StarfallLastStandVisuals.surfaceCount());
            bursts.removeIf(burst -> world.getTime() - burst.born() > (burst.large() ? 36 : 10));
            for (Burst burst : bursts) {
                if (!burst.large()) continue;
                long age = world.getTime() - burst.born();
                if (age == 3 || age == 11) StarfallArmory.impact(world, burst.at(), true, age == 3 ? 1 : 2);
            }
            Vec3d camera = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
            emitDomainSouls(world,camera);
            // Motions and particles are local. Only the start/release of a draw needs a network update.
            for (var entry : wards.entrySet()) {
                var caster = world.getEntityById(entry.getKey());
                if (caster == null || !caster.isAlive() || (world.getTime() + caster.getId()) % 4 != 0) continue;
                double d2 = caster.squaredDistanceTo(camera);
                if (d2 > 48 * 48 || StarfallArmory.takeParticles(world, 1, d2) == 0) continue;
                double t = (world.getTime() + caster.getId() * 5) * 0.19;
                Vec3d spot = caster.getPos().add(0.65 * Math.cos(t), 0.30 + 1.65 * (0.5 + 0.5 * Math.sin(t * .44)), .65 * Math.sin(t));
                spark(world, spot, new Vec3d(-.020 * Math.sin(t), .032, .020 * Math.cos(t)), .17F, 13);
            }
            int trailBudget = 12;
            for (CaptainArrowEntity arrow : arrows) {
                double d2 = arrow.squaredDistanceTo(camera);
                if (trailBudget == 0) break;
                if (arrow.isRemoved() || d2 > 56 * 56 || arrow.age % (d2 > 32 * 32 ? 4 : 2) != 0) continue;
                int count = StarfallArmory.takeParticles(world, Math.min(trailBudget, arrow.finisher() ? 4 : 2), d2);
                trailBudget -= count;
                Vec3d velocity = arrow.getVelocity();
                for (int i = 0; i < count; i++) {
                    Vec3d at = arrow.getPos().subtract(velocity.multiply(i * 0.38));
                    spark(world, at, velocity.multiply(-0.02), arrow.finisher() ? 0.65F : 0.22F, 13);
                }
            }
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(IllusionerCaptainVisuals::renderPortal);
        WorldRenderEvents.LAST.register(IllusionerCaptainVisuals::render);
    }

    static int domainCount() { return domains.size(); }

    private static void emitDomainSouls(ClientWorld world,Vec3d eye) {
        if(domains.isEmpty())return;
        var client=MinecraftClient.getInstance();
        var quality=client.options.getParticles().getValue();
        long now=world.getTime();
        int cap, period;
        switch(quality) {
            case MINIMAL -> {cap=1;period=4;}
            case DECREASED -> {cap=3;period=2;}
            default -> {cap=5;period=1;}
        }
        if(Math.floorMod(now,period)!=0)return;
        // A rotating first domain lets different simultaneous spells share the same fixed budget.
        int total=domains.size(),start=Math.floorMod(now/period,total),i=0;
        int tried=0,painted=0;
        for(int pass=0;pass<(start==0?1:2);pass++){
            i=0;
            for(var d:domains.values()){
                int order=i++;
                if((pass==0&&order<start)||(pass==1&&order>=start))continue;
                double age=now-d.started;
                if(d.recalledAt>=0||age<OPEN+1||age>=RELEASE||eye.squaredDistanceTo(d.origin)>80*80)continue;
                double radius=d.radius(now)-.20;
                if(radius<.3)continue;
                boolean distant=eye.squaredDistanceTo(d.origin)>48*48;
                int limit=distant?1:Math.min(cap,quality==net.minecraft.client.option.ParticlesMode.ALL?3:2);
                for(int attempt=0,emitted=0;attempt<limit+2 && emitted<limit;attempt++){
                    if(++tried>cap*3||painted>=cap)return;
                    int sequence=++d.soulSequence;
                    // Independent low-discrepancy radial and angular sequences cover the whole open disk.
                    double ring=sequence*.7548776662466927, turn=sequence*.5698402909980532;
                    double r=radius*Math.sqrt(ring-Math.floor(ring)),angle=(turn-Math.floor(turn))*Math.PI*2;
                    double x=d.origin.x+Math.cos(angle)*r,z=d.origin.z+Math.sin(angle)*r;
                    Vec3d foot=d.surface.soulFoot(world,x,z);
                    if(foot==null||eye.squaredDistanceTo(foot)>63*63)continue;
                    boolean flame=(sequence&7)==0;
                    var effect=flame?net.minecraft.particle.ParticleTypes.SOUL_FIRE_FLAME:net.minecraft.particle.ParticleTypes.SOUL;
                    double lift=flame?.062:.073+((sequence>>>1)&3)*.008;
                    var particle=client.particleManager.addParticle(effect,foot.x,foot.y,foot.z,0,lift,0);
                    if(particle!=null){
                        particle.setVelocity(0,lift,0);
                        particle.setMaxAge(flame?19:25+(sequence&7));
                        particle.scale(flame?1.24F:1.75F);
                        emitted++;painted++;
                    }
                }
            }
        }
    }

    private static void removeDomain(int id) {
        Domain domain = domains.remove(id);
        if (domain != null) domain.surface.close();
    }

    /** Called only for a block-state change that Minecraft also considers for rerendering. */
    public static void blockChanged(ClientWorld world, BlockPos pos) {
        StarfallLastStandVisuals.blockChanged(world,pos);
        if (world != activeWorld || domains.isEmpty()) return;
        for (Domain domain : domains.values()) domain.surface.blockChanged(pos);
    }

    private static void chunkChanged(ClientWorld world, int x, int z) {
        StarfallLastStandVisuals.chunkChanged(world,x,z);
        if (world != activeWorld || domains.isEmpty()) return;
        for (Domain domain : domains.values()) domain.surface.chunkChanged(x, z);
    }

    private static void switchWorld(ClientWorld world) {
        StarfallLastStandVisuals.setWorld(world);
        if (world == activeWorld) return;
        activeWorld = world;
        fissureFrame.reset();
        for (Domain domain : domains.values()) domain.surface.close();
        domains.clear();
        wards.clear();
        arrows.clear();
        bursts.clear();
    }

    private static Vec3d vector(PacketByteBuf buffer) {
        return new Vec3d(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    /**
     * One of his sparks (his arrows' trails, the motes round his ward bow): a Sorcery bit in his colours (2026-12-08,
     * of a soft star), white-hot at first, {@code size} blocks of the old star making it a few pixels across.
     */
    private static void spark(ClientWorld world, Vec3d at, Vec3d motion, float size, int life) {
        int colour = world.random.nextInt(3) == 0 ? CAPTAIN_LIGHT : CAPTAIN;
        SorceryStrokes.bit(at, motion, colour, 0.0F, life, Math.max(1.0F, size * 6.0F), 0.75F, 0.9F, -1);
    }

    // Draw the opaque starfield before mobs, glass and translucent particle trails write their depth.
    private static void renderPortal(WorldRenderContext context) {
        if (context.world() != activeWorld || domains.isEmpty() || IrisCompat.renderingShadowPass()) return;
        Vec3d eye = context.camera().getPos();
        double time = context.world().getTime() + context.tickDelta();
        var previousShader = RenderSystem.getShader();
        int previousTexture = RenderSystem.getShaderTexture(0);
        Matrix4f view = null;
        try {
            for (Domain domain : domains.values()) {
                double age = time - domain.started;
                float radius=(float)domain.radius(time);
                if (radius<.05F || !domain.surface.visible(context.frustum())) continue;
                if (view == null) {
                    view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.matrixStack().peek().getPositionMatrix());
                    // BEFORE_ENTITIES is immediately after vanilla's opaque terrain layers. They leave
                    // blending off, culling on and depth writes on. Bracket depth testing just as they do.
                    DOMAIN_DEPTH.startDrawing();
                    StarfallDomainMaterial.bind();
                }
                double t=domain.progress(time);
                Vec3d to=t>0?domain.chest(context.world(),context.tickDelta()):domain.origin;
                domain.surface.drawPortal(view,context.projectionMatrix(),eye,radius,
                        domain.shift(to.x-domain.origin.x,t),domain.shift(to.z-domain.origin.z,t));
            }
        } finally {
            if (view != null) {
                VertexBuffer.unbind();
                DOMAIN_DEPTH.endDrawing();
                StarfallDomainMaterial.unbind();
                RenderSystem.setShaderTexture(0, previousTexture);
                if (previousShader != null) RenderSystem.setShader(() -> previousShader);
            }
        }
    }

    private static final RenderPhase DOMAIN_DEPTH = RenderPhase.LEQUAL_DEPTH_TEST;

    private static void render(WorldRenderContext context) {
        if (context.world() != activeWorld || (domains.isEmpty() && arrows.isEmpty() && bursts.isEmpty() && wards.isEmpty() && !StarfallLastStandVisuals.active())
                || IrisCompat.renderingShadowPass()) return;
        LateWorldDraw.prepareDepth();
        var immediate = LateWorldDraw.consumers();
        Vec3d eye = context.camera().getPos();
        Matrix4f matrix = context.matrixStack().peek().getPositionMatrix();
        double time = context.world().getTime() + context.tickDelta();

        boolean shaderPack = IrisCompat.shaderPackInUse();
        fissureFrame.reset();
        for (Domain domain : domains.values()) {
            double age=time-domain.started;
            if (domain.recalledAt<0 && age >= OPEN && age < RELEASE) fissureFrame.offer(domain.fissures, age, eye, context.frustum());
        }
        if (!fissureFrame.empty()) {
            RenderLayer bedLayer = shaderPack ? FISSURE_DEPTH_SHADER_PACK : FISSURE_DEPTH;
            var bed = new Geometry(immediate.getBuffer(bedLayer),matrix,eye,shaderPack,context.frustum());
            fissureFrame.draw(bed, true);
            immediate.draw(bedLayer);
        }
        RenderLayer lightLayer = shaderPack ? LIGHT_SHADER_PACK : LIGHT;
        var light = new Geometry(immediate.getBuffer(lightLayer), matrix, eye, shaderPack, context.frustum());
        fissureFrame.draw(light, false);
        inscriptions.reset();
        StarfallLastStandVisuals.draw(light,time);
        for (Domain domain : domains.values()) {
            double age = time - domain.started;
            if (domain.recalledAt>=0) {
                double t=domain.progress(time),r=domain.radius(time);
                Vec3d chest=domain.chest(context.world(),context.tickDelta());
                double dx=domain.shift(chest.x-domain.origin.x,t),dz=domain.shift(chest.z-domain.origin.z,t);
                if(domain.recallAge>=OPEN)
                    inscriptions.domain(light,domain.origin.add(dx,(chest.y-domain.origin.y)*StarfallRecall.smooth(t),dz),
                            r,age,domain.casterId,(float)(1-StarfallRecall.smooth(t)));
                boolean visible=domain.surface.visible(context.frustum());
                if (visible && r>.05) {
                    domain.surface.drawCircles(light,Math.max(OPEN+12,domain.recallAge),r,dx,dz,(float)Math.min(1,(1-t)*4));
                    if(light.accents++<7) StarfallRecall.currents(light,domain.surface,chest,r,dx,dz,t);
                }
                if (domain.recallAge>=CHARGE && t<.88) {
                    Vec3d from=greatbowPosition(domain.origin,domain.aim), dir=domain.aim.subtract(from).normalize();
                    if ((visible || light.visible(chest,4,82)) && light.greatbows++<6)
                        StarfallRecall.returnBow(light,from,chest,dir,t/.88,true,light.greatbows<=3);
                } else if (t>.78 && light.visible(chest,2,70)) StarfallRecall.settle(light,chest,(t-.78)/.22);
                continue;
            }
            if (age >= RELEASE) continue;
            if (age < OPEN) {
                if (age >= 0 && light.visible(domain.origin.add(0, 1, 0), 3, 80) && light.precharges++ < 8)
                    StarfallArmory.preCast(light, domain.origin, age / OPEN);
                continue;
            }
            double radius=domain.radius(time);
            inscriptions.domain(light,domain.origin,radius,age,domain.casterId,1);
            if (domain.surface.visible(context.frustum())) domain.surface.drawCircles(light,age,radius,0,0,1);
            drawDomain(light, domain, age);
        }
        int wardCount = 0;
        for (var entry : wards.entrySet()) {
            if (StarfallLastStandVisuals.age(entry.getKey(),activeWorld,context.tickDelta())>=0) continue;
            if (wardCount >= 12) break;
            if (!(context.world().getEntityById(entry.getKey()) instanceof net.minecraft.entity.mob.IllusionerEntity caster)
                    || !caster.isAlive()) continue;
            Vec3d grip = wardPosition(caster.getLerpedPos(context.tickDelta()), caster.getHeight(), time, caster.getId());
            inscriptions.halo(light,caster.getLerpedPos(context.tickDelta()).add(0,
                    caster.getHeight()+.90+.10*Math.sin(time*.046+caster.getId()),0),time,caster.getId());
            if (!light.visible(grip, 2.4, 76)) continue;
            wardCount++;
            Ward ward = entry.getValue();
            boolean detail = wardCount <= 6 && eye.squaredDistanceTo(grip) < 40 * 40;
            Vec3d chest=caster.getLerpedPos(context.tickDelta()).add(0,caster.getHeight()*.64,0);
            var target = ward.target() > 0 ? context.world().getEntityById(ward.target()) : null;
            boolean aiming = target != null && ward.release() >= time - 2;
            Vec3d forward = aiming ? target.getLerpedPos(context.tickDelta()).add(0, target.getHeight() * .5, 0).subtract(grip).normalize()
                    : Vec3d.fromPolar(-3, caster.getYaw(context.tickDelta()));
            if (forward.lengthSquared() < 0.5) forward = new Vec3d(0,0,1);
            double size=.94;
            if(ward.from()!=null){
                double elapsed=Math.max(0,time-ward.release());
                if(elapsed<WARD_RECALL){
                    StarfallRecall.returnBow(light,ward.from(),chest,ward.direction(),elapsed/WARD_RECALL,false,detail);
                    continue;
                }
                if(ward.target()<0)continue;
                double u=(elapsed-WARD_RECALL)/WARD_REFORM;
                if(u<1){
                    StarfallRecall.settle(light,chest,u);
                    double rise=StarfallRecall.smooth(u);
                    grip=chest.lerp(grip,rise);
                    size*=rise;
                    if(size<.04)continue;
                }
            }
            double pull = aiming ? MathHelper.clamp(1 - (ward.release() - time) / WARD_DRAW, 0, 1) : 0;
            StarfallArmory.bow(light, grip, forward, size, .08 + .92 * pull, .95F, false, detail);
            if (aiming) {
                Vec3d nock = StarfallArmory.nock(grip, forward, size, .08 + .92 * pull);
                Vec3d side=wardSide(forward);
                for(int lane=-1;lane<=1;lane++){
                    Vec3d dir=forward.add(side.multiply(lane*.105)).normalize();
                    Vec3d point=nock.add(side.multiply(lane*.26)).add(dir.multiply(.46));
                    StarfallArmory.arrow(light,point,dir,.64,.92F);
                }
                if (detail) StarfallArmory.flash(light, nock, .08 + .15 * pull, .65F);
            }
        }
        int arrowCount = 0;
        for (CaptainArrowEntity arrow : arrows) {
            if (arrowCount >= 24) break;
            if (arrow.isRemoved() || !light.visible(arrow.getPos(), arrow.finisher() ? 19 : 6, 90)) continue;
            arrowCount++;
            Vec3d point = new Vec3d(arrow.prevX, arrow.prevY, arrow.prevZ).lerp(arrow.getPos(), context.tickDelta());
            Vec3d direction = arrow.getVelocity().normalize();
            if (direction.lengthSquared() > 0) {
                double size = arrow.finisher() ? 3.65 : arrow.ward() ? .72 : 1.15;
                StarfallArmory.arrow(light, point, direction, size, 1);
                StarfallArrowTrail.draw(light,point,direction,arrow,context.tickDelta());
            }
        }
        int majorImpacts = 0;
        for (Burst burst : bursts) {
            if (!light.visible(burst.at(), burst.large() ? 9 : CaptainArrowEntity.SMALL_BURST_RADIUS + 0.1, burst.large() ? 86 : 56)) continue;
            double age = time - burst.born();
            float fade = (float) MathHelper.clamp(1 - age / (burst.large() ? 36 : 10), 0, 1);
            // The ordinary arrow's wave reaches the edge of its actual magic splash, then fades there.
            double spread = MathHelper.clamp(age / (burst.large() ? 12 : 5), 0, 1);
            double radius = (burst.large() ? BURST_RADIUS : CaptainArrowEntity.SMALL_BURST_RADIUS)
                    * (0.12 + 0.88 * (1 - (1 - spread) * (1 - spread)));
            light.ring(burst.at().add(0, 0.04, 0), UP, radius, burst.large() ? 0.22 : 0.075, fade);
            if (!burst.large() && age < 5) StarfallArmory.flash(light, burst.at(), 0.30 + 0.54 * (1 - spread), fade);
            if (burst.large() && ++majorImpacts <= 4) {
                light.ring(burst.at(), INNER_RING, radius * 0.72, 0.09, fade * 0.67F);
                light.ring(burst.at(), OUTER_RING, radius * 0.89, 0.11, fade * 0.60F);
                StarfallArmory.drawShards(light, burst.at(), age);
            }
        }
        immediate.draw(lightLayer);
        inscriptions.drawLetters(immediate,matrix,eye);
        StarfallLastStandVisuals.drawLetters(immediate,matrix,eye);
    }

    private static void drawDomain(Geometry geometry, Domain domain, double age) {
        for (int slot = 0; slot < BOWS; slot++) {
            StarfallVolley.Bow bow = domain.bows[slot];
            double sinceShot = age - (FIRST_ARROW + slot * SHOT_GAP);
            if (bow == null || sinceShot < -BOW_DRAW || sinceShot >= 3) continue;
            Vec3d point = bow.position();
            if (!geometry.visible(point, 4, 84)) continue;
            Vec3d direction = bow.aim().subtract(point).normalize();
            if (sinceShot >= 0) {
                if (geometry.accents++ < 7) StarfallArmory.releaseFlash(geometry, point, direction, sinceShot);
                continue;
            }
            if (geometry.bows >= 30) continue;
            float alpha = (float) MathHelper.clamp((sinceShot + BOW_DRAW + 1) / 4, 0, 1);
            boolean detailed = geometry.bows++ < 10 && geometry.eye.squaredDistanceTo(point) <= 32 * 32;
            double phase = MathHelper.clamp((sinceShot + BOW_DRAW) / BOW_DRAW, 0, 1);
            // Hold the final draw briefly. On the release tick only an independent muzzle flash remains.
            double lift = MathHelper.clamp((phase - 0.09) / 0.79, 0, 1);
            double pull = lift * lift * (3 - 2 * lift);
            double height = 1.36 + 0.20 * phase;
            StarfallArmory.bow(geometry, point, direction, height, pull, alpha, false, detailed);
            Vec3d nock = StarfallArmory.nock(point, direction, height, pull);
            double size = 1.15 * (0.14 + 0.86 * lift);
            StarfallArmory.arrow(geometry, nock.add(direction.multiply(size * 0.68)), direction, size, alpha);
            if (geometry.accents++ < 7)
                StarfallArmory.charge(geometry, nock, direction, height, phase, alpha, slot, detailed);
        }
        if (age < CHARGE || age >= RELEASE) return;
        Vec3d point = greatbowPosition(domain.origin, domain.aim);
        boolean bowVisible = geometry.visible(point, 7, 96) && geometry.greatbows++ < 6;
        Vec3d direction = domain.aim.subtract(point).normalize();
        double pull = MathHelper.clamp((age - CHARGE) / (RELEASE - CHARGE), 0, 1);
        float alpha = (float) MathHelper.clamp((age - CHARGE) / 9, 0, 1);
        double height = 3.25 + 0.85 * pull, size = 1.4 + 2.25 * pull;
        double draw = pull;
        if (bowVisible) {
            StarfallArmory.bow(geometry, point, direction, height, draw, alpha, true,
                    geometry.greatbows <= 3 && geometry.eye.squaredDistanceTo(point) <= 52 * 52);
            geometry.ring(point, direction, 2.9 + pull * 1.65, 0.10, alpha * 0.62F);
            if (geometry.greatbows <= 3)
                StarfallArmory.charge(geometry, StarfallArmory.nock(point, direction, height, draw),
                        direction, height, pull, alpha, -1, geometry.eye.squaredDistanceTo(point) <= 52 * 52);
        }
        if (age < RELEASE) {
            if (bowVisible) StarfallArmory.arrow(geometry, StarfallArmory.nock(point, direction, height, draw)
                    .add(direction.multiply(size * 0.68)), direction, size, alpha);
            if (age >= LOCK) {
                double rhythm = 0.56 + 0.30 * Math.sin(age * 0.74);
                geometry.glow(point, domain.aim, 0.065, (float) rhythm);
                geometry.ring(domain.aim, UP, BURST_RADIUS, 0.09, (float) rhythm);
            }
        }
    }

    /**
     * Emit camera-relative coordinates without the Vector4f allocated by VertexConsumer.vertex(matrix, ...). Lines are
     * drawn in pixels (2026-12-08: "it should resemble the minecrafty style. Like pixelate it"): squares of light on
     * the world's grid of sixteenths of a block, two or more across as the line is wide or far, facing the camera; a
     * line lying flat on the ground in tiles on it instead.
     */
    static final class Geometry {
        private static final double[] SIN = new double[64], COS = new double[64];
        static { for (int i = 0; i < 64; i++) { SIN[i] = Math.sin(i * Math.PI / 32); COS[i] = Math.cos(i * Math.PI / 32); } }
        /** One pixel of a block, and the most pixels one line is drawn in. */
        static final double PX = 1.0 / 16;
        private static final int MOST = 256;
        private final VertexConsumer buffer;
        private final Matrix4f m;
        private final Vec3d eye;
        private final boolean shaderPack;
        /** Writing to a position-colour-texture-light layer ({@link #textured}). */
        private boolean textured;
        private final Frustum frustum;
        /** The camera's right, up and forward, in the world, for pixels that face it. */
        private final double rx, ry, rz, ux, uy, uz, fx, fy, fz;
        private long lastPixel = Long.MIN_VALUE;
        /** The last pixel drawn: its centre, size and colour. */
        private double lastX = Double.NaN, lastY = Double.NaN, lastZ = Double.NaN, lastCell;
        private int lastRgb;
        private it.unimi.dsi.fastutil.longs.LongOpenHashSet tiles;
        int bows, greatbows, accents, precharges;

        Geometry(VertexConsumer buffer, Matrix4f m, Vec3d eye, boolean shaderPack, Frustum frustum) {
            this.buffer = buffer; this.m = m; this.eye = eye; this.shaderPack = shaderPack; this.frustum = frustum;
            double r = Math.sqrt(m.m00()*m.m00() + m.m10()*m.m10() + m.m20()*m.m20());
            double u = Math.sqrt(m.m01()*m.m01() + m.m11()*m.m11() + m.m21()*m.m21());
            if (r < 1e-6) r = 1;
            if (u < 1e-6) u = 1;
            rx = m.m00()/r; ry = m.m10()/r; rz = m.m20()/r;
            ux = m.m01()/u; uy = m.m11()/u; uz = m.m21()/u;
            fx = ry*uz - rz*uy; fy = rz*ux - rx*uz; fz = rx*uy - ry*ux;
        }
        /**
         * Pixels for a position-colour-texture-light layer (Lodestone's, which the Duskbinder's ribbons use; its buffer
         * takes those writes under a shader pack too): each pixel drawn from the middle of the layer's texture, which
         * is solid.
         */
        static Geometry textured(VertexConsumer buffer, Matrix4f m, Vec3d eye) {
            Geometry g = new Geometry(buffer, m, eye, false, null);
            g.textured = true;
            return g;
        }
        Vec3d eye() { return eye; }
        boolean visible(Vec3d p, double radius, double range) {
            return eye.squaredDistanceTo(p) <= range * range && (frustum == null || frustum.isVisible(
                    new Box(p.x - radius, p.y - radius, p.z - radius, p.x + radius, p.y + radius, p.z + radius)));
        }
        void vertex(double x, double y, double z, int rgb, int a) {
            float px = (float)(x - eye.x), py = (float)(y - eye.y), pz = (float)(z - eye.z);
            buffer.vertex(m.m00()*px + m.m10()*py + m.m20()*pz + m.m30(),
                            m.m01()*px + m.m11()*py + m.m21()*pz + m.m31(),
                            m.m02()*px + m.m12()*py + m.m22()*pz + m.m32())
                    .color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, a);
            if (shaderPack) buffer.texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV)
                    .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(0, 1, 0);
            else if (textured) buffer.texture(0.5F, 0.5F).light(LightmapTextureManager.MAX_LIGHT_COORDINATE);
            buffer.next();
        }
        /** A flat shape from a through d in one colour, in pixels ({@link #sprite}). */
        void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, float alpha) {
            int v = (int)(alpha * 255);
            if (v > 0) sprite(a.x,a.y,a.z,b.x,b.y,b.z,c.x,c.y,c.z,d.x,d.y,d.z,rgb,v,rgb,v,rgb,v,rgb,v);
        }

        /**
         * A flat four-sided shape from a through d (a triangle with a corner given twice) in pixels, as an item's sprite
         * is drawn (2026-12-08: "Yes, it should be pixelated"): squares laid in its own plane on a grid of its own, so
         * neighbours never overlap, one pixel of a block across near and more far away, each in one flat colour taken
         * from its corners' at its middle.
         */
        void sprite(double ax,double ay,double az,double bx,double by,double bz,double cx,double cy,double cz,
                    double dx,double dy,double dz,int rgbA,int alphaA,int rgbB,int alphaB,int rgbC,int alphaC,int rgbD,int alphaD) {
            // The shape's plane: u along its first side, n across both diagonals, v the third.
            double ex = bx - ax, ey = by - ay, ez = bz - az, el = Math.sqrt(ex*ex + ey*ey + ez*ez);
            if (el < 1e-6) { ex = cx - ax; ey = cy - ay; ez = cz - az; el = Math.sqrt(ex*ex + ey*ey + ez*ez); }
            if (el < 1e-6) return;
            double px = cx - ax, py = cy - ay, pz = cz - az, qx = dx - bx, qy = dy - by, qz = dz - bz;
            double nx = py*qz - pz*qy, ny = pz*qx - px*qz, nz = px*qy - py*qx, nl = Math.sqrt(nx*nx + ny*ny + nz*nz);
            if (nl < 1e-9) return;
            double ux = ex/el, uy = ey/el, uz = ez/el;
            nx /= nl; ny /= nl; nz /= nl;
            double vx = ny*uz - nz*uy, vy = nz*ux - nx*uz, vz = nx*uy - ny*ux;
            // The corners on that plane, from a.
            double u0 = 0, v0 = 0;
            double u1 = (bx-ax)*ux + (by-ay)*uy + (bz-az)*uz, v1 = (bx-ax)*vx + (by-ay)*vy + (bz-az)*vz;
            double u2 = (cx-ax)*ux + (cy-ay)*uy + (cz-az)*uz, v2 = (cx-ax)*vx + (cy-ay)*vy + (cz-az)*vz;
            double u3 = (dx-ax)*ux + (dy-ay)*uy + (dz-az)*uz, v3 = (dx-ax)*vx + (dy-ay)*vy + (dz-az)*vz;
            double minU = Math.min(Math.min(u0, u1), Math.min(u2, u3)), maxU = Math.max(Math.max(u0, u1), Math.max(u2, u3));
            double minV = Math.min(Math.min(v0, v1), Math.min(v2, v3)), maxV = Math.max(Math.max(v0, v1), Math.max(v2, v3));
            double mx = (ax + bx + cx + dx) * 0.25 - eye.x, my = (ay + by + cy + dy) * 0.25 - eye.y, mz = (az + bz + cz + dz) * 0.25 - eye.z;
            double cell = Math.ceil(Math.max(PX, Math.sqrt(mx*mx + my*my + mz*mz) * 0.0045) / PX - 1e-6) * PX;
            double area = (maxU - minU) * (maxV - minV);
            if (area / (cell * cell) > MOST * 2) cell = Math.ceil(Math.sqrt(area / (MOST * 2)) / PX) * PX;
            long i0 = (long)Math.floor(minU / cell), i1 = (long)Math.ceil(maxU / cell), j0 = (long)Math.floor(minV / cell), j1 = (long)Math.ceil(maxV / cell);
            double half = cell * 0.5;
            boolean any = false;
            for (long i = i0; i < i1; i++) for (long j = j0; j < j1; j++) {
                double su = (i + 0.5) * cell, sv = (j + 0.5) * cell;
                // Which half (a, b, c or a, c, d) it is in, and where: its colour is its corners' there.
                double[] w = SPRITE_WEIGHTS;
                if (!weights(su, sv, u0, v0, u1, v1, u2, v2, w)) {
                    if (!weights(su, sv, u0, v0, u2, v2, u3, v3, w)) continue;
                    pixelIn(ax,ay,az,ux,uy,uz,vx,vy,vz,su,sv,half, w[0], 0, w[1], w[2], rgbA,alphaA,rgbB,alphaB,rgbC,alphaC,rgbD,alphaD);
                } else pixelIn(ax,ay,az,ux,uy,uz,vx,vy,vz,su,sv,half, w[0], w[1], w[2], 0, rgbA,alphaA,rgbB,alphaB,rgbC,alphaC,rgbD,alphaD);
                any = true;
            }
            if (!any) {
                // Smaller than a pixel: one, where it is.
                double su = (u0 + u1 + u2 + u3) * 0.25, sv = (v0 + v1 + v2 + v3) * 0.25;
                pixelIn(ax,ay,az,ux,uy,uz,vx,vy,vz,su,sv,half,0.25,0.25,0.25,0.25, rgbA,alphaA,rgbB,alphaB,rgbC,alphaC,rgbD,alphaD);
            }
        }

        private static final double[] SPRITE_WEIGHTS = new double[3];

        /** Whether (su, sv) is in the triangle p, q, r, and with what weight of each corner. */
        private static boolean weights(double su, double sv, double pu, double pv, double qu, double qv, double ru, double rv, double[] out) {
            double d = (qv - rv) * (pu - ru) + (ru - qu) * (pv - rv);
            if (Math.abs(d) < 1e-12) return false;
            double l0 = ((qv - rv) * (su - ru) + (ru - qu) * (sv - rv)) / d;
            double l1 = ((rv - pv) * (su - ru) + (pu - ru) * (sv - rv)) / d;
            double l2 = 1 - l0 - l1;
            if (l0 < -1e-6 || l1 < -1e-6 || l2 < -1e-6) return false;
            out[0] = l0; out[1] = l1; out[2] = l2;
            return true;
        }

        private void pixelIn(double ax,double ay,double az,double ux,double uy,double uz,double vx,double vy,double vz,
                             double su,double sv,double half,double wa,double wb,double wc,double wd,
                             int rgbA,int alphaA,int rgbB,int alphaB,int rgbC,int alphaC,int rgbD,int alphaD) {
            int r = (int)Math.round((rgbA>>16&255)*wa + (rgbB>>16&255)*wb + (rgbC>>16&255)*wc + (rgbD>>16&255)*wd);
            int gr = (int)Math.round((rgbA>>8&255)*wa + (rgbB>>8&255)*wb + (rgbC>>8&255)*wc + (rgbD>>8&255)*wd);
            int bl = (int)Math.round((rgbA&255)*wa + (rgbB&255)*wb + (rgbC&255)*wc + (rgbD&255)*wd);
            int a = (int)Math.round(alphaA*wa + alphaB*wb + alphaC*wc + alphaD*wd);
            if (a <= 0) return;
            int rgb = Math.min(255, r) << 16 | Math.min(255, gr) << 8 | Math.min(255, bl);
            double x = ax + ux*su + vx*sv, y = ay + uy*su + vy*sv, z = az + uz*su + vz*sv;
            vertex(x - ux*half - vx*half, y - uy*half - vy*half, z - uz*half - vz*half, rgb, a);
            vertex(x + ux*half - vx*half, y + uy*half - vy*half, z + uz*half - vz*half, rgb, a);
            vertex(x + ux*half + vx*half, y + uy*half + vy*half, z + uz*half + vz*half, rgb, a);
            vertex(x - ux*half + vx*half, y - uy*half + vy*half, z - uz*half + vz*half, rgb, a);
        }
        void strip(Vec3d a, Vec3d b, Vec3d n, int rgb, float alpha) {
            strip(a.x,a.y,a.z,b.x,b.y,b.z,n.x,n.y,n.z,rgb,alpha);
        }
        /** A strip {@code n} to either side of the line from a to b: in tiles if it lies on the ground, else in pixels. */
        void strip(double ax,double ay,double az,double bx,double by,double bz,
                           double nx,double ny,double nz,int rgb,float alpha) {
            int v = (int)(alpha * 255);
            if (v <= 0) return;
            double half = Math.sqrt(nx*nx + ny*ny + nz*nz);
            if (Math.abs(ny) < 1e-9 && half > 1e-9 && Math.abs(by - ay) <= 0.35 * Math.hypot(bx - ax, bz - az) + 0.05) {
                tiles(ax,ay,az,bx,by,bz,nx/half,nz/half,-half,half,-half,half,rgb,v);
            } else pixels(ax,ay,az,bx,by,bz,half*2,rgb,v,0,0);
        }
        void glow(Vec3d a, Vec3d b, double width, float alpha) {
            ribbon(a.x,a.y,a.z,b.x,b.y,b.z,width,alpha,true);
        }
        void filament(Vec3d a, Vec3d b, double width, float alpha) {
            ribbon(a.x,a.y,a.z,b.x,b.y,b.z,width,alpha,false);
        }
        /** A line {@code width} across in pixels of {@code rgb}. */
        void line(double ax,double ay,double az,double bx,double by,double bz,double width,int rgb,int a) {
            if (a > 0) pixels(ax,ay,az,bx,by,bz,width,rgb,a,0,0);
        }
        /** A line in pixels of {@code rgb}, with a dimmer one of {@code halo} twice as big in every other for a glow. */
        void line(Vec3d a, Vec3d b, double width, int rgb, int alpha, int halo, int haloAlpha) {
            if (alpha > 0) pixels(a.x,a.y,a.z,b.x,b.y,b.z,width,rgb,alpha,halo,haloAlpha);
        }
        private void ribbon(double ax,double ay,double az,double bx,double by,double bz,
                            double width,float alpha,boolean halo) {
            int core = (int)(alpha * 0.94F * 255);
            if (core <= 0) return;
            pixels(ax,ay,az,bx,by,bz,width*2,halo ? 0xC6F4FF : 0x9DE4FF,core,halo ? 0x296CFF : 0,(int)(alpha * 0.30F * 255));
        }

        /** The size of a pixel of light at a point: whole pixels of a block, two at least, more for a wide line or a far one. */
        private double pixel(double width, double x, double y, double z) {
            double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z;
            double size = Math.max(Math.max(2 * PX, width), Math.sqrt(dx*dx + dy*dy + dz*dz) * 0.0045);
            return Math.ceil(size / PX - 1e-6) * PX;
        }

        /**
         * A line in pixels facing the camera: every cell of the grid it passes through, side by side, so a slanting line
         * is a staircase and not a row of dots; a dimmer one twice as big in every other for a glow.
         */
        private void pixels(double ax,double ay,double az,double bx,double by,double bz,double width,
                            int rgb,int alpha,int halo,int haloAlpha) {
            double dx = bx - ax, dy = by - ay, dz = bz - az;
            double cell = pixel(width, (ax + bx) * 0.5, (ay + by) * 0.5, (az + bz) * 0.5);
            double walk = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
            if (walk / cell > MOST) cell = Math.ceil(walk / MOST / PX) * PX;
            long ix = (long)Math.floor(ax / cell), iy = (long)Math.floor(ay / cell), iz = (long)Math.floor(az / cell);
            long jx = (long)Math.floor(bx / cell), jy = (long)Math.floor(by / cell), jz = (long)Math.floor(bz / cell);
            int sx = Long.signum(jx - ix), sy = Long.signum(jy - iy), sz = Long.signum(jz - iz);
            // How far along the line (0 to 1) it next crosses into the neighbouring cell on each axis, and every how far after.
            double nextX = sx == 0 ? Double.POSITIVE_INFINITY : ((ix + (sx > 0 ? 1 : 0)) * cell - ax) / dx;
            double nextY = sy == 0 ? Double.POSITIVE_INFINITY : ((iy + (sy > 0 ? 1 : 0)) * cell - ay) / dy;
            double nextZ = sz == 0 ? Double.POSITIVE_INFINITY : ((iz + (sz > 0 ? 1 : 0)) * cell - az) / dz;
            double everyX = sx == 0 ? 0 : cell / Math.abs(dx), everyY = sy == 0 ? 0 : cell / Math.abs(dy),
                    everyZ = sz == 0 ? 0 : cell / Math.abs(dz);
            long cells = Math.abs(jx - ix) + Math.abs(jy - iy) + Math.abs(jz - iz);
            plot(ix, iy, iz, cell, rgb, alpha, halo, haloAlpha);
            for (long k = 0; k < cells; k++) {
                if (nextX <= nextY && nextX <= nextZ) { ix += sx; nextX = ix == jx ? Double.POSITIVE_INFINITY : nextX + everyX; }
                else if (nextY <= nextZ) { iy += sy; nextY = iy == jy ? Double.POSITIVE_INFINITY : nextY + everyY; }
                else { iz += sz; nextZ = iz == jz ? Double.POSITIVE_INFINITY : nextZ + everyZ; }
                plot(ix, iy, iz, cell, rgb, alpha, halo, haloAlpha);
            }
        }

        /**
         * One pixel of a line, in its cell of the grid. Where the line runs away from the camera a cell lands on the one
         * drawn before it; it is left out, so the two don't shine twice as bright where they overlap. Right in front of
         * the eye a pixel would fill half the view (a crack of the ward's glass, stood against): within half a block it
         * is not drawn, and it fades in by a block and a half.
         */
        private void plot(long ix, long iy, long iz, double cell, int rgb, int alpha, int halo, int haloAlpha) {
            long key = (ix * 73856093L) ^ (iy * 19349663L) ^ (iz * 83492791L) ^ ((long)(cell / PX) << 56) ^ rgb;
            if (key == lastPixel) return;
            lastPixel = key;
            double cx = (ix + 0.5) * cell, cy = (iy + 0.5) * cell, cz = (iz + 0.5) * cell;
            if (cell == lastCell && rgb == lastRgb) {
                double ox = cx - lastX, oy = cy - lastY, oz = cz - lastZ;
                double vx = cx - eye.x, vy = cy - eye.y, vz = cz - eye.z;
                double along = (ox*vx + oy*vy + oz*vz) / (vx*vx + vy*vy + vz*vz + 1e-9);
                ox -= along * vx; oy -= along * vy; oz -= along * vz;
                if (ox*ox + oy*oy + oz*oz < cell * cell * 0.25) return;
            }
            lastX = cx; lastY = cy; lastZ = cz; lastCell = cell; lastRgb = rgb;
            double ex = cx - eye.x, ey = cy - eye.y, ez = cz - eye.z, near = ex*ex + ey*ey + ez*ez;
            if (near < 2.25) {
                double f = Math.sqrt(near) - 0.5;
                if (f <= 0) return;
                f = f * f * (3 - 2 * f);
                alpha = (int)(alpha * f);
                haloAlpha = (int)(haloAlpha * f);
            }
            if (halo != 0 && haloAlpha > 0 && ((ix + iy + iz) & 1) == 0) square(cx, cy, cz, cell * 1.1, halo, haloAlpha);
            if (alpha > 0) square(cx, cy, cz, cell * 0.5, rgb, alpha);
        }

        /**
         * A pixel upright on the screen, as wide and as tall as one facing the eye is seen where it is. Toward the edges
         * of a wide view the world is drawn stretched; a pixel only parallel to the screen is not, comes out smaller than
         * the step to the next cell, and a line there breaks into dots.
         */
        private void square(double x, double y, double z, double half, int rgb, int a) {
            double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z;
            double across = dx*rx + dy*ry + dz*rz, up = dx*ux + dy*uy + dz*uz, depth = dx*fx + dy*fy + dz*fz;
            double upright = up*up + depth*depth, w = half, h = half;
            if (depth*depth > 1e-9) {
                w = half * Math.min(3, Math.sqrt((upright + across*across) / upright));
                h = half * Math.min(3, Math.sqrt(upright / (depth*depth)));
            }
            double px = rx*w + ux*h, py = ry*w + uy*h, pz = rz*w + uz*h;
            double qx = rx*w - ux*h, qy = ry*w - uy*h, qz = rz*w - uz*h;
            vertex(x - px, y - py, z - pz, rgb, a); vertex(x + qx, y + qy, z + qz, rgb, a);
            vertex(x + px, y + py, z + pz, rgb, a); vertex(x - qx, y - qy, z - qz, rgb, a);
        }

        /**
         * A band lying on the ground from a to b in tiles of the grid: across it along {@code (nx, nz)} (of length one)
         * from {@code leftA} to {@code rightA} at a, from {@code leftB} to {@code rightB} at b. A tile is drawn once,
         * however many bands cover it.
         */
        void tiles(double ax,double ay,double az,double bx,double by,double bz,double nx,double nz,
                   double leftA,double rightA,double leftB,double rightB,int rgb,int alpha) {
            if (alpha <= 0) return;
            double length = Math.hypot(bx - ax, bz - az);
            double widest = Math.max(Math.abs(rightA - leftA), Math.abs(rightB - leftB));
            double cell = pixel(0, (ax + bx) * 0.5, (ay + by) * 0.5, (az + bz) * 0.5);
            if (widest / cell > 24) cell = Math.ceil(widest / 24 / PX) * PX;
            if (length / cell > MOST) cell = Math.ceil(length / MOST / PX) * PX;
            double step = cell * 0.7;
            int along = Math.max(1, (int)Math.ceil(length / step));
            if (tiles == null) tiles = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            double half = cell * 0.5;
            for (int i = 0; i <= along; i++) {
                double t = (double) i / along;
                double x = ax + (bx - ax) * t, y = ay + (by - ay) * t, z = az + (bz - az) * t;
                double left = leftA + (leftB - leftA) * t, right = rightA + (rightB - rightA) * t;
                int across = Math.max(1, (int)Math.ceil(Math.abs(right - left) / step));
                for (int j = 0; j <= across; j++) {
                    double o = left + (right - left) * j / across;
                    long ix = (long)Math.floor((x + nx*o) / cell), iz = (long)Math.floor((z + nz*o) / cell);
                    long iy = (long)Math.floor(y * 8);
                    long key = (ix * 73856093L) ^ (iz * 19349663L) ^ (iy * 83492791L) ^ ((long)(cell / PX) << 52) ^ ((long) rgb << 20);
                    if (!tiles.add(key)) continue;
                    double cx = (ix + 0.5) * cell, cz = (iz + 0.5) * cell;
                    vertex(cx - half, y, cz - half, rgb, alpha); vertex(cx + half, y, cz - half, rgb, alpha);
                    vertex(cx + half, y, cz + half, rgb, alpha); vertex(cx - half, y, cz + half, rgb, alpha);
                }
            }
        }

        void ring(Vec3d c, Vec3d axis, double radius, double width, float alpha) {
            if (alpha < 0.015F) return;
            double distance = Math.sqrt(eye.squaredDistanceTo(c)) + 1;
            int stride = radius > distance * 0.09 ? 1 : radius > distance * 0.025 ? 2 : 4;
            boolean halo = radius > distance * 0.075;
            Vec3d side = Math.abs(axis.z) < 0.98 ? new Vec3d(axis.y,-axis.x,0).normalize()
                    : new Vec3d(1,0,0).crossProduct(axis).normalize();
            Vec3d up = axis.crossProduct(side);
            double ax=c.x+radius*side.x,ay=c.y+radius*side.y,az=c.z+radius*side.z;
            for (int i=stride; i<=64; i+=stride) {
                double a=radius*COS[i&63],b=radius*SIN[i&63];
                double x=c.x+side.x*a+up.x*b, y=c.y+side.y*a+up.y*b, z=c.z+side.z*a+up.z*b;
                ribbon(ax,ay,az,x,y,z,width,alpha,halo);
                ax=x; ay=y; az=z;
            }
        }
    }
}
