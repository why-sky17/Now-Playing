package com.whysky17.nowplaying.gui;


import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Poll GLFW for drag and press edges. Screen hooks consume inventory clicks separately. */
public final class PanelInput {
	private PanelInput() {}

	private static boolean wasDown;
	private static double sx, sy, sv;
	private static long sAt;
	private static boolean sResult;

	/** The left mouse button, as GLFW sees it now; vanilla's MouseHandler state if GLFW can't be asked. */
	static boolean leftDown() {
		try {
			return org.lwjgl.glfw.GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().handle(), 0) == 1;
		} catch (Throwable t) {
			return Minecraft.getInstance().mouseHandler.isLeftPressed();
		}
	}

	/** Called once a frame after the panel is laid out (its click targets are this frame's). */
	static void poll(int mx, int my) {
		boolean down = leftDown();
		if (down && !wasDown) {
			Panel.click(mx, my, 0);
		} else if (down) {
			Panel.drag(mx, my);
		} else if (wasDown) {
			Panel.release();
		}
		wasDown = down;
	}

	/** The panel is gone (screen closed): forget the button, end any drag. */
	public static void resetAll() {
		wasDown = leftDown(); // a button still held from the click that closed or opened a screen is not a new press
		Panel.release();
	}

	// ------------------------------------------------------------------ screen hooks: consume only

	public static boolean click(Screen s, MouseButtonEvent e) {
		return Panel.applies(s) && Panel.inside(e.x(), e.y());
	}

	public static boolean drag(Screen s, MouseButtonEvent e) {
		return Panel.applies(s) && Panel.dragging();
	}

	public static boolean release(Screen s, MouseButtonEvent e) {
		return Panel.applies(s) && Panel.inside(e.x(), e.y());
	}

	/** The wheel can't be polled: this one acts. Same values within 5 ms are one scroll passed down the chain. */
	public static boolean scroll(Screen s, double mx, double my, double v) {
		long now = System.nanoTime();
		if (mx == sx && my == sy && v == sv && now - sAt < 5_000_000L) return sResult;
		sx = mx;
		sy = my;
		sv = v;
		sAt = now;
		sResult = Panel.applies(s) && Panel.scroll(mx, my, v);
		return sResult;
	}
}
