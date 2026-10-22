package com.mrmcclean.eebalance.mixin;

import net.minecraft.client.sound.SoundEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** A sound list's songs (MusicPlayer). */
@Mixin(SoundEntry.class)
public interface SoundEntryAccessor {
    @Accessor("loadedSounds")
    List<?> eebalance$loadedSounds();
}
