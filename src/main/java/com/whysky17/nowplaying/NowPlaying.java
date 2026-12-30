package com.whysky17.nowplaying;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.whysky17.nowplaying.gui.Panel;
import com.whysky17.nowplaying.logic.NpConfig;
import com.whysky17.nowplaying.music.CustomLibrary;
import com.whysky17.nowplaying.music.McMusic;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class NowPlaying implements ClientModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("nowplaying");

	@Override
	public void onInitializeClient() {
		Path config = FabricLoader.getInstance().getConfigDir();
		String warn = NpConfig.load(config.resolve("nowplaying.properties"));
		if (warn != null) LOG.warn(warn);
		CustomLibrary.init(config.resolve("nowplaying-custom.json"), FabricLoader.getInstance().getGameDir().resolve("nowplaying/custom"));
		McMusic.init(config.resolve("nowplaying-playlists.json"));

		ClientTickEvents.END_CLIENT_TICK.register(McMusic::tick);
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!Panel.applies(screen)) return;
			Panel.opened(screen);
			ScreenEvents.remove(screen).register(s -> {
				Panel.closed(s);
				com.whysky17.nowplaying.gui.PanelInput.resetAll();
			});
		});
	}
}
