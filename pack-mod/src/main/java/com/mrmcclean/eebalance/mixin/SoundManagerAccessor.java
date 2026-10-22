package com.mrmcclean.eebalance.mixin;

import net.minecraft.client.sound.SoundEntry;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import paulscode.sound.SoundSystem;

/** The music player's way into the game's sound system (MusicPlayer). */
@Mixin(SoundManager.class)
public interface SoundManagerAccessor {
    @Accessor("soundSystem")
    static SoundSystem eebalance$soundSystem() { throw new AssertionError(); }

    @Accessor("music")
    SoundEntry eebalance$music();

    @Accessor("timeUntilNextSong")
    void eebalance$setTimeUntilNextSong(int ticks);
}
