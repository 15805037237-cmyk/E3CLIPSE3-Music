package cn.blockforge.generated.fabricfabricmp4mcfab.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Channel.class)
public interface AudioChannelAccessor {
    @Accessor("source") int custommusic$source();
}
