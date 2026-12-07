package cn.blockforge.generated.fabricfabricmp4mcfab.mixin;

import cn.blockforge.generated.fabricfabricmp4mcfab.LocalMusicSound;
import cn.blockforge.generated.fabricfabricmp4mcfab.LocalPlaybackStream;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(SoundBufferLibrary.class)
abstract class LocalStreamMixin {
    @Inject(method = "getStream", at = @At("HEAD"), cancellable = true)
    private void custommusic$openLocal(Identifier path, boolean looping, CallbackInfoReturnable<CompletableFuture<AudioStream>> ci) {
        LocalMusicSound sound = LocalMusicSound.opening(path);
        if (sound != null) ci.setReturnValue(LocalPlaybackStream.open(sound));
    }
}
