package com.nevin.marmalade.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.nevin.marmalade.Keybinds;
import com.nevin.marmalade.feature.ChestMemory;
import com.nevin.marmalade.feature.MapLimit;
import com.nevin.marmalade.feature.MapStore;
import com.nevin.marmalade.feature.Minimap;
import com.nevin.marmalade.feature.Waypoints;
import com.nevin.marmalade.feature.XaeroImport;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

/** Full-screen map of everywhere you've explored: drag to move, scroll to zoom, right-click for a waypoint. */
public class WorldMapScreen extends Screen {
	private static final float[] ZOOMS = {0.03125F, 0.0625F, 0.125F, 0.25F, 0.5F, 1F, 2F, 4F, 8F};
	private static int zoom = 5;
	private final @Nullable Screen parent;
	private double centerX;
	private double centerZ;
	private boolean dragged;
	/** The layer picked in a roofed dimension, or null for the one you're in. */
	private @Nullable Integer pickedLayer;

	public WorldMapScreen(@Nullable Screen parent) {
		super(Component.literal("World Map"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		if (minecraft.player != null && centerX == 0 && centerZ == 0) {
			centerX = minecraft.player.getX();
			centerZ = minecraft.player.getZ();
		}
	}

	private MapLimit.@Nullable Limit limit() {
		return MapLimit.here(minecraft);
	}

	/** The furthest you can zoom out: with a map limit, until all of it fits on screen. */
	private int minZoom() {
		MapLimit.Limit limit = limit();
		if (limit == null) {
			return 1;
		}
		// the extra far step only when that isn't too many map regions to keep loaded
		long regions = (limit.sizeX() / MapStore.REGION + 2L) * (limit.sizeZ() / MapStore.REGION + 2L);
		int min = regions <= 900 ? 0 : 1;
		while (min < ZOOMS.length - 1 && limit.sizeX() * ZOOMS[min + 1] <= width && limit.sizeZ() * ZOOMS[min + 1] <= height - 42) {
			min++;
		}
		return min;
	}

	private static double clampAxis(double center, double half, int min, int max) {
		return max - min <= half * 2 ? (min + max) / 2.0 : Math.clamp(center, min + half, max - half);
	}

	/** Keeps the view inside the map limit. */
	private void keepInside() {
		zoom = Math.max(zoom, minZoom());
		MapLimit.Limit limit = limit();
		if (limit != null) {
			// the bars at the top and bottom may cover the map, so allow a little past the edge there
			centerX = clampAxis(centerX, width / 2.0 / scale(), limit.minX(), limit.maxX());
			centerZ = clampAxis(centerZ, (height / 2.0 - 26) / scale(), limit.minZ(), limit.maxZ());
		}
	}

	private float scale() {
		return ZOOMS[zoom];
	}

	private double worldX(double screenX) {
		return centerX + (screenX - width / 2.0) / scale();
	}

	private double worldZ(double screenY) {
		return centerZ + (screenY - height / 2.0) / scale();
	}

	private int screenX(double worldX) {
		return (int) Math.round((worldX - centerX) * scale() + width / 2.0);
	}

	private int screenY(double worldZ) {
		return (int) Math.round((worldZ - centerZ) * scale() + height / 2.0);
	}

	/** Test runs: what's shown now. */
	public static int testZoom() {
		return zoom;
	}

	public int testLayer() {
		return layer();
	}

	private int layer() {
		return pickedLayer != null && Minimap.layer() != MapStore.WHOLE ? pickedLayer : Minimap.layer();
	}

	/** The nearest layer above (1) or below (-1) the one shown that has a map, or null. */
	private @Nullable Integer nextLayer(int way) {
		int from = layer(), mine = Minimap.layer();
		Integer best = null;
		if (mine != MapStore.WHOLE) {
			for (int i = -1; i < MapStore.layers().length; i++) {
				int other = i < 0 ? mine : MapStore.layers()[i];
				if ((other - from) * way > 0 && (best == null || (best - other) * way > 0)) {
					best = other;
				}
			}
		}
		return best;
	}

	private void showLayer(@Nullable Integer next) {
		if (next != null) {
			pickedLayer = next == Minimap.layer() ? null : next;
		}
	}

	private record Button(int x, int y, int w, String label, Runnable action) {
		boolean hit(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + 14;
		}
	}

	private static final String HIGHER = "Higher \u25B2", LOWER = "Lower \u25BC";

	private java.util.List<Button> buttons() {
		java.util.List<Button> list = new java.util.ArrayList<>();
		int x = width - 6;
		for (String label : labels()) {
			int w = font.width(label) + 10;
			x -= w;
			Runnable action = switch (label) {
				case "Close" -> this::onClose;
				case "Centre" -> () -> {
					centerX = minecraft.player.getX();
					centerZ = minecraft.player.getZ();
					pickedLayer = null;
				};
				case HIGHER -> () -> showLayer(nextLayer(1));
				case LOWER -> () -> showLayer(nextLayer(-1));
				case "Limit" -> () -> minecraft.gui.setScreen(new MapLimitScreen(this));
				default -> XaeroImport::start;
			};
			list.add(new Button(x, 5, w, label, action));
			x -= 4;
		}
		return list;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		int mx = g.mouseX();
		int my = g.mouseY();
		g.fill(0, 0, width, height, 0xFF0E0F12);
		if (minecraft.level == null || minecraft.player == null) {
			return;
		}
		if (!Minimap.hasSurface(minecraft.level)) {
			g.centeredText(font, Component.literal("No map here: this dimension has a roof"), width / 2, height / 2, 0xFF8A909C);
		} else {
			keepInside();
			drawRegions(g);
			drawLimit(g);
			drawMarkers(g, mx, my);
		}

		// top bar
		Ui.bar(g, 0, 0, width, 24, 0xC0101216);
		String where = Waypoints.dimensionName(Waypoints.currentDimension(minecraft));
		String part = com.nevin.marmalade.feature.Place.part();
		if (!part.isEmpty() && minecraft.getCurrentServer() != null) {
			// a second server behind the same address, with a map of its own
			where += " (" + part + ")";
		}
		if (layer() != MapStore.WHOLE) {
			int bottom = layer() * MapStore.LAYER;
			where += "  \u00b7  Y " + bottom + " to " + (bottom + MapStore.LAYER - 1);
		}
		Ui.text(g, font, Component.literal("World Map  \u00b7  " + where), 8, 8, 0xFFE0E3EA);
		for (Button b : buttons()) {
			boolean hover = b.hit(mx, my);
			Ui.button(g, b.x(), b.y(), b.w(), 14, hover, hover ? 0xFF4A6C99 : 0xFF3D5A80);
			Ui.label(g, font, Component.literal(b.label()), b.x() + b.w() / 2, b.y() + 3, 0xFFFFFFFF);
		}
		String status = XaeroImport.status();
		if (!status.isEmpty()) {
			Ui.text(g, font, Component.literal(status), 8 + font.width("World Map  \u00b7  " + where) + 14, 8, 0xFFF2B872);
		}

		// bottom bar
		Ui.bar(g, 0, height - 18, width, 18, 0xC0101216);
		float s = scale();
		String zoomText = s >= 1 ? Math.round(s) + "x" : "1:" + Math.round(1 / s);
		String cursor = String.format(Locale.ROOT, "X %d   Z %d      Zoom %s", (int) Math.floor(worldX(mx)), (int) Math.floor(worldZ(my)), zoomText);
		// the biome under the mouse
		String biome = my > 24 && my < height - 18
				? com.nevin.marmalade.feature.BiomeMap.nameAt(minecraft, (int) Math.floor(worldX(mx)), (int) Math.floor(worldZ(my))) : null;
		if (biome != null) {
			cursor += "      " + biome;
		}
		String other = com.nevin.marmalade.feature.PortalMemory.otherSide(Waypoints.currentDimension(minecraft), worldX(mx), worldZ(my));
		if (other != null) {
			cursor += "      \u2192 " + other;
		}
		Ui.text(g, font, Component.literal(cursor), 8, height - 13, 0xFFE0E3EA);
		String help = "Drag to move \u00b7 Scroll to zoom \u00b7 Right-click: new waypoint";
		if (font.width(cursor) + font.width(help) + 24 > width) {
			help = "Right-click: new waypoint";
		}
		if (font.width(cursor) + font.width(help) + 24 <= width) {
			Ui.text(g, font, Component.literal(help), width - 8 - font.width(help), height - 13, 0xFF8A909C);
		}
		super.extractRenderState(g);
	}

	private void drawRegions(GuiGraphicsExtractor g) {
		MapStore.beginFrame();
		int r0x = Math.floorDiv((int) Math.floor(worldX(0)), MapStore.REGION);
		int r1x = Math.floorDiv((int) Math.floor(worldX(width)), MapStore.REGION);
		int r0z = Math.floorDiv((int) Math.floor(worldZ(0)), MapStore.REGION);
		int r1z = Math.floorDiv((int) Math.floor(worldZ(height)), MapStore.REGION);
		MapLimit.Limit limit = limit();
		if (limit != null) {
			r0x = Math.max(r0x, Math.floorDiv(limit.minX(), MapStore.REGION));
			r1x = Math.min(r1x, Math.floorDiv(limit.maxX() - 1, MapStore.REGION));
			r0z = Math.max(r0z, Math.floorDiv(limit.minZ(), MapStore.REGION));
			r1z = Math.min(r1z, Math.floorDiv(limit.maxZ() - 1, MapStore.REGION));
		}
		// from the middle outwards, so what you're looking at loads first
		int cx = Math.clamp(Math.floorDiv((int) Math.floor(centerX), MapStore.REGION), r0x, Math.max(r0x, r1x));
		int cz = Math.clamp(Math.floorDiv((int) Math.floor(centerZ), MapStore.REGION), r0z, Math.max(r0z, r1z));
		int rings = Math.max(Math.max(cx - r0x, r1x - cx), Math.max(cz - r0z, r1z - cz));
		int tint = Minimap.dayNightTint(minecraft);
		int glow = Minimap.glowTint(minecraft);
		int layer = layer();
		for (int ring = 0; ring <= rings; ring++) {
			for (int rx = Math.max(r0x, cx - ring); rx <= Math.min(r1x, cx + ring); rx++) {
				boolean side = Math.abs(rx - cx) == ring;
				for (int rz = cz - ring; rz <= cz + ring; rz += side || ring == 0 ? 1 : 2 * ring) {
					if (rz >= r0z && rz <= r1z) {
						if (layer != MapStore.WHOLE) {
							// what's known of the other layers, darker, where this one has nothing
							drawRegion(g, MapStore.WHOLE, rx, rz, 0xFF666666, 0);
						}
						drawRegion(g, layer, rx, rz, tint, glow);
					}
				}
			}
		}
	}

	private void drawRegion(GuiGraphicsExtractor g, int layer, int rx, int rz, int tint, int glow) {
		// zoomed out: the small copies keep memory low however far you zoom
		boolean small = scale() <= 0.25F;
		MapStore.Region region = small ? MapStore.regionForLod(layer, rx, rz) : MapStore.region(layer, rx, rz);
		if (region.empty) {
			return;
		}
		Identifier texture = small ? MapStore.lodTexture(minecraft, region) : MapStore.texture(minecraft, region);
		int size = small ? MapStore.LOD : MapStore.REGION;
		int x0 = screenX(rx * (double) MapStore.REGION);
		int z0 = screenY(rz * (double) MapStore.REGION);
		int x1 = screenX((rx + 1) * (double) MapStore.REGION);
		int z1 = screenY((rz + 1) * (double) MapStore.REGION);
		if (texture == null) {
			// still loading: a faint tile so the map doesn't look broken
			if (layer == MapStore.WHOLE) {
				g.fill(x0 + 1, z0 + 1, x1 - 1, z1 - 1, 0xFF15171C);
			}
			return;
		}
		g.blit(GuiPipeline.TEXTURED, texture, x0, z0, 0, 0, x1 - x0, z1 - z0, size, size, size, size, tint);
		// at night, what torches and lamps light up
		Identifier light = glow == 0 ? null : MapStore.glowTexture(minecraft, region, small);
		if (light != null) {
			g.blit(GuiPipeline.TEXTURED, light, x0, z0, 0, 0, x1 - x0, z1 - z0, size, size, size, size, glow);
		}
	}

	/** Covers what's past the map limit and draws a line along it. */
	private void drawLimit(GuiGraphicsExtractor g) {
		MapLimit.Limit limit = limit();
		if (limit == null) {
			return;
		}
		int x0 = Math.clamp(screenX(limit.minX()), -2, width + 2), x1 = Math.clamp(screenX(limit.maxX()), -2, width + 2);
		int y0 = Math.clamp(screenY(limit.minZ()), -2, height + 2), y1 = Math.clamp(screenY(limit.maxZ()), -2, height + 2);
		g.fill(0, 0, width, y0, 0xFF0E0F12);
		g.fill(0, y1, width, height, 0xFF0E0F12);
		g.fill(0, y0, x0, y1, 0xFF0E0F12);
		g.fill(x1, y0, width, y1, 0xFF0E0F12);
		g.fill(x0 - 1, y0 - 1, x1 + 1, y0, Minimap.LIMIT_LINE);
		g.fill(x0 - 1, y1, x1 + 1, y1 + 1, Minimap.LIMIT_LINE);
		g.fill(x0 - 1, y0, x0, y1, Minimap.LIMIT_LINE);
		g.fill(x1, y0, x1 + 1, y1, Minimap.LIMIT_LINE);
	}

	private com.nevin.marmalade.feature.PortalMemory.@Nullable Portal hoveredPortal;

	/** Where you've walked this session: a faint dotted line. */
	private void drawTrail(GuiGraphicsExtractor g) {
		if (!com.nevin.marmalade.feature.Trail.enabled()) {
			return;
		}
		TrailView view = new TrailView(centerX, centerZ, zoom, width, height, com.nevin.marmalade.feature.Trail.version());
		if (!view.equals(trailView)) {
			trailView = view;
			layOutTrail();
		}
		com.nevin.marmalade.hud.Dots.draw(g, trailDots, scale() >= 2 ? 2 : 1, 0xC0FFE27A);
	}

	/** What the trail's dots were last worked out for; they only move when the map does. */
	private record TrailView(double x, double z, int zoom, int width, int height, int version) {
	}

	private @Nullable TrailView trailView;
	private float[] trailDots = {};

	private void layOutTrail() {
		double[] prev = null;
		walked.clear();
		for (double[] p : com.nevin.marmalade.feature.Trail.here(minecraft)) {
			if (Double.isNaN(p[0])) {
				prev = null;
				continue;
			}
			double x1 = screenX(p[0]), y1 = screenY(p[1]);
			if (prev == null) {
				prev = new double[] {x1, y1};
			}
			// dots along the step, one every couple of pixels
			if (Math.max(x1, prev[0]) < 0 || Math.max(y1, prev[1]) < 0 || Math.min(x1, prev[0]) > width || Math.min(y1, prev[1]) > height) {
				prev[0] = x1;
				prev[1] = y1;
				continue; // off the screen
			}
			double len = Math.hypot(x1 - prev[0], y1 - prev[1]);
			int n = Math.max(1, (int) (len / 2));
			for (int i = 1; i <= n; i++) {
				int x = (int) Math.round(prev[0] + (x1 - prev[0]) * i / n);
				int y = (int) Math.round(prev[1] + (y1 - prev[1]) * i / n);
				if (x >= 0 && y >= 0 && x < width && y < height && !walked.get(y * width + x)) {
					walked.set(y * width + x);
					trail.add(x, y);
				}
			}
			prev[0] = x1;
			prev[1] = y1;
		}
		trailDots = trail.take();
	}

	private final com.nevin.marmalade.hud.Dots trail = new com.nevin.marmalade.hud.Dots();
	/** Screen pixels that already have a trail dot this frame. */
	private final java.util.BitSet walked = new java.util.BitSet();

	private long lookedAt;

	/** The buttons on offer. */
	private java.util.List<String> labels() {
		long now = System.currentTimeMillis();
		if (now - lookedAt > 500) {
			lookedAt = now;
			XaeroImport.look();
			MapStore.lookForLayers();
		}
		java.util.List<String> labels = new java.util.ArrayList<>(java.util.List.of("Close", "Centre", "Limit"));
		if (nextLayer(1) != null) {
			labels.add(HIGHER);
		}
		if (nextLayer(-1) != null) {
			labels.add(LOWER);
		}
		if (XaeroImport.offer() != XaeroImport.Offer.NONE) {
			labels.add(XaeroImport.offer() == XaeroImport.Offer.REDO ? "Redo Xaero Import" : "Import Xaero Map");
		}
		return labels;
	}

	private Waypoints.@Nullable Waypoint hoveredWaypoint;

	private void drawMarkers(GuiGraphicsExtractor g, int mx, int my) {
		hoveredPortal = null;
		hoveredWaypoint = null;
		drawTrail(g);
		String dimension = Waypoints.currentDimension(minecraft);
		String hoverName = null;
		int hx = 0;
		int hy = 0;
		for (Waypoints.Waypoint w : Waypoints.here()) {
			if (!Waypoints.shown(w) || !w.dimension.equals(dimension)) {
				continue;
			}
			int x = screenX(w.x + 0.5);
			int y = screenY(w.z + 0.5);
			g.fill(x - 5, y - 5, x + 5, y + 5, 0xFF000000);
			g.fill(x - 4, y - 4, x + 4, y + 4, w.color);
			String symbol = w.symbolOrInitial();
			g.centeredText(font, Component.literal(symbol), x, y - 3, brightness(w.color) > 0.6 ? 0xFF000000 : 0xFFFFFFFF);
			if (Math.abs(mx - x) <= 5 && Math.abs(my - y) <= 5) {
				hoverName = w.displayName() + "  (" + w.x + " " + w.y + " " + w.z + ")   (right-click: edit or share)";
				hoveredWaypoint = w;
				hx = x;
				hy = y;
			}
		}
		// Nether portals you've used, with where they lead
		if (com.nevin.marmalade.feature.PortalMemory.enabled()) {
			for (var portal : com.nevin.marmalade.feature.PortalMemory.here()) {
				if (!portal.dimension.equals(dimension)) {
					continue;
				}
				int x = screenX(portal.x + 0.5);
				int y = screenY(portal.z + 0.5);
				g.fill(x - 4, y - 6, x + 4, y + 6, 0xFF14081F);
				g.fill(x - 3, y - 5, x + 3, y + 5, 0xFF8A3DE0);
				g.fill(x - 1, y - 3, x + 1, y + 3, 0xFFD9A8FF);
				if (Math.abs(mx - x) <= 5 && Math.abs(my - y) <= 7) {
					hoverName = portal.label() + "   (right-click: forget)";
					hx = x;
					hy = y;
					hoveredPortal = portal;
					hoveredWaypoint = null;
				}
			}
		}
		var chest = ChestMemory.highlight;
		if (chest != null && chest.dimension().equals(dimension)) {
			int x = screenX(chest.pos().getX() + 0.5);
			int y = screenY(chest.pos().getZ() + 0.5);
			g.fill(x - 4, y - 4, x + 4, y + 4, 0xFF000000);
			g.fill(x - 3, y - 3, x + 3, y + 3, 0xFFFFB020);
		}
		// other players near you, as their faces
		if (com.nevin.marmalade.config.ConfigManager.get().minimap.players && minecraft.level != null) {
			for (var other : minecraft.level.players()) {
				if (!Minimap.shows(minecraft, other)) {
					continue;
				}
				int x = screenX(other.getX());
				int y = screenY(other.getZ());
				g.fill(x - 5, y - 5, x + 5, y + 5, 0xFF000000);
				net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, other.getSkin(), x - 4, y - 4, 8);
				if (Math.abs(mx - x) <= 5 && Math.abs(my - y) <= 5) {
					hoverName = other.getName().getString() + "  (" + (int) other.distanceTo(minecraft.player) + "m)" + in(other);
					hx = x;
					hy = y;
				}
			}
		}
		// you
		int px = screenX(minecraft.player.getX());
		int py = screenY(minecraft.player.getZ());
		com.nevin.marmalade.hud.PlayerArrow.draw(g, px, py, minecraft.player.getYRot() + 180, com.nevin.marmalade.hud.PlayerArrow.minimapSize() + 3);
		if (hoverName == null && Math.abs(mx - px) <= 6 && Math.abs(my - py) <= 6) {
			hoverName = "You" + in(minecraft.player);
			hx = px;
			hy = py;
		}
		if (hoverName != null) {
			int w = font.width(hoverName) + 8;
			// to the left of the marker when it wouldn't fit on the right
			int left = hx + 8 + w > width - 4 ? hx - 8 - w : hx + 8;
			Ui.bar(g, left, hy - 6, w, 13, 0xE0101216);
			Ui.text(g, font, Component.literal(hoverName), left + 4, hy - 3, 0xFFFFFFFF);
		}
	}

	/** " · Biome" for where someone is, or nothing when it isn't known. */
	private static String in(net.minecraft.world.entity.Entity entity) {
		String biome = com.nevin.marmalade.feature.BiomeMap.nameAt(entity);
		return biome == null ? "" : "  \u00b7  " + biome;
	}

	private static float brightness(int argb) {
		return (0.299F * ((argb >> 16) & 255) + 0.587F * ((argb >> 8) & 255) + 0.114F * (argb & 255)) / 255.0F;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		dragged = false;
		if (event.isLeftMouse()) {
			for (Button b : buttons()) {
				if (b.hit(event.x(), event.y())) {
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
					b.action().run();
					return true;
				}
			}
		}
		if (event.isRightMouse() && event.y() > 24 && event.y() < height - 18 && minecraft.player != null) {
			if (hoveredWaypoint != null) {
				minecraft.gui.setScreen(new WaypointEditScreen(this, hoveredWaypoint, false));
				return true;
			}
			if (hoveredPortal != null) {
				com.nevin.marmalade.feature.PortalMemory.forget(hoveredPortal);
				hoveredPortal = null;
				return true;
			}
			Waypoints.Waypoint w = Waypoints.create(minecraft);
			w.x = (int) Math.floor(worldX(event.x()));
			w.z = (int) Math.floor(worldZ(event.y()));
			minecraft.gui.setScreen(new WaypointEditScreen(this, w, true));
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (event.isLeftMouse()) {
			dragged = true;
			centerX -= dx / scale();
			centerZ -= dy / scale();
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (scrollY == 0) {
			return true; // sideways
		}
		// zoom around the cursor
		double wx = worldX(mx);
		double wz = worldZ(my);
		zoom = Math.clamp(zoom + (scrollY > 0 ? 1 : -1), minZoom(), ZOOMS.length - 1);
		centerX = wx - (mx - width / 2.0) / scale();
		centerZ = wz - (my - height / 2.0) / scale();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keybinds.WORLD_MAP.matches(event)) {
			onClose();
			return true;
		}
		if (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN) {
			showLayer(nextLayer(event.key() == InputConstants.KEY_PAGEUP ? 1 : -1));
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
