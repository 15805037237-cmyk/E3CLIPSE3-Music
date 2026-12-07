package cn.blockforge.generated.fabricfabricmp4mcfab.mixin;

import cn.blockforge.generated.fabricfabricmp4mcfab.GeneratedMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicManager.class)
abstract class MusicManagerMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private float currentGain;
    @Shadow private int nextSongDelay;
    @Shadow public abstract void stopPlaying();
    @Unique private boolean custommusic$owned;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void custommusic$tick(CallbackInfo ci) {
        boolean local = GeneratedMod.tickMusic(minecraft);
        if (local || GeneratedMod.yieldingMusic()) {
            if (!custommusic$owned) {
                nextSongDelay = 0;
                stopPlaying();
                custommusic$owned = true;
            }
            currentGain = 1;
            minecraft.getSoundManager().updateCategoryVolume(SoundSource.MUSIC, currentGain);
            ci.cancel();
        } else if (custommusic$owned) {
            custommusic$owned = false;
            nextSongDelay = 20;
            currentGain = minecraft.getMusicVolume();
            minecraft.getSoundManager().updateCategoryVolume(SoundSource.MUSIC, currentGain);
        }
    }
}
