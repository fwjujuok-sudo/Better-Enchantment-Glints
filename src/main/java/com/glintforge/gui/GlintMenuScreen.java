package com.glintforge.gui;

import com.glintforge.GlintForgeClient;
import com.glintforge.config.GlintConfig;
import com.glintforge.config.GlintProfile;
import com.glintforge.config.GlintProfile.Mode;
import com.glintforge.render.GlintTextures;
import com.glintforge.util.Colors;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Identifier;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.Click;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.registry.Registries;
import net.minecraft.component.DataComponentTypes;

/**
 * The Z menu. Layout is built for a 427x240 scaled window (GUI scale 2 on a 854x480 window)
 * or larger. Everything is edited on a working copy; "Save" writes it to disk and makes it live.
 */
public class GlintMenuScreen extends Screen {
	// ---- layout ----
	private static final int LX = 6;          // left column x
	private static final int GRID_Y = 48;
	private static final int CELL = 24;
	private static final int COLS = 5;
	private static final int RX = 140;        // right column x
	private static final int WHEEL_Y = 50;
	private static final int R = 44;          // wheel radius
	private static final int PAINT_CELL = 8;
	private static final int SPEED_W = 120;

	private static final int[] PRESETS = {
		0xFFFFFF, 0xFF3030, 0xFF9A20, 0xFFE83A, 0x3CFF5A,
		0x30F0FF, 0x3060FF, 0xA040FF, 0xFF60D0, 0xFFC83C
	};

	private static final String[] TOOL_TIERS = {"wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"};
	private static final String[] ARMOR_TIERS = {"leather", "copper", "chainmail", "iron", "golden", "diamond", "netherite"};
	private static final int POP_COLS = 4;

	/** One list per grid tile. Tiles with more than one entry open a dropdown. */
	private static final List<List<Item>> GROUPS = buildGroups();

	/** The variant picked in each tile. Static so it is remembered between openings. */
	private static final int[] PICKED = new int[GROUPS.size()];
	static {
		for (int i = 0; i < GROUPS.size(); i++) {
			// default to diamond where the tile has tiers
			PICKED[i] = GROUPS.get(i).size() > 1 ? GROUPS.get(i).size() - 2 : 0;
		}
	}

	private static List<List<Item>> buildGroups() {
		List<List<Item>> groups = new ArrayList<>();
		for (String kind : new String[] {"sword", "pickaxe", "axe", "shovel", "hoe", "spear"}) addGroup(groups, TOOL_TIERS, "_" + kind);
		List<Item> helmets = addGroup(groups, ARMOR_TIERS, "_helmet");
		Item turtle = Registries.ITEM.get(Identifier.ofVanilla("turtle_helmet"));
		helmets.add(0, turtle); // first, so diamond stays second from the end
		for (String kind : new String[] {"chestplate", "leggings", "boots"}) addGroup(groups, ARMOR_TIERS, "_" + kind);
		for (String id : new String[] {"bow", "crossbow", "trident", "mace", "shield", "elytra", "shears",
				"flint_and_steel", "fishing_rod", "enchanted_book"}) {
			addGroup(groups, new String[] {id}, "");
		}
		return groups;
	}

	private static List<Item> addGroup(List<List<Item>> groups, String[] names, String suffix) {
		List<Item> list = new ArrayList<>();
		for (String name : names) {
			Identifier id = Identifier.ofVanilla(name + suffix);
			if (Registries.ITEM.containsId(id)) list.add(Registries.ITEM.get(id));
		}
		if (!list.isEmpty()) groups.add(list);
		return list;
	}

	private enum Drag { NONE, WHEEL, VALUE, SPEED, PAINT }

	private final GlintConfig working;
	private final List<ItemStack> stacks = new ArrayList<>();
	private int open = -1; // tile whose dropdown is showing

	private int sel = 0;
	private int stopIdx = 0;
	private float hue = 0f, sat = 0f, val = 1f;
	private int brush = 0xFFFFFF;
	private Drag drag = Drag.NONE;
	private int paintButton = 0;
	private long savedAt = 0;

	public GlintMenuScreen() {
		super(Text.literal("Glint Forge"));
		this.working = GlintForgeClient.CONFIG.copy();
		for (int i = 0; i < GROUPS.size(); i++) stacks.add(glinting(picked(i)));
		GlintTextures.setActive(working); // live preview while the menu is open
		syncPicker();
	}

	// ------------------------------------------------------------ state helpers

	private static Item picked(int i) {
		return GROUPS.get(i).get(PICKED[i]);
	}

	private static ItemStack glinting(Item item) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	private String key(int i) {
		return Registries.ITEM.getId(picked(i)).toString();
	}

	private int popX() {
		return LX + COLS * CELL + 2;
	}

	private int popY() {
		int rows = (GROUPS.get(open).size() + POP_COLS - 1) / POP_COLS;
		return Math.min(GRID_Y + (open / COLS) * CELL, height - rows * CELL - 4);
	}

	private GlintProfile target() {
		if (!working.perItem) return working.global;
		return working.items.computeIfAbsent(key(sel), k -> working.global.copy());
	}

	private GlintProfile profileForTile(int i) {
		if (working.perItem) {
			GlintProfile p = working.items.get(key(i));
			if (p != null) return p;
		}
		return working.global;
	}

	private int currentColor() {
		GlintProfile p = target();
		return switch (p.mode) {
			case SOLID -> p.color;
			case GRADIENT -> p.stops.get(Math.min(stopIdx, p.stops.size() - 1));
			case PAINTED -> brush;
			default -> 0xFFFFFF;
		};
	}

	private void syncPicker() {
		float[] hsv = Colors.toHsv(currentColor());
		hue = hsv[0];
		sat = hsv[1];
		val = hsv[2];
	}

	private void applyColor(int rgb) {
		float[] hsv = Colors.toHsv(rgb);
		hue = hsv[0];
		sat = hsv[1];
		val = hsv[2];
		applyPicker();
	}

	private void applyPicker() {
		int rgb = Colors.hsv(hue, sat, val);
		GlintProfile p = target();
		switch (p.mode) {
			case SOLID -> p.color = rgb;
			case GRADIENT -> p.stops.set(Math.min(stopIdx, p.stops.size() - 1), rgb);
			case PAINTED -> brush = rgb;
			default -> { }
		}
	}

	private boolean pickerVisible() {
		Mode m = target().mode;
		return m == Mode.SOLID || m == Mode.GRADIENT || m == Mode.PAINTED;
	}

	private int wheelX() {
		return target().mode == Mode.PAINTED ? RX + 16 * PAINT_CELL + 8 : RX;
	}

	// ------------------------------------------------------------ widgets

	@Override
	protected void init() {
		// Top bar. Save comes first.
		addDrawableChild(ButtonWidget.builder(Text.literal("Save"), b -> save())
			.dimensions(6, 4, 56, 18).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Reset"), b -> {
			target().mode = Mode.VANILLA;
			syncPicker();
			clearAndInit();
		}).dimensions(66, 4, 56, 18).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> close())
			.dimensions(126, 4, 56, 18).build());

		// All items / per item
		addDrawableChild(ButtonWidget.builder(
				Text.literal(working.perItem ? "Mode: Per item" : "Mode: All items"), b -> {
					working.perItem = !working.perItem;
					syncPicker();
					clearAndInit();
				})
			.dimensions(LX, GRID_Y + 4 * CELL + 6, COLS * CELL, 16).build());

		if (working.perItem && GROUPS.get(sel).size() > 1) {
			addDrawableChild(ButtonWidget.builder(Text.literal("Copy to variants"), b -> {
				GlintProfile source = target();
				for (Item item : GROUPS.get(sel)) {
					working.items.put(Registries.ITEM.getId(item).toString(), source.copy());
				}
				clearAndInit();
			}).dimensions(LX, GRID_Y + 4 * CELL + 38, COLS * CELL, 16).build());
		}

		// Type tabs
		Mode[] modes = {Mode.SOLID, Mode.GRADIENT, Mode.RAINBOW, Mode.PAINTED};
		String[] names = {"Solid", "Gradient", "Rainbow", "Paint"};
		int tw = Math.max(40, Math.min(70, (width - RX - 6) / 4 - 2));
		for (int i = 0; i < modes.length; i++) {
			final Mode m = modes[i];
			String label = (target().mode == m ? "> " : "") + names[i];
			addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
				target().mode = m;
				syncPicker();
				clearAndInit();
			}).dimensions(RX + i * (tw + 2), 28, tw, 16).build());
		}

		GlintProfile p = target();
		if (p.mode == Mode.GRADIENT) {
			addDrawableChild(ButtonWidget.builder(Text.literal("+ Stop"), b -> {
				if (p.stops.size() < 6) {
					p.stops.add(Colors.hsv((float) Math.random(), 1f, 1f));
					stopIdx = p.stops.size() - 1;
					syncPicker();
					clearAndInit();
				}
			}).dimensions(RX + 126, 144, 44, 16).build());
			addDrawableChild(ButtonWidget.builder(Text.literal("- Stop"), b -> {
				if (p.stops.size() > 2) {
					p.stops.remove(Math.min(stopIdx, p.stops.size() - 1));
					stopIdx = Math.max(0, Math.min(stopIdx, p.stops.size() - 1));
					syncPicker();
					clearAndInit();
				}
			}).dimensions(RX + 172, 144, 44, 16).build());
		}

		if (p.mode != Mode.VANILLA) {
			int px = p.mode == Mode.PAINTED ? RX + 136 : RX + 130;
			int py = p.mode == Mode.PAINTED ? 182 : 170;
			addDrawableChild(ButtonWidget.builder(Text.literal("Pulse: " + (p.pulse ? "on" : "off")), b -> {
				p.pulse = !p.pulse;
				clearAndInit();
			}).dimensions(px, py, 64, 16).build());
		}

		if (p.mode == Mode.PAINTED) {
			addDrawableChild(ButtonWidget.builder(Text.literal("Clear"), b -> java.util.Arrays.fill(p.paint, 0))
				.dimensions(RX, 182, 60, 16).build());
			addDrawableChild(ButtonWidget.builder(Text.literal("Fill"), b ->
					java.util.Arrays.fill(p.paint, 0xFF000000 | brush))
				.dimensions(RX + 64, 182, 60, 16).build());
		}
	}

	private void save() {
		GlintForgeClient.CONFIG = working.copy();
		GlintForgeClient.CONFIG.save();
		savedAt = System.currentTimeMillis();
	}

	@Override
	public void removed() {
		// Unsaved edits are discarded: go back to what is saved.
		GlintTextures.setActive(GlintForgeClient.CONFIG);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	// ------------------------------------------------------------ rendering

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		GlintTextures.tick(client); // smooth preview animation while the menu is open
		double t = GlintTextures.time();

		ctx.drawText(textRenderer, "Glint Forge", width - 70, 9, 0xFFFFFFFF, true);
		if (System.currentTimeMillis() - savedAt < 1500) {
			ctx.drawText(textRenderer, "Saved!", 190, 9, 0xFF66FF66, true);
		}

		drawContents(ctx, mx, my, t);
		if (open >= 0) drawDropdown(ctx, mx, my);
	}

	private void drawContents(DrawContext ctx, int mx, int my, double t) {
		drawGrid(ctx, mx, my, t);

		GlintProfile p = target();
		String who = working.perItem ? "Editing: " + stacks.get(sel).getName().getString() : "Editing: all items";
		ctx.drawText(textRenderer, who, LX, GRID_Y + 4 * CELL + 26, 0xFFFFFFFF, true);

		if (p.mode == Mode.VANILLA) {
			ctx.drawText(textRenderer, "Vanilla glint. Pick a type above.", RX, 60, 0xFFAAAAAA, true);
			return;
		}

		if (pickerVisible()) {
			drawWheel(ctx);
			drawValueSlider(ctx);
			drawPresets(ctx);
		}
		if (p.mode == Mode.GRADIENT) drawStops(ctx, p);
		if (p.mode == Mode.PAINTED) {
			drawPainter(ctx, p);
		} else {
			drawSpeed(ctx, p);
			drawPreviewBar(ctx, p, t);
		}
	}

	private void drawGrid(DrawContext ctx, int mx, int my, double t) {
		ctx.drawText(textRenderer, "Items", LX, GRID_Y - 12, 0xFFFFFFFF, true);
		for (int i = 0; i < stacks.size(); i++) {
			int x = LX + (i % COLS) * CELL;
			int y = GRID_Y + (i / COLS) * CELL;
			GlintProfile tp = profileForTile(i);
			int glow = 0xFF000000 | GlintTextures.colorAt(tp, 0.5f, 0.5f, t);
			boolean chosen = working.perItem && i == sel;
			ctx.fill(x, y, x + CELL - 2, y + CELL - 2, chosen ? 0xFF505050 : 0xFF2A2A2A);
			// animated frame in the item's glint color
			int th = chosen ? 2 : 1;
			ctx.fill(x, y, x + CELL - 2, y + th, glow);
			ctx.fill(x, y + CELL - 2 - th, x + CELL - 2, y + CELL - 2, glow);
			ctx.fill(x, y, x + th, y + CELL - 2, glow);
			ctx.fill(x + CELL - 2 - th, y, x + CELL - 2, y + CELL - 2, glow);
			ctx.drawItem(stacks.get(i), x + 3, y + 3);
			if (GROUPS.get(i).size() > 1) ctx.fill(x + CELL - 7, y + CELL - 6, x + CELL - 4, y + CELL - 4, 0xFFFFFFFF);
		}
	}

	private void drawDropdown(DrawContext ctx, int mx, int my) {
		ctx.createNewRootLayer(); // draw above buttons and item icons
		List<Item> items = GROUPS.get(open);
		int rows = (items.size() + POP_COLS - 1) / POP_COLS;
		int px = popX(), py = popY();
		ctx.fill(px - 2, py - 2, px + POP_COLS * CELL, py + rows * CELL, 0xF0101010);
		String hovered = null;
		for (int i = 0; i < items.size(); i++) {
			int x = px + (i % POP_COLS) * CELL, y = py + (i / POP_COLS) * CELL;
			boolean over = mx >= x && mx < x + CELL - 2 && my >= y && my < y + CELL - 2;
			ctx.fill(x, y, x + CELL - 2, y + CELL - 2, over || i == PICKED[open] ? 0xFF606060 : 0xFF2A2A2A);
			ItemStack stack = glinting(items.get(i));
			ctx.drawItem(stack, x + 3, y + 3);
			if (over) hovered = stack.getName().getString();
		}
		if (hovered != null) ctx.drawText(textRenderer, hovered, px, py + rows * CELL + 4, 0xFFFFFFFF, true);
	}

	private void drawWheel(DrawContext ctx) {
		int cx = wheelX() + R, cy = WHEEL_Y + R;
		for (int dy = -R; dy < R; dy += 2) {
			for (int dx = -R; dx < R; dx += 2) {
				double d = Math.hypot(dx + 1, dy + 1);
				if (d > R) continue;
				float h = (float) ((Math.atan2(dy + 1, dx + 1) / (2 * Math.PI) + 1) % 1);
				int c = 0xFF000000 | Colors.hsv(h, (float) (d / R), val);
				ctx.fill(cx + dx, cy + dy, cx + dx + 2, cy + dy + 2, c);
			}
		}
		int mx = (int) (cx + Math.cos(hue * 2 * Math.PI) * sat * R);
		int my = (int) (cy + Math.sin(hue * 2 * Math.PI) * sat * R);
		ctx.fill(mx - 3, my - 3, mx + 3, my + 3, 0xFFFFFFFF);
		ctx.fill(mx - 2, my - 2, mx + 2, my + 2, 0xFF000000 | Colors.hsv(hue, sat, val));
	}

	private void drawValueSlider(DrawContext ctx) {
		int vx = wheelX() + 2 * R + 6, vh = 2 * R;
		for (int yy = 0; yy < vh; yy += 2) {
			float v = 1f - yy / (float) vh;
			ctx.fill(vx, WHEEL_Y + yy, vx + 8, WHEEL_Y + yy + 2, 0xFF000000 | Colors.hsv(hue, sat, v));
		}
		int my = WHEEL_Y + (int) ((1f - val) * vh);
		ctx.fill(vx - 2, my - 1, vx + 10, my + 1, 0xFFFFFFFF);
	}

	private void drawPresets(DrawContext ctx) {
		int sx = wheelX() + 2 * R + 20;
		for (int i = 0; i < PRESETS.length; i++) {
			int x = sx + (i % 2) * 16;
			int y = WHEEL_Y + (i / 2) * 16;
			ctx.fill(x - 1, y - 1, x + 15, y + 15, 0xFF000000);
			ctx.fill(x, y, x + 14, y + 14, 0xFF000000 | PRESETS[i]);
		}
	}

	private void drawStops(DrawContext ctx, GlintProfile p) {
		ctx.drawText(textRenderer, "Gradient stops (click one, then pick a color)", RX, 132, 0xFFAAAAAA, true);
		for (int i = 0; i < p.stops.size(); i++) {
			int x = RX + i * 20;
			boolean on = i == Math.min(stopIdx, p.stops.size() - 1);
			ctx.fill(x - 1, 143, x + 17, 161, on ? 0xFFFFFFFF : 0xFF000000);
			ctx.fill(x, 144, x + 16, 160, 0xFF000000 | p.stops.get(i));
		}
	}

	private void drawSpeed(DrawContext ctx, GlintProfile p) {
		ctx.drawText(textRenderer, String.format("Speed %.1fx", p.speed), RX, 164, 0xFFFFFFFF, true);
		ctx.fill(RX, 174, RX + SPEED_W, 180, 0xFF333333);
		int hx = RX + (int) ((p.speed - 0.1f) / 2.9f * SPEED_W);
		ctx.fill(hx - 2, 171, hx + 2, 183, 0xFFFFFFFF);
	}

	private void drawPreviewBar(DrawContext ctx, GlintProfile p, double t) {
		int bw = Math.max(40, width - RX - 6);
		ctx.drawText(textRenderer, "Preview", RX, 186, 0xFFAAAAAA, true);
		for (int x = 0; x < bw; x += 2) {
			float u = x / (float) bw;
			ctx.fill(RX + x, 197, RX + x + 2, 211, 0xFF000000 | GlintTextures.colorAt(p, u, u, t));
		}
	}

	private void drawPainter(DrawContext ctx, GlintProfile p) {
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				int c = p.paint[y * 16 + x];
				int bg = ((x + y) & 1) == 0 ? 0xFF1E1E1E : 0xFF262626;
				int px = RX + x * PAINT_CELL, py = WHEEL_Y + y * PAINT_CELL;
				ctx.fill(px, py, px + PAINT_CELL - 1, py + PAINT_CELL - 1, (c >>> 24) == 0 ? bg : 0xFF000000 | (c & 0xFFFFFF));
			}
		}
		ctx.drawText(textRenderer, "Left click paints, right click erases", RX, 202, 0xFFAAAAAA, true);
		ctx.drawText(textRenderer, "Brush", wheelX(), 142, 0xFFAAAAAA, true);
		ctx.fill(wheelX() + 34, 140, wheelX() + 50, 154, 0xFF000000 | brush);
	}

	// ------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		double mx = click.x(), my = click.y();
		if (open >= 0) { // the dropdown takes all clicks while it is showing
			List<Item> items = GROUPS.get(open);
			for (int i = 0; i < items.size(); i++) {
				int x = popX() + (i % POP_COLS) * CELL, y = popY() + (i / POP_COLS) * CELL;
				if (mx >= x && mx < x + CELL - 2 && my >= y && my < y + CELL - 2) {
					PICKED[open] = i;
					stacks.set(open, glinting(picked(open)));
					break;
				}
			}
			open = -1;
			stopIdx = 0;
			syncPicker();
			clearAndInit();
			return true;
		}
		if (super.mouseClicked(click, doubled)) return true;
		int button = click.button();
		GlintProfile p = target();

		// item grid
		for (int i = 0; i < stacks.size(); i++) {
			int x = LX + (i % COLS) * CELL, y = GRID_Y + (i / COLS) * CELL;
			if (mx >= x && mx < x + CELL - 2 && my >= y && my < y + CELL - 2) {
				sel = i;
				open = GROUPS.get(i).size() > 1 ? i : -1;
				syncPicker();
				clearAndInit();
				return true;
			}
		}
		if (p.mode == Mode.VANILLA) return false;

		if (pickerVisible()) {
			int cx = wheelX() + R, cy = WHEEL_Y + R;
			if (Math.hypot(mx - cx, my - cy) <= R) {
				drag = Drag.WHEEL;
				handleDrag(mx, my);
				return true;
			}
			int vx = wheelX() + 2 * R + 6;
			if (mx >= vx - 2 && mx <= vx + 10 && my >= WHEEL_Y && my <= WHEEL_Y + 2 * R) {
				drag = Drag.VALUE;
				handleDrag(mx, my);
				return true;
			}
			int sx = wheelX() + 2 * R + 20;
			for (int i = 0; i < PRESETS.length; i++) {
				int x = sx + (i % 2) * 16, y = WHEEL_Y + (i / 2) * 16;
				if (mx >= x && mx < x + 14 && my >= y && my < y + 14) {
					applyColor(PRESETS[i]);
					return true;
				}
			}
		}

		if (p.mode == Mode.GRADIENT) {
			for (int i = 0; i < p.stops.size(); i++) {
				int x = RX + i * 20;
				if (mx >= x && mx < x + 16 && my >= 144 && my < 160) {
					stopIdx = i;
					syncPicker();
					return true;
				}
			}
		}

		if (p.mode == Mode.PAINTED) {
			if (mx >= RX && mx < RX + 16 * PAINT_CELL && my >= WHEEL_Y && my < WHEEL_Y + 16 * PAINT_CELL) {
				drag = Drag.PAINT;
				paintButton = button;
				handleDrag(mx, my);
				return true;
			}
		} else if (mx >= RX - 2 && mx <= RX + SPEED_W + 2 && my >= 170 && my <= 184) {
			drag = Drag.SPEED;
			handleDrag(mx, my);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
		if (drag != Drag.NONE) {
			handleDrag(click.x(), click.y());
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		drag = Drag.NONE;
		return super.mouseReleased(click);
	}

	private void handleDrag(double mx, double my) {
		switch (drag) {
			case WHEEL -> {
				double dx = mx - (wheelX() + R), dy = my - (WHEEL_Y + R);
				sat = (float) Math.min(1.0, Math.hypot(dx, dy) / R);
				hue = (float) ((Math.atan2(dy, dx) / (2 * Math.PI) + 1) % 1);
				applyPicker();
			}
			case VALUE -> {
				val = Colors.clamp((float) (1.0 - (my - WHEEL_Y) / (2 * R)));
				applyPicker();
			}
			case SPEED -> target().speed = 0.1f + 2.9f * Colors.clamp((float) ((mx - RX) / SPEED_W));
			case PAINT -> {
				int cx = (int) ((mx - RX) / PAINT_CELL), cy = (int) ((my - WHEEL_Y) / PAINT_CELL);
				if (cx >= 0 && cx < 16 && cy >= 0 && cy < 16) {
					target().paint[cy * 16 + cx] = paintButton == 1 ? 0 : (0xFF000000 | brush);
				}
			}
			default -> { }
		}
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == GLFW.GLFW_KEY_Z) { // Z toggles the menu closed again
			close();
			return true;
		}
		return super.keyPressed(input);
	}
}
