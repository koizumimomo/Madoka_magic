package io.madoka.magic.dimension;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** First data-driven gallery layout; other themes retain their existing generators. */
public final class AtonementSceneDefinition {
    public record Layout(int version,int floorY,int arenaRadius,int spawnOffset,int entryRise,int routeHalfWidth) {
        public Layout {
            if(version<1||floorY<8||floorY>96||arenaRadius<16||arenaRadius>48
                    ||spawnOffset<arenaRadius+24||spawnOffset>144||entryRise<0||entryRise>12
                    ||routeHalfWidth<2||routeHalfWidth>4)throw new IllegalArgumentException("Invalid atonement gallery layout");
        }
        public int spawnY(){return floorY+entryRise;}
        public int fingerprint(){return hashCode();}
    }
    private static volatile Layout current=builtin();
    private AtonementSceneDefinition() {}
    public static Layout get(){return current;}
    private static Layout parse(JsonObject json) {
        return new Layout(GsonHelper.getAsInt(json,"version"),GsonHelper.getAsInt(json,"floor_y"),
                GsonHelper.getAsInt(json,"arena_radius"),GsonHelper.getAsInt(json,"spawn_offset"),
                GsonHelper.getAsInt(json,"entry_rise"),GsonHelper.getAsInt(json,"route_half_width"));
    }
    private static Layout builtin() {
        try(var stream=AtonementSceneDefinition.class.getResourceAsStream("/data/madoka_magic/barrier_scenes/atonement.json")) {
            if(stream==null)throw new IllegalStateException("Missing built-in gallery definition");
            return parse(JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject());
        }catch(Exception error){throw new IllegalStateException("Cannot load atonement gallery definition",error);}
    }
    public static final class Loader extends SimpleJsonResourceReloadListener {
        public Loader(){super(new Gson(),"barrier_scenes");}
        @Override protected void apply(Map<ResourceLocation,JsonElement> files,ResourceManager resources,ProfilerFiller profiler) {
            var json=files.get(ResourceLocation.fromNamespaceAndPath("madoka_magic","atonement"));
            if(json==null){current=builtin();return;}
            try{current=parse(json.getAsJsonObject());}
            catch(Exception error){LogUtils.getLogger().error("Keeping previous atonement gallery definition",error);}
        }
    }
}
