package com.whysky17.nowplaying.mixin;

import com.whysky17.nowplaying.music.McMusic;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class ServerTransferMixin {
	// After the packet has reached the client thread, before the old connection closes.
	@Inject(method = "handleTransfer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/Connection;disconnect(Lnet/minecraft/network/chat/Component;)V"))
	private void nowplaying$transfer(CallbackInfo ci) {
		McMusic.beforeTransfer();
	}
}
