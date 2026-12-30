package com.whysky17.nowplaying.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * What a playlist plays next, given the list as it is right now (it can be edited while playing) and the track that
 * just played. Works on track ids, so removing or reordering tracks never points it at the wrong one.
 * <ul>
 * <li>LOOP: in order, back to the top after the last.</li>
 * <li>SHUFFLE: every track once per round in random order, never the same track twice in a row (with 2+ tracks).</li>
 * <li>REPEAT_ONE: the same track again when it ends; skip and back still move through the list.</li>
 * </ul>
 * No game classes.
 */
public final class PlayQueue {

	public enum Mode {
		LOOP("Loop all"), SHUFFLE("Shuffle"), REPEAT_ONE("Repeat one");

		public final String label;

		Mode(String label) {
			this.label = label;
		}

		public Mode cycle() {
			return values()[(ordinal() + 1) % values().length];
		}

		public static Mode parse(String s) {
			for (Mode m : values()) if (m.name().equalsIgnoreCase(s)) return m;
			return LOOP;
		}
	}

	private final Random random;
	private final List<String> bag = new ArrayList<>();   // shuffle: still to play this round
	private final Deque<String> history = new ArrayDeque<>();

	public PlayQueue(Random random) {
		this.random = random;
	}

	/** Forget the shuffle round and history (a different playlist started). */
	public void reset() {
		bag.clear();
		history.clear();
	}

	/**
	 * @param manual true for the skip button: REPEAT_ONE then moves on instead of repeating
	 * @return the next track id, or null for an empty list
	 */
	public String next(List<String> list, String current, Mode mode, boolean manual) {
		if (list.isEmpty()) return null;
		String pick = switch (mode) {
			case REPEAT_ONE -> !manual && current != null && list.contains(current) ? current : inOrder(list, current, 1);
			case LOOP -> inOrder(list, current, 1);
			case SHUFFLE -> shuffled(list, current);
		};
		if (current != null && !current.equals(pick)) {
			history.push(current);
			while (history.size() > 200) history.removeLast();
		}
		return pick;
	}

	/** The back button: shuffle walks back through what played, the others step back one in the list. */
	public String prev(List<String> list, String current, Mode mode) {
		if (list.isEmpty()) return null;
		if (mode == Mode.SHUFFLE) {
			while (!history.isEmpty()) {
				String h = history.pop();
				if (list.contains(h)) {
					if (current != null && list.contains(current)) bag.add(0, current);
					return h;
				}
			}
			return current != null && list.contains(current) ? current : list.get(0);
		}
		return inOrder(list, current, -1);
	}

	/** {@code step} along the list from {@code current}; a track that is no longer listed starts again at the top. */
	static String inOrder(List<String> list, String current, int step) {
		int i = current == null ? -1 : list.indexOf(current);
		if (i < 0) return step > 0 ? list.get(0) : list.get(list.size() - 1);
		return list.get(Math.floorMod(i + step, list.size()));
	}

	private String shuffled(List<String> list, String current) {
		bag.retainAll(list); // edited out since the round began
		if (bag.isEmpty()) {
			bag.addAll(list);
			Collections.shuffle(bag, random);
			if (bag.size() > 1 && bag.get(0).equals(current)) Collections.swap(bag, 0, 1 + random.nextInt(bag.size() - 1));
		}
		// a track added since the round began joins it
		for (String id : list) if (!bag.contains(id) && !history.contains(id) && !id.equals(current)) bag.add(random.nextInt(bag.size() + 1), id);
		String pick = bag.remove(0);
		if (pick.equals(current) && !bag.isEmpty()) {
			bag.add(pick);
			pick = bag.remove(0);
		}
		return pick;
	}
}
