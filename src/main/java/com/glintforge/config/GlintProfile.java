package com.glintforge.config;

import java.util.ArrayList;
import java.util.List;

/** One complete glint look: a type plus its settings. */
public class GlintProfile {
	public enum Mode { VANILLA, SOLID, GRADIENT, RAINBOW, PAINTED }

	public Mode mode = Mode.VANILLA;

	/** Solid color, 0xRRGGBB. */
	public int color = 0xFFFFFF;

	/** Gradient stops, 0xRRGGBB. 2 to 6 stops. */
	public List<Integer> stops = new ArrayList<>(List.of(0xFF3030, 0x3060FF));

	/** Animation speed multiplier. */
	public float speed = 1.0f;

	/** Brightness pulsing on top of any type. */
	public boolean pulse = false;

	/** Painted glint, 16x16 ARGB. Tiled across the glint texture. */
	public int[] paint = new int[256];

	public GlintProfile copy() {
		GlintProfile p = new GlintProfile();
		p.mode = mode;
		p.color = color;
		p.stops = new ArrayList<>(stops);
		p.speed = speed;
		p.pulse = pulse;
		p.paint = paint.clone();
		return p;
	}

	/** Repairs anything a hand-edited or old config file left broken. */
	public void normalize() {
		if (mode == null) mode = Mode.VANILLA;
		if (stops == null || stops.size() < 2) stops = new ArrayList<>(List.of(0xFF3030, 0x3060FF));
		if (stops.size() > 6) stops = new ArrayList<>(stops.subList(0, 6));
		if (paint == null || paint.length != 256) paint = new int[256];
		if (speed < 0.1f) speed = 0.1f;
		if (speed > 3f) speed = 3f;
	}
}
