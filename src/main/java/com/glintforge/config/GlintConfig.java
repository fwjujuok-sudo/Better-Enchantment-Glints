package com.glintforge.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class GlintConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Profile used for every item (or for items without their own profile in per-item mode). */
	public GlintProfile global = new GlintProfile();

	/** false = one look for all items, true = items can have their own look. */
	public boolean perItem = false;

	/** Per-item profiles keyed by item id, e.g. "minecraft:diamond_sword". */
	public Map<String, GlintProfile> items = new LinkedHashMap<>();

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("glintforge.json");
	}

	public static GlintConfig load() {
		Path p = path();
		if (Files.exists(p)) {
			try {
				GlintConfig c = GSON.fromJson(Files.readString(p), GlintConfig.class);
				if (c != null) {
					c.normalize();
					return c;
				}
			} catch (Exception e) {
				System.err.println("[Glint Forge] Could not read config, using defaults: " + e);
			}
		}
		return new GlintConfig();
	}

	public void save() {
		try {
			Files.writeString(path(), GSON.toJson(this));
		} catch (IOException e) {
			System.err.println("[Glint Forge] Could not save config: " + e);
		}
	}

	public GlintConfig copy() {
		GlintConfig c = GSON.fromJson(GSON.toJson(this), GlintConfig.class);
		c.normalize();
		return c;
	}

	private void normalize() {
		if (global == null) global = new GlintProfile();
		global.normalize();
		if (items == null) items = new LinkedHashMap<>();
		items.values().forEach(GlintProfile::normalize);
	}
}
