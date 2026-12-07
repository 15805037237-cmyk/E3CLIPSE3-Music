package cn.blockforge.generated.fabricfabricmp4mcfab.mixin;

import cn.blockforge.generated.fabricfabricmp4mcfab.LocalPlaybackStream;
import cn.blockforge.generated.fabricfabricmp4mcfab.LocalMusicSound;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.sounds.AudioStream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
abstract class LocalChannelMixin {
    @Shadow private AudioStream stream;
    @Shadow public abstract void pause();
    @Shadow @org.spongepowered.asm.mixin.Final private int source;

    @Inject(method = "play", at = @At("HEAD"), order = 900)
    private void custommusic$markLocalStream(CallbackInfo ci) {
        if (stream instanceof LocalPlaybackStream) LocalMusicSound.markSource(source);
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void custommusic$releaseLocalStream(CallbackInfo ci) {
        if (stream instanceof LocalPlaybackStream) LocalMusicSound.unmarkSource(source);
    }

    @Inject(method = "attachBufferStream", at = @At("HEAD"), cancellable = true)
    private void custommusic$attach(AudioStream stream, CallbackInfo ci) {
        if (stream instanceof LocalPlaybackStream local && !local.attach()) ci.cancel();
    }

    @Inject(method = "play", at = @At("RETURN"))
    private void custommusic$started(CallbackInfo ci) {
        if (stream instanceof LocalPlaybackStream local) {
            if (local.markPlaying()) pause();
            local.applyReverb((Channel) (Object) this);
        }
    }
}
