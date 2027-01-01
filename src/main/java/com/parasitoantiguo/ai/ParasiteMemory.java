package com.parasitoantiguo.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** Persistent sensory memory: the creature is blind and remembers recent player positions. */
public final class ParasiteMemory {
    private BlockPos lastKnown = BlockPos.ZERO;
    private long lastHeardGameTime = -1L;
    private long lastSeenGameTime = -1L;
    private int failedSearches;
    public void hear(Player player, long time) { lastKnown=player.blockPosition(); lastHeardGameTime=time; }
    public void see(Player player, long time) { lastKnown=player.blockPosition(); lastSeenGameTime=time; }
    public BlockPos lastKnown(){return lastKnown;}
    public long lastHeard(){return lastHeardGameTime;}
    public long lastSeen(){return lastSeenGameTime;}
    public boolean hasRecentTrail(long now, int ticks){return lastHeardGameTime>=0 && now-lastHeardGameTime<=ticks;}
    public void failedSearch(){failedSearches=Math.min(20,failedSearches+1);}
    public int failedSearches(){return failedSearches;}
    public void clearTrail(){lastKnown=BlockPos.ZERO;lastHeardGameTime=-1L;lastSeenGameTime=-1L;}
    public void save(CompoundTag tag){tag.putLong("MemoryPos",lastKnown.asLong());tag.putLong("LastHeard",lastHeardGameTime);tag.putLong("LastSeen",lastSeenGameTime);tag.putInt("FailedSearches",failedSearches);}
    public void load(CompoundTag tag){if(tag.contains("MemoryPos"))lastKnown=BlockPos.of(tag.getLong("MemoryPos"));lastHeardGameTime=tag.getLong("LastHeard");lastSeenGameTime=tag.getLong("LastSeen");failedSearches=tag.getInt("FailedSearches");}
}
