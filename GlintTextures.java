package com.glintforge.render;

import com.glintforge.config.GlintConfig;
import com.glintforge.config.GlintProfile;
import com.glintforge.util.Colors;
import java.io.InputStream;
import java.util.List;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import net.minecraft.client.MinecraftClient;

/**
 * Animated glint. Instead of touching render internals, this replaces the vanilla glint
 * textures with dynamic ones that are regenerated every client tick. The vanilla glint
 * pattern is kept as a brightness mask, so tinted glints still look like glint.
 *
 * Per-item profiles are stored in the config and shown in the menu. Applying them in the
 * world needs a render hook that knows which item is being drawn; see README.
 */
public final class GlintTextures {
	private static final Identifier ITEM_ID = Identifier.ofVanilla("textures/misc/enchanted_glint_item.png");
	private static final Identifier ENTITY_ID = Identifier.ofVanilla("textures/misc/enchanted_glint_entity.png");
	private static final Identifier ARMOR_ID = Identifier.ofVanilla("textures/misc/enchanted_glint_armor.png");
	private static final long START = System.nanoTime();

	private static GlintConfig active = new GlintConfig();
	private static Layer itemLayer;
	private static Layer entityLayer;
	private static Layer armorLayer;
	private static boolean loadFailed = false;

	private GlintTextures() {}

	private static final class Layer {
		final Identifier id;
		final int w, h;
		final int[] vanilla;      // original ARGB pixels
		final float[] intensity;  // 0..1 brightness mask from the vanilla pattern
		NativeImageBackedTexture tex;

		Layer(Identifier id, int w, int h, int[] vanilla, float[] intensity) {
			this.id = id;
			this.w = w;
			this.h = h;
			this.vanilla = vanilla;
			this.intensity = intensity;
		}
	}

	public static void setActive(GlintConfig config) {
		active = config;
	}

	public static double time() {
		return (System.nanoTime() - START) / 1_000_000_000.0;
	}

	/** Called every client tick (and from the menu every frame for smooth previews). */
	public static void tick(MinecraftClient mc) {
		if (loadFailed || mc == null || mc.getTextureManager() == null) return;
		try {
			if (itemLayer == null) itemLayer = load(mc, ITEM_ID);
			if (entityLayer == null && mc.getResourceManager().getResource(ENTITY_ID).isPresent()) entityLayer = load(mc, ENTITY_ID);
			if (armorLayer == null && mc.getResourceManager().getResource(ARMOR_ID).isPresent()) armorLayer = load(mc, ARMOR_ID);
		} catch (Exception e) {
			loadFailed = true;
			System.err.println("[Glint Forge] Could not load vanilla glint textures: " + e);
			return;
		}
		double t = time();
		update(mc, itemLayer, heldProfile(mc), t);
		if (entityLayer != null) update(mc, entityLayer, active.global, t);
		if (armorLayer != null) update(mc, armorLayer, wornProfile(mc), t);
	}

	/** In per-item mode every item glint takes the look of the item in your hand. */
	private static GlintProfile heldProfile(MinecraftClient mc) {
		if (mc.player == null) return active.global;
		return firstProfile(mc.player.getMainHandStack(), mc.player.getOffHandStack());
	}

	/** Same for armor: the first worn piece with its own look wins. */
	private static GlintProfile wornProfile(MinecraftClient mc) {
		if (mc.player == null) return active.global;
		return firstProfile(mc.player.getEquippedStack(EquipmentSlot.CHEST), mc.player.getEquippedStack(EquipmentSlot.LEGS),
				mc.player.getEquippedStack(EquipmentSlot.HEAD), mc.player.getEquippedStack(EquipmentSlot.FEET));
	}

	private static GlintProfile firstProfile(ItemStack... stacks) {
		if (active.perItem) {
			for (ItemStack stack : stacks) {
				if (!stack.hasGlint()) continue;
				GlintProfile p = active.items.get(Registries.ITEM.getId(stack.getItem()).toString());
				if (p != null) return p;
			}
		}
		return active.global;
	}

	private static Layer load(MinecraftClient mc, Identifier id) throws Exception {
		try (InputStream in = mc.getResourceManager().open(id); NativeImage src = NativeImage.read(in)) {
			int w = src.getWidth(), h = src.getHeight();
			int[] vanilla = new int[w * h];
			float[] intensity = new float[w * h];
			float max = 0.0001f;
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					int argb = src.getColorArgb(x, y);
					vanilla[y * w + x] = argb;
					float a = (argb >>> 24) / 255f;
					float r = ((argb >> 16) & 0xFF) / 255f;
					float g = ((argb >> 8) & 0xFF) / 255f;
					float b = (argb & 0xFF) / 255f;
					float lum = (0.299f * r + 0.587f * g + 0.114f * b) * a;
					intensity[y * w + x] = lum;
					if (lum > max) max = lum;
				}
			}
			for (int i = 0; i < intensity.length; i++) intensity[i] = Math.min(1f, intensity[i] / max);
			return new Layer(id, w, h, vanilla, intensity);
		}
	}

	private static void update(MinecraftClient mc, Layer layer, GlintProfile p, double t) {
		TextureManager tm = mc.getTextureManager();
		// A resource reload brings the vanilla texture back, so re-claim the slot if needed.
		if (layer.tex == null || tm.getTexture(layer.id) != layer.tex) {
			NativeImage img = new NativeImage(layer.w, layer.h, false);
			NativeImageBackedTexture tex = new RepeatingTexture(() -> "glintforge/" + layer.id.getPath(), img);
			// Glint scrolls past the texture edges, so it must repeat and stay smooth.
			tm.registerTexture(layer.id, tex);
			layer.tex = tex;
		}
		NativeImage img = layer.tex.getImage();
		if (img == null) return;
		fill(img, layer, p, t);
		layer.tex.upload();
	}

	private static void fill(NativeImage img, Layer layer, GlintProfile p, double t) {
		int w = layer.w, h = layer.h;
		float pulse = pulseFactor(p, t);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int i = y * w + x;
				int argb;
				if (p.mode == GlintProfile.Mode.VANILLA) {
					argb = layer.vanilla[i];
				} else if (p.mode == GlintProfile.Mode.PAINTED) {
					int c = p.paint[(y % 16) * 16 + (x % 16)];
					int a = c >>> 24;
					argb = a == 0 ? 0 : (a << 24) | Colors.scale(c & 0xFFFFFF, pulse);
				} else {
					int rgb = colorAt(p, x / (float) w, y / (float) h, t);
					int a = layer.vanilla[i] >>> 24;
					argb = (a << 24) | Colors.scale(rgb, layer.intensity[i]);
				}
				img.setColorArgb(x, y, argb);
			}
		}
	}

	public static float pulseFactor(GlintProfile p, double t) {
		if (!p.pulse) return 1f;
		return (float) (0.55 + 0.45 * (0.5 + 0.5 * Math.sin(t * p.speed * 2.5)));
	}

	/**
	 * The animated color of a profile at a spot (u, v in 0..1) at time t seconds.
	 * Used for both the texture and the menu previews.
	 */
	public static int colorAt(GlintProfile p, float u, float v, double t) {
		float diag = (u + v) * 0.5f;
		int rgb;
		switch (p.mode) {
			case SOLID -> rgb = p.color;
			case RAINBOW -> rgb = Colors.hsv((float) (diag + t * p.speed * 0.15), 1f, 1f);
			case GRADIENT -> rgb = gradient(p.stops, (float) (diag - t * p.speed * 0.12));
			default -> rgb = 0xA050E0; // approximate vanilla purple for previews
		}
		return Colors.scale(rgb, pulseFactor(p, t));
	}

	/** Cyclic gradient: the last stop blends back into the first so it loops without a seam. */
	private static int gradient(List<Integer> stops, float pos) {
		int n = stops.size();
		if (n == 0) return 0xFFFFFF;
		if (n == 1) return stops.get(0);
		pos = pos - (float) Math.floor(pos);
		float f = pos * n;
		int i = (int) Math.floor(f) % n;
		float local = f - (float) Math.floor(f);
		return Colors.lerp(stops.get(i), stops.get((i + 1) % n), local);
	}
}
