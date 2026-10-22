package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.music.MusicPlayer;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The music player (MusicPlayer): a paused song stays paused, and the game's own picks show as playing. */
@Mixin(SoundManager.class)
public abstract class SoundManagerMusicMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void eebalance$player(CallbackInfo ci) {
        if (MusicPlayer.tick((SoundManager) (Object) this)) ci.cancel();
    }

    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;backgroundMusic(Ljava/lang/String;Ljava/net/URL;Ljava/lang/String;Z)V", remap = false), index = 2)
    private String eebalance$record(String id) {
        MusicPlayer.nowPlaying = id;
        return id;
    }
}
