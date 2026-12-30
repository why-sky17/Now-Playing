package com.whysky17.nowplaying.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Where the inventory is drawn (it moves when the recipe book opens). */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
	@Accessor("leftPos")
	int nowplaying$left();

	@Accessor("topPos")
	int nowplaying$top();

	@Accessor("imageWidth")
	int nowplaying$width();

	@Accessor("imageHeight")
	int nowplaying$height();
}
