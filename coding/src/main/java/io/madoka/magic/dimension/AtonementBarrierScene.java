package io.madoka.magic.dimension;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.data.MadokaSavedData;
import io.madoka.magic.entity.BarrierPropEntity;
import io.madoka.magic.entity.MadokaWitchEntity;
import io.madoka.magic.faction.WitchFamiliars;
import io.madoka.magic.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Broken memory photographs surround an unobstructed route and a flat, open battle stage. */
@Mod.EventBusSubscriber(modid=MadokaMagic.MODID)
public final class AtonementBarrierScene {
    public static final String THEME="atonement";
    private static final BlockState PAPER=Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState FRAME=Blocks.POLISHED_BLACKSTONE.defaultBlockState();
    private static final BlockState BACK=Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState EDGE=Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState();
    private static final BlockState STEP=Blocks.SMOOTH_QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH);

    private AtonementBarrierScene() {}
    public static BlockPos spawnPoint(BlockPos anchor){return anchor.offset(0,0,-AtonementSceneDefinition.get().spawnOffset());}

    public static int routeX(BlockPos anchor,int z) {
        var d=AtonementSceneDefinition.get();double t=(z+d.spawnOffset()-6.0)/(d.spawnOffset()-d.arenaRadius()-6.0);
        int side=(anchor.getX()/512&1)==0?1:-1;
        return (int)Math.round(Math.sin(Math.max(0,Math.min(1,t))*Math.PI*2)*2)*side;
    }
    public static int routeY(int z) {
        var d=AtonementSceneDefinition.get();double t=(z+d.spawnOffset()-6.0)/(d.spawnOffset()-d.arenaRadius()-6.0);
        return d.floorY()+(int)Math.round(d.entryRise()*(1-Math.max(0,Math.min(1,t))));
    }

    public static void apply(ServerLevel level,BlockPos anchor) {
        var d=AtonementSceneDefinition.get();var saved=BarrierSceneSavedData.get(level);
        if(saved.matches(level,THEME,anchor,d.fingerprint()))return;
        long seed=level.getSeed()^anchor.asLong()^0xA70E3E17L;
        int extent=d.arenaRadius()+20;
        // Only this encounter's bounded scene is rebuilt, including the old low arena. Never touch other anchors.
        for(int z=-d.spawnOffset()-10;z<=extent;z++)for(int x=-extent;x<=extent;x++) {
            var column=anchor.offset(x,0,z);
            var chunk=level.getChunkAt(column);
            for(int y=0;y<=d.spawnY()+14;y++) {
                if(chunk.getSection(level.getSectionIndex(y)).hasOnlyAir()) {y=Math.min(d.spawnY()+14,((y>>4)+1)*16-1);continue;}
                var pos=column.atY(y);
                if(!level.getBlockState(pos).isAir())level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
        }
        var bounds=bounds(anchor);
        for(var prop:level.getEntitiesOfClass(BarrierPropEntity.class,bounds,p->isGalleryProp(p.getVariant())))prop.discard();
        buildArena(level,anchor,seed);
        buildEntry(level,anchor);
        buildRoute(level,anchor,seed);
        buildMemories(level,anchor,seed);
        // Preserve identities and health when migrating a legacy encounter below the new deck.
        for(var mob:level.getEntitiesOfClass(Mob.class,bounds,m->THEME.equals(WitchFamiliars.themeOf(m))
                ||m instanceof MadokaWitchEntity w&&THEME.equals(w.getThemeId())))liftLegacyMob(level,anchor,mob);
        for(var player:level.players())if(bounds.contains(player.position())&&player.getY()<d.floorY()+1) {
            var back=rescuePoint(anchor,player.position());
            player.teleportTo(level,back.getX()+.5,back.getY(),back.getZ()+.5,player.getYRot(),player.getXRot());
            player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;
        }
        saved.complete(level,THEME,anchor,d.fingerprint());
    }

    private static void buildArena(ServerLevel level,BlockPos anchor,long seed) {
        var d=AtonementSceneDefinition.get();int r=d.arenaRadius(),floor=d.floorY();
        var collage=ModBlocks.BARRIER_FLOORS.get(THEME).block().get().defaultBlockState();
        for(int z=-r;z<=r;z++)for(int x=-r;x<=r;x++) {
            if(x*x+z*z>r*r)continue;
            var p=anchor.offset(x,0,z).atY(floor);
            level.setBlock(p.below(),BACK,Block.UPDATE_CLIENTS);
            var top=x*x+z*z>(r-1)*(r-1)?FRAME:collage;
            level.setBlock(p,top,Block.UPDATE_CLIENTS);
            if(x*x+z*z>(r-1)*(r-1)&&!(z<-r+3&&Math.abs(x)<=d.routeHalfWidth()+1))
                level.setBlock(p.above(),EDGE,Block.UPDATE_CLIENTS);
        }
        // Low outside frame fragments mark the arena, leaving the interior and the sky unobstructed.
        for(int side:new int[]{-1,1}) {
            int x=side*(r+12);
            photoIsland(level,anchor,x,-10,floor,7,6,seed);
            BarrierPropEntity.spawn(level,anchor.offset(x,floor+1,-10),"memory_frame",side*55,side*7);
            thorns(level,anchor.offset(x+side*5,floor+1,-9),side,5);
        }
    }

    private static void buildEntry(ServerLevel level,BlockPos anchor) {
        var d=AtonementSceneDefinition.get();var center=spawnPoint(anchor);
        for(int z=-6;z<=6;z++)for(int x=-6;x<=6;x++) {
            var p=center.offset(x,0,z).atY(d.spawnY());
            level.setBlock(p.below(),BACK,Block.UPDATE_CLIENTS);
            level.setBlock(p,Math.abs(x)==6||Math.abs(z)==6?FRAME:PAPER,Block.UPDATE_CLIENTS);
            if((Math.abs(x)==6||Math.abs(z)==6)&&!(z==6&&Math.abs(x)<=d.routeHalfWidth()))level.setBlock(p.above(),EDGE,Block.UPDATE_CLIENTS);
        }
        for(int x:new int[]{-5,5})level.setBlock(center.offset(x,0,4).atY(d.spawnY()+1),Blocks.SOUL_LANTERN.defaultBlockState(),Block.UPDATE_CLIENTS);
        pot(level,center.offset(4,0,-4).atY(d.spawnY()+1));
    }

    private static void buildRoute(ServerLevel level,BlockPos anchor,long seed) {
        var d=AtonementSceneDefinition.get();
        for(int z=-d.spawnOffset()+6;z<=-d.arenaRadius()+1;z++) {
            int cx=routeX(anchor,z),y=routeY(z);
            for(int dx=-d.routeHalfWidth();dx<=d.routeHalfWidth();dx++) {
                var p=anchor.offset(cx+dx,0,z).atY(y);
                level.setBlock(p.below(),BACK,Block.UPDATE_CLIENTS);
                level.setBlock(p,Math.abs(dx)==d.routeHalfWidth()?FRAME:PAPER,Block.UPDATE_CLIENTS);
                if(routeY(z-1)>y)level.setBlock(p.above(),STEP,Block.UPDATE_CLIENTS);
            }
        }
        int first=-d.spawnOffset()+12,last=-d.arenaRadius()-12;
        for(int z=first,index=0;z<=last;z+=13,index++)for(int side:new int[]{-1,1}) {
            int x=side*(11+(int)(hash(seed,index,side)*3));int y=routeY(z);
            photoIsland(level,anchor,x,z,y,6,7,seed+index);
            // Short side bridges lead onto the photo fragments but are never required for progress.
            for(int dx=Math.min(routeX(anchor,z),x);dx<=Math.max(routeX(anchor,z),x);dx++) {
                level.setBlock(anchor.offset(dx,0,z).atY(y),PAPER,Block.UPDATE_CLIENTS);
                level.setBlock(anchor.offset(dx,0,z+1).atY(y),PAPER,Block.UPDATE_CLIENTS);
            }
            BarrierPropEntity.spawn(level,anchor.offset(x,y+1,z+2),"memory_frame",side*45,side*(6+index*3));
            thorns(level,anchor.offset(x+side*4,y+1,z-2),side,4);
            pot(level,anchor.offset(x-side*3,y+1,z-3));
            BarrierPropEntity.spawn(level,anchor.offset(x+side*4,y+5,z-6),"memory_fragment",side*60,index%2==0?14:-12);
        }
    }

    private static void buildMemories(ServerLevel level,BlockPos anchor,long seed) {
        var d=AtonementSceneDefinition.get();
        for(int i=0;i<6;i++) {
            int side=i%2==0?-1:1,x=side*(d.arenaRadius()+13+(int)(hash(seed,i,2)*4));
            int z=-d.spawnOffset()+10+i*15;
            int y=d.floorY()-3+(int)(hash(seed,i,3)*9);
            photoIsland(level,anchor,x,z,y,4,5,seed+i);
            BarrierPropEntity.spawn(level,anchor.offset(x,y+2,z),"memory_fragment",hash(seed,i,4)*360,side*18);
        }
    }

    private static void photoIsland(ServerLevel level,BlockPos anchor,int x,int z,int y,int rx,int rz,long seed) {
        for(int dz=-rz;dz<=rz;dz++)for(int dx=-rx;dx<=rx;dx++) {
            double shape=Math.abs(dx)/(double)rx+Math.abs(dz)/(double)rz;
            if(shape>1.7||shape>1.45&&hash(seed,dx+x,dz+z)>.5)continue;
            var p=anchor.offset(x+dx,0,z+dz).atY(y);
            level.setBlock(p.below(),BACK,Block.UPDATE_CLIENTS);
            level.setBlock(p,Math.abs(dx)==rx||Math.abs(dz)==rz?FRAME:PAPER,Block.UPDATE_CLIENTS);
        }
    }

    private static void pot(ServerLevel level,BlockPos pos) {
        level.setBlock(pos,ModBlocks.POTTED_ERYNGIUM.get().defaultBlockState(),Block.UPDATE_CLIENTS);
    }
    private static void thorns(ServerLevel level,BlockPos root,int side,int length) {
        // Amethyst/blackstone silhouettes are decorative and do not inherit sweet-berry contact damage.
        for(int i=0;i<length;i++) {
            var p=root.above(i);
            var stem=Blocks.CHORUS_PLANT.defaultBlockState().setValue(BlockStateProperties.UP,i<length-1)
                    .setValue(BlockStateProperties.DOWN,i>0);
            if(i%2==0)stem=stem.setValue(side>0?BlockStateProperties.EAST:BlockStateProperties.WEST,true);
            level.setBlock(p,stem,Block.UPDATE_CLIENTS);
            if(i%2==0)level.setBlock(p.offset(side,0,0),Blocks.AMETHYST_CLUSTER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING,side>0?Direction.EAST:Direction.WEST),Block.UPDATE_CLIENTS);
        }
    }

    public static BlockPos rescuePoint(BlockPos anchor,Vec3 from) {
        var d=AtonementSceneDefinition.get();int z=(int)Math.round(from.z-anchor.getZ());
        if(z<-d.arenaRadius()-2) {
            z=Math.max(-d.spawnOffset()+7,Math.min(-d.arenaRadius()-2,z));
            return anchor.offset(routeX(anchor,z),0,z).atY(routeY(z)+2);
        }
        var offset=from.subtract(Vec3.atBottomCenterOf(anchor));
        double distance=Math.hypot(offset.x,offset.z);
        int x=distance<1?0:(int)Math.round(offset.x/distance*(d.arenaRadius()-5));
        int zz=distance<1?-d.arenaRadius()+5:(int)Math.round(offset.z/distance*(d.arenaRadius()-5));
        return anchor.offset(x,0,zz).atY(d.floorY()+2);
    }

    public static AABB bounds(BlockPos anchor) {
        var d=AtonementSceneDefinition.get();int r=d.arenaRadius()+20;
        return new AABB(anchor.getX()-r,1,anchor.getZ()-d.spawnOffset()-10,anchor.getX()+r+1,d.spawnY()+15,anchor.getZ()+r+1);
    }
    private static boolean isGalleryProp(String variant){return variant.equals("memory_frame")||variant.equals("memory_fragment");}
    private static float hash(long seed,int a,int b) {
        long h=seed^a*0x9E3779B97F4A7C15L^b*0xC2B2AE3D27D4EB4FL;
        h^=h>>>30;h*=0xBF58476D1CE4E5B9L;h^=h>>>27;return (h&0xFFFFFF)/(float)0x1000000;
    }
    private static void liftLegacyMob(ServerLevel level,BlockPos anchor,Mob mob) {
        if(mob.getY()<AtonementSceneDefinition.get().floorY()+1&&mob.distanceToSqr(anchor.getX(),mob.getY(),anchor.getZ())<
                Math.pow(AtonementSceneDefinition.get().arenaRadius()+2,2)) {
            mob.setPos(mob.getX(),AtonementSceneDefinition.get().floorY()+1,mob.getZ());mob.setDeltaMovement(Vec3.ZERO);mob.fallDistance=0;
        }
    }
    /** Lazy migration of the old flat dimension's foundation; never force-generate surrounding chunks. */
    public static void clearLegacyFoundation(ChunkAccess chunk) {
        if(chunk.getMinBuildHeight()!=0)return;
        var origin=chunk.getPos().getWorldPosition();boolean changed=false;
        var legacyTop=ModBlocks.BARRIER_FLOORS.get(THEME).block().get();
        for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
            var base=origin.offset(x,0,z);
            if(chunk.getBlockState(base).is(Blocks.BEDROCK)){chunk.setBlockState(base,Blocks.AIR.defaultBlockState(),false);changed=true;}
            var top=origin.offset(x,3,z);
            if(chunk.getBlockState(top).is(legacyTop)&&chunk.getBlockState(top.below()).is(Blocks.POLISHED_ANDESITE)
                    &&chunk.getBlockState(top.below(2)).is(Blocks.POLISHED_ANDESITE)) {
                for(int y=1;y<=3;y++)chunk.setBlockState(origin.offset(x,y,z),Blocks.AIR.defaultBlockState(),false);
                changed=true;
            }
        }
        if(changed)chunk.setUnsaved(true);
    }
    @SubscribeEvent public static void loadLegacyFoundation(ChunkEvent.Load event) {
        if(event.getLevel() instanceof ServerLevel level&&level.dimension().equals(MadokaDimensions.witchLevel(THEME)))
            clearLegacyFoundation(event.getChunk());
    }
    @SubscribeEvent public static void loadLegacyBoss(EntityJoinLevelEvent event) {
        if(!(event.getLevel() instanceof ServerLevel level)||!(event.getEntity() instanceof MadokaWitchEntity witch)
                ||!THEME.equals(witch.getThemeId())||!THEME.equals(MadokaDimensions.barrierTheme(level.dimension())))return;
        var data=witch.getPersistentData();if(!data.hasUUID(WitchFamiliars.ENCOUNTER_TAG))return;
        var encounter=MadokaSavedData.get(level).getEncounter(data.getUUID(WitchFamiliars.ENCOUNTER_TAG));
        if(encounter!=null&&BarrierSceneSavedData.get(level).matches(level,THEME,encounter.arena(),AtonementSceneDefinition.get().fingerprint()))
            liftLegacyMob(level,encounter.arena(),witch);
    }
}
