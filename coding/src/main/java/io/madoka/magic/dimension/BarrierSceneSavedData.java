package io.madoka.magic.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** Completed scene layouts, separate from boss state and visitors. Mark only after successful construction. */
public final class BarrierSceneSavedData extends SavedData {
    private final Map<String,Integer> completed=new HashMap<>();
    private static String key(ServerLevel level,String theme,BlockPos anchor){return level.dimension().location()+"|"+theme+"|"+anchor.asLong();}
    public static BarrierSceneSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(BarrierSceneSavedData::load,BarrierSceneSavedData::new,"madoka_magic_barrier_scenes");
    }
    public boolean matches(ServerLevel level,String theme,BlockPos anchor,int fingerprint) {
        return Integer.valueOf(fingerprint).equals(completed.get(key(level,theme,anchor)));
    }
    public void complete(ServerLevel level,String theme,BlockPos anchor,int fingerprint) {
        completed.put(key(level,theme,anchor),fingerprint);setDirty();
    }
    public static BarrierSceneSavedData load(CompoundTag tag) {
        var result=new BarrierSceneSavedData();var values=tag.getCompound("completed");
        for(String key:values.getAllKeys())result.completed.put(key,values.getInt(key));return result;
    }
    @Override public CompoundTag save(CompoundTag tag) {
        var values=new CompoundTag();completed.forEach(values::putInt);tag.put("completed",values);return tag;
    }
}
