package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class FpsBoost implements ClientModInitializer {
	static final int ACCENT = 0xFF66FFAA;
	static KeyMapping menuKey, zoomKey, screenshotKey, perspectiveKey, addWaypointKey, clearWaypointsKey;

	static QualityCat quality;
	static HudCat hud;
	static VisualCat visual;
	static PvpCat pvp;

	static int frames = 0;
	static int fpsValue = 0;
	static long fpsStart = 0;
	static boolean zooming = false;
	static int normalFov = -1;
	static long hitMarkerUntil = 0;
	static boolean sprintToggledOn = false;
	static boolean autoPerspectiveActive = false;
	static final List<Waypoint> waypoints = new ArrayList<>();
	static final Set<UUID> knownPlayers = new HashSet<>();
	static boolean playerSetReady = false;
	static LocalPlayer lastPlayer = null;

	static class Waypoint {
		String name;
		double x, y, z;
		ResourceKey<Level> dim;

		Waypoint(String name, double x, double y, double z, ResourceKey<Level> dim) {
			this.name = name;
			this.x = x;
			this.y = y;
			this.z = z;
			this.dim = dim;
		}
	}

	@Override
	public void onInitializeClient() {
		menuKey = key("FPS Boost Menu", GLFW.GLFW_KEY_RIGHT_SHIFT);
		zoomKey = key("Zoom", GLFW.GLFW_KEY_C);
		screenshotKey = key("Ekran Goruntusu", GLFW.GLFW_KEY_F9);
		perspectiveKey = key("Perspektif Degistir", GLFW.GLFW_KEY_N);
		addWaypointKey = key("Waypoint Ekle", GLFW.GLFW_KEY_U);
		clearWaypointsKey = key("Waypointleri Temizle", GLFW.GLFW_KEY_P);

		quality = new QualityCat();
		hud = new HudCat();
		visual = new VisualCat();
		pvp = new PvpCat();

		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
		HudRenderCallback.EVENT.register((g, delta) -> renderHud(g));

		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (world.isClientSide() && pvp.hitIndicator.value) {
				hitMarkerUntil = System.currentTimeMillis() + 220;
			}
			return InteractionResult.PASS;
		});
	}

	void onTick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null) {
			lastPlayer = null;
			playerSetReady = false;
			return;
		}
		if (p != lastPlayer) {
			lastPlayer = p;
			playerSetReady = false;
			knownPlayers.clear();
		}

		while (menuKey.consumeClick()) {
			if (mc.screen == null) mc.setScreen(new BoostScreen());
		}

		quality.onTick(mc);
		pvp.applyIndicator(mc);

		if (visual.fullbright.value) {
			p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1000, 0, false, false, false));
		}

		if (mc.screen != null) return;

		long win = mc.getWindow().getWindow();
		boolean zoomDown = isKeyDown(win, zoomKey);
		if (zoomDown && !zooming) {
			normalFov = mc.options.fov().get();
			mc.options.fov().set((int) visual.zoomFov.value);
			zooming = true;
		} else if (!zoomDown && zooming) {
			if (normalFov > 0) mc.options.fov().set(normalFov);
			zooming = false;
		}

		while (screenshotKey.consumeClick()) {
			try {
				Screenshot.grab(mc.gameDirectory, null, mc.getMainRenderTarget(),
					msg -> mc.execute(() -> p.displayClientMessage(msg, false)));
			} catch (Throwable ignored) {
			}
		}

		while (perspectiveKey.consumeClick()) {
			CameraType c = mc.options.getCameraType();
			CameraType next = c == CameraType.FIRST_PERSON ? CameraType.THIRD_PERSON_BACK
				: c == CameraType.THIRD_PERSON_BACK ? CameraType.THIRD_PERSON_FRONT
				: CameraType.FIRST_PERSON;
			mc.options.setCameraType(next);
		}

		while (addWaypointKey.consumeClick()) {
			if (mc.level != null) {
				waypoints.add(new Waypoint("WP" + (waypoints.size() + 1), p.getX(), p.getY(), p.getZ(),
					mc.level.dimension()));
				p.displayClientMessage(Component.literal("Waypoint eklendi"), true);
			}
		}
		while (clearWaypointsKey.consumeClick()) {
			waypoints.clear();
			p.displayClientMessage(Component.literal("Waypointler silindi"), true);
		}

		if (pvp.toggleSprint.value) {
			while (mc.options.keySprint.consumeClick()) {
				sprintToggledOn = !sprintToggledOn;
			}
			if (sprintToggledOn && mc.options.keyUp.isDown() && !p.isShiftKeyDown()
					&& p.getFoodData().getFoodLevel() > 6) {
				p.setSprinting(true);
			}
		}

		if (pvp.autoPerspective.value) {
			if (p.isFallFlying() && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				autoPerspectiveActive = true;
			} else if (!p.isFallFlying() && autoPerspectiveActive
					&& mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				autoPerspectiveActive = false;
			}
		}

		if (pvp.playerNotifier.value && mc.level != null) {
			for (Player o : mc.level.players()) {
				if (o == p) continue;
				if (!knownPlayers.contains(o.getUUID())) {
					knownPlayers.add(o.getUUID());
					if (playerSetReady) {
						p.displayClientMessage(Component.literal(
							"Oyuncu yaklasti: " + o.getName().getString()), false);
					}
				}
			}
			playerSetReady = true;
		}
	}

						// =====================================================
	//  YARDIMCILAR
	// =====================================================
	static KeyMapping key(String name, int code) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping(
			name, InputConstants.Type.KEYSYM, code, "FPS Boost"));
	}

	static boolean isKeyDown(long win, KeyMapping km) {
		InputConstants.Key k = km.getKey();
		if (k.getType() != InputConstants.Type.KEYSYM) return km.isDown();
		return GLFW.glfwGetKey(win, k.getValue()) == GLFW.GLFW_PRESS;
	}

	static double[] project(Vec3 cam, float yawDeg, float pitchDeg, double fovDeg, int w, int h, double tx, double ty, double tz) {
		double yaw = Math.toRadians(yawDeg);
		double pit = Math.toRadians(pitchDeg);
		double sy = Math.sin(yaw);
		double cy = Math.cos(yaw);
		double sp = Math.sin(pit);
		double cp = Math.cos(pit);
		double rx = tx - cam.x;
		double ry = ty - cam.y;
		double rz = tz - cam.z;
		double zc = rx * (-sy * cp) + ry * (-sp) + rz * (cy * cp);
		if (zc < 0.05) return null;
		double xc = rx * (-cy) + rz * (-sy);
		double yc = rx * (-sy * sp) + ry * cp + rz * (cy * sp);
		double th = Math.tan(Math.toRadians(fovDeg) / 2.0);
		double aspect = (double) w / (double) h;
		double sx = w / 2.0 + (xc / (zc * th * aspect)) * (w / 2.0);
		double sy2 = h / 2.0 - (yc / (zc * th)) * (h / 2.0);
		return new double[] { sx, sy2 };
	}

	static void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
		int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
		if (steps > 1500 || steps < 0) return;
		if (steps == 0) {
			g.fill(x0, y0, x0 + 1, y0 + 1, color);
			return;
		}
		for (int i = 0; i <= steps; i++) {
			int x = x0 + (x1 - x0) * i / steps;
			int y = y0 + (y1 - y0) * i / steps;
			g.fill(x, y, x + 1, y + 1, color);
		}
	}

	// =====================================================
	//  AYAR SINIFLARI
	// =====================================================
	static class BoolSetting {
		final String name;
		boolean value;

		BoolSetting(String name, boolean value) {
			this.name = name;
			this.value = value;
		}
	}

	static class IntSetting {
		final String name;
		float value;
		final float min;
		final float max;

		IntSetting(String name, float value, float min, float max) {
			this.name = name;
			this.value = value;
			this.min = min;
			this.max = max;
		}
	}

	static abstract class Cat {
		final String title;
		final List<Object> rows = new ArrayList<>();

		Cat(String title) {
			this.title = title;
		}

		BoolSetting b(String n, boolean def) {
			BoolSetting s = new BoolSetting(n, def);
			rows.add(s);
			return s;
		}

		IntSetting f(String n, float def, float min, float max) {
			IntSetting s = new IntSetting(n, def, min, max);
			rows.add(s);
			return s;
		}
	}

	static class QualityCat extends Cat {
		BoolSetting fastGraphics = b("Hizli grafik", true);
		BoolSetting noClouds = b("Bulutlari kapat", true);
		BoolSetting minParticles = b("Partikulleri azalt", true);
		BoolSetting noShadows = b("Varlik golgesi kapat", true);
		BoolSetting noBiomeBlend = b("Biyom gecisi kapat", true);
		BoolSetting lowMipmap = b("Mipmap dusur", true);
		BoolSetting noVsync = b("VSync kapat", true);
		BoolSetting uncapFps = b("FPS siniri kaldir", false);
		IntSetting renderDist = f("Gorus mesafesi", 10f, 2f, 32f);
		IntSetting entityDist = f("Varlik mesafesi (%)", 75f, 25f, 500f);
		IntSetting maxFps = f("Max FPS", 240f, 30f, 260f);
		IntSetting guiScale = f("GUI olcegi (0=oto)", 0f, 0f, 4f);
		IntSetting gamma = f("Parlaklik", 50f, 0f, 100f);

		int tick = 0;
		boolean applied = false;

		QualityCat() {
			super("Kalite");
		}

		void onTick(Minecraft mc) {
			tick++;
			if (tick % 60 != 0 && applied) return;
			applied = true;
			Options o = mc.options;
			o.renderDistance().set((int) renderDist.value);
			o.entityDistanceScaling().set(entityDist.value / 100.0);
			if (fastGraphics.value) o.graphicsMode().set(GraphicsStatus.FAST);
			if (noClouds.value) o.cloudStatus().set(CloudStatus.OFF);
			if (minParticles.value) o.particles().set(ParticleStatus.MINIMAL);
			if (noShadows.value) o.entityShadows().set(false);
			if (noBiomeBlend.value) o.biomeBlendRadius().set(0);
			if (lowMipmap.value) o.mipmapLevels().set(0);
			o.enableVsync().set(!noVsync.value);
			o.framerateLimit().set(uncapFps.value ? 260 : (int) maxFps.value);
			o.guiScale().set((int) guiScale.value);
			o.gamma().set(gamma.value / 100.0);
		}
	}

	static class HudCat extends Cat {
		BoolSetting fps = b("FPS sayaci", true);
		BoolSetting ping = b("Ping", true);
		BoolSetting memory = b("RAM kullanimi", false);
		BoolSetting totemCounter = b("Totem sayaci", true);
		BoolSetting watermark = b("Isim yazisi", true);

		HudCat() {
			super("HUD");
		}
	}

	static class VisualCat extends Cat {
		BoolSetting fullbright = b("Fullbright", false);
		BoolSetting blockOverlay = b("Blok vurgusu", false);
		BoolSetting blockIndicator = b("Blok bilgisi", true);
		BoolSetting waypointsShow = b("Waypointleri goster", true);
		BoolSetting chunkBorders = b("Chunk sinirlari", false);
		BoolSetting crosshair = b("Ozel nisangah noktasi", false);
		IntSetting zoomFov = f("Zoom FOV", 25f, 5f, 70f);

		VisualCat() {
			super("Gorsel");
		}
	}

	static class PvpCat extends Cat {
		BoolSetting hitIndicator = b("Vurus gostergesi", true);
		BoolSetting hideAttackIndicator = b("Saldiri gostergesini gizle", false);
		BoolSetting toggleSprint = b("Toggle sprint", false);
		BoolSetting autoPerspective = b("Oto 3.sahis (elytra)", false);
		BoolSetting lowHealthWarn = b("Dusuk can uyarisi", true);
		IntSetting lowHealthThreshold = f("Uyari esigi (can)", 6f, 1f, 20f);
		BoolSetting playerNotifier = b("Oyuncu bildirimi", true);

		PvpCat() {
			super("PvP");
		}

		void applyIndicator(Minecraft mc) {
			mc.options.attackIndicator().set(
				hideAttackIndicator.value ? AttackIndicatorStatus.OFF : AttackIndicatorStatus.CROSSHAIR);
		}
	}

	// =====================================================
	//  HUD CIZIMI
	// =====================================================
	static void renderHud(GuiGraphics g) {
		Minecraft mc = Minecraft.getInstance();
		frames++;
		long now = System.currentTimeMillis();
		if (now - fpsStart >= 1000) {
			fpsValue = frames;
			frames = 0;
			fpsStart = now;
		}
		if (mc.player == null || mc.options.hideGui) return;
		LocalPlayer me = mc.player;
		int sw = mc.getWindow().getGuiScaledWidth();
		int sh = mc.getWindow().getGuiScaledHeight();

		if (hud.watermark.value) {
			String t = "FPS Boost";
			g.fill(3, 3, 3 + mc.font.width(t) + 8, 15, 0xA0101810);
			g.fill(3, 3, 5, 15, ACCENT);
			g.drawString(mc.font, t, 8, 6, ACCENT);
		}

			List<String> lines = new ArrayList<>();
		if (hud.fps.value) lines.add("FPS: " + fpsValue);
		if (hud.ping.value && mc.getConnection() != null) {
			PlayerInfo pi = mc.getConnection().getPlayerInfo(me.getUUID());
			if (pi != null) lines.add("Ping: " + pi.getLatency() + " ms");
		}
		if (hud.memory.value) {
			Runtime rt = Runtime.getRuntime();
			long used = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
			long max = rt.maxMemory() / 1048576L;
			lines.add("RAM: " + used + " / " + max + " MB");
		}
		if (hud.totemCounter.value) {
			int n = 0;
			for (int i = 0; i < me.getInventory().getContainerSize(); i++) {
				ItemStack st = me.getInventory().getItem(i);
				if (st.is(Items.TOTEM_OF_UNDYING)) n += st.getCount();
			}
			lines.add("Totem: " + n);
		}
		int iy = 20;
		for (String line : lines) {
			int w = mc.font.width(line) + 6;
			g.fill(3, iy, 3 + w, iy + 11, 0x90000000);
			g.drawString(mc.font, line, 8, iy + 2, 0xFFE0E0E0);
			iy += 11;
		}

		if (visual.blockIndicator.value && mc.hitResult instanceof BlockHitResult bhr
				&& mc.level != null && !bhr.getBlockPos().equals(BlockPos.ZERO)) {
			BlockPos bp = bhr.getBlockPos();
			BlockState st = mc.level.getBlockState(bp);
			if (!st.isAir()) {
				String t = st.getBlock().getName().getString() + "  " + bp.getX() + " " + bp.getY() + " " + bp.getZ();
				g.drawString(mc.font, t, sw / 2 - mc.font.width(t) / 2, sh / 2 + 14, ACCENT);
			}
		}

		if (visual.blockOverlay.value && mc.hitResult instanceof BlockHitResult bhr && mc.level != null) {
			BlockPos bp = bhr.getBlockPos();
			if (!mc.level.getBlockState(bp).isAir()) {
				drawBoxAt(g, mc, me, bp.getX(), bp.getY(), bp.getZ(), 1.0, 0x8066FFAA, sw, sh);
			}
		}

		if (visual.chunkBorders.value && mc.level != null) {
			int cx = (me.blockPosition().getX() >> 4) * 16;
			int cz = (me.blockPosition().getZ() >> 4) * 16;
			Vec3 cam = me.getEyePosition();
			float yaw = me.getViewYRot(1f);
			float pitch = me.getViewXRot(1f);
			double fov = mc.options.fov().get();
			int[][] corners = { { cx, cz }, { cx + 16, cz }, { cx, cz + 16 }, { cx + 16, cz + 16 } };
			double baseY = me.getY();
			for (int[] c : corners) {
				double[] p0 = project(cam, yaw, pitch, fov, sw, sh, c[0], baseY - 6, c[1]);
				double[] p1 = project(cam, yaw, pitch, fov, sw, sh, c[0], baseY + 6, c[1]);
				if (p0 != null && p1 != null) {
					drawLine(g, (int) p0[0], (int) p0[1], (int) p1[0], (int) p1[1], 0xFFFFFF55);
				}
			}
		}

		if (visual.waypointsShow.value && mc.level != null) {
			Vec3 cam = me.getEyePosition();
			float yaw = me.getViewYRot(1f);
			float pitch = me.getViewXRot(1f);
			double fov = mc.options.fov().get();
			for (Waypoint wp : waypoints) {
				if (!wp.dim.equals(mc.level.dimension())) continue;
				double[] sp = project(cam, yaw, pitch, fov, sw, sh, wp.x, wp.y + 1, wp.z);
				if (sp == null) continue;
				int x = (int) sp[0];
				int y = (int) sp[1];
				double dist = me.position().distanceTo(new Vec3(wp.x, wp.y, wp.z));
				String t = wp.name + " (" + (int) dist + "m)";
				g.fill(x - 3, y - 3, x + 3, y + 3, 0xFFFFCC55);
				g.drawString(mc.font, t, x - mc.font.width(t) / 2, y - 14, 0xFFFFCC55);
			}
		}

		if (visual.crosshair.value) {
			int cx = sw / 2;
			int cy = sh / 2;
			g.fill(cx - 1, cy - 1, cx + 1, cy + 1, ACCENT);
		}

		if (pvp.hitIndicator.value && now < hitMarkerUntil) {
			int cx = sw / 2;
			int cy = sh / 2;
			int a = (int) (255 * (hitMarkerUntil - now) / 220.0);
			int col = (a << 24) | 0xFF4444;
			g.fill(cx - 12, cy - 1, cx - 6, cy + 1, col);
			g.fill(cx + 6, cy - 1, cx + 12, cy + 1, col);
			g.fill(cx - 1, cy - 12, cx + 1, cy - 6, col);
			g.fill(cx - 1, cy + 6, cx + 1, cy + 12, col);
		}

		if (pvp.lowHealthWarn.value && me.getHealth() <= pvp.lowHealthThreshold.value && me.isAlive()) {
			float pulse = (float) (Math.sin(now / 150.0) * 0.5 + 0.5);
			int a = (int) (70 * pulse);
			int col = (a << 24) | 0xFF0000;
			g.fill(0, 0, sw, 4, col);
			g.fill(0, sh - 4, sw, sh, col);
			g.fill(0, 0, 4, sh, col);
			g.fill(sw - 4, 0, sw, sh, col);
		}
	}

	static void drawBoxAt(GuiGraphics g, Minecraft mc, LocalPlayer me, double bx, double by, double bz,
			double size, int color, int sw, int sh) {
		Vec3 cam = me.getEyePosition();
		float yaw = me.getViewYRot(1f);
		float pitch = me.getViewXRot(1f);
		double fov = mc.options.fov().get();
		double minX = 1e9, minY = 1e9, maxX = -1e9, maxY = -1e9;
		for (int i = 0; i < 8; i++) {
			double cx = bx + ((i & 1) == 0 ? 0 : size);
			double cy = by + ((i & 2) == 0 ? 0 : size);
			double cz = bz + ((i & 4) == 0 ? 0 : size);
			double[] sp = project(cam, yaw, pitch, fov, sw, sh, cx, cy, cz);
			if (sp == null) return;
			minX = Math.min(minX, sp[0]);
			minY = Math.min(minY, sp[1]);
			maxX = Math.max(maxX, sp[0]);
			maxY = Math.max(maxY, sp[1]);
		}
		if (maxX - minX > sw * 3 || maxY - minY > sh * 3) return;
		g.fill((int) minX, (int) minY, (int) maxX, (int) minY + 1, color);
		g.fill((int) minX, (int) maxY, (int) maxX, (int) maxY + 1, color);
		g.fill((int) minX, (int) minY, (int) minX + 1, (int) maxY, color);
		g.fill((int) maxX, (int) minY, (int) maxX + 1, (int) maxY, color);
	}

	// =====================================================
	//  MENU (sekmeli, kaydirmali)
	// =====================================================
	static Cat[] CATS() {
		return new Cat[] { quality, hud, visual, pvp };
	}

	static class Row {
		final int type;
		final Object setting;
		final int y;

		Row(int type, Object setting, int y) {
			this.type = type;
			this.setting = setting;
			this.y = y;
		}
	}

	public static class BoostScreen extends Screen {
		static int tabIndex = 0;
		double scroll = 0;
		int pw, px, top, bottom;
		IntSetting dragSetting = null;

		public BoostScreen() {
			super(Component.literal("FPS Boost"));
		}

		@Override
		public boolean isPauseScreen() {
			return false;
		}

		private void calc() {
			pw = Math.min(280, this.width - 8);
			px = (this.width - pw) / 2;
			top = 40;
			bottom = this.height - 6;
		}

		@Override
		protected void init() {
			calc();
			Cat[] cats = CATS();
			int tabW = pw / cats.length;
			for (int t = 0; t < cats.length; t++) {
				final int idx = t;
				addRenderableWidget(Button.builder(Component.literal(cats[t].title), b -> {
					tabIndex = idx;
					scroll = 0;
				}).bounds(px + t * tabW, 6, tabW - 2, 18).build());
			}
			addRenderableWidget(Button.builder(Component.literal("Kapat"), b -> onClose())
				.bounds(px, bottom + 0, 0, 0).build()).visible = false;
		}

		private List<Row> rows() {
			List<Row> list = new ArrayList<>();
			Cat cat = CATS()[tabIndex];
			int y = 0;
			for (Object o : cat.rows) {
				list.add(new Row(o instanceof BoolSetting ? 0 : 1, o, y));
				y += 16;
			}
			return list;
		}

							@Override
		public void render(GuiGraphics g, int mx, int my, float pt) {
			calc();
			g.fill(0, 0, this.width, this.height, 0x99000000);
			g.fill(px, top, px + pw, bottom, 0xD00C0816);
			List<Row> rows = rows();
			int contentH = rows.isEmpty() ? 0 : rows.get(rows.size() - 1).y + 16;
			double maxScroll = Math.max(0, contentH - (bottom - top));
			if (scroll > maxScroll) scroll = maxScroll;
			if (scroll < 0) scroll = 0;
			g.enableScissor(px, top, px + pw, bottom);
			for (Row r : rows) {
				int ry = top + r.y - (int) scroll;
				if (ry + 15 < top || ry > bottom) continue;
				drawRow(g, r, ry);
			}
			g.disableScissor();
			super.render(g, mx, my, pt);
		}

		private void drawRow(GuiGraphics g, Row r, int ry) {
			if (r.type == 0) {
				BoolSetting b = (BoolSetting) r.setting;
				g.fill(px + 4, ry, px + pw - 4, ry + 14, 0xFF14102A);
				g.drawString(this.font, b.name, px + 8, ry + 3, 0xFFCCCCCC);
				String t = b.value ? "ACIK" : "KAPALI";
				g.drawString(this.font, t, px + pw - 10 - this.font.width(t), ry + 3,
					b.value ? 0xFF7CFFB0 : 0xFFFF7C7C);
			} else {
				IntSetting f = (IntSetting) r.setting;
				int x0 = px + 4;
				int x1 = px + pw - 4;
				g.fill(x0, ry, x1, ry + 14, 0xFF14102A);
				float frac = (f.value - f.min) / (f.max - f.min);
				g.fill(x0, ry, x0 + (int) ((x1 - x0) * frac), ry + 14, 0xFF2F6B55);
				g.drawString(this.font, f.name + ": " + String.format("%.0f", f.value), x0 + 4, ry + 3, 0xFFFFFFFF);
			}
		}

		private void setSlider(IntSetting fs, double mx) {
			double x0 = px + 4;
			double x1 = px + pw - 4;
			double frac = Math.max(0.0, Math.min(1.0, (mx - x0) / (x1 - x0)));
			fs.value = (float) (fs.min + frac * (fs.max - fs.min));
		}

		@Override
		public boolean mouseClicked(double mx, double my, int button) {
			calc();
			dragSetting = null;
			if (my >= top && my < bottom && mx >= px && mx < px + pw) {
				for (Row r : rows()) {
					int ry = top + r.y - (int) scroll;
					if (r.type == 1 && my >= ry && my < ry + 14) {
						dragSetting = (IntSetting) r.setting;
						setSlider(dragSetting, mx);
						return true;
					}
				}
			}
			return super.mouseClicked(mx, my, button);
		}

		@Override
		public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
			if (dragSetting != null) {
				setSlider(dragSetting, mx);
				return true;
			}
			return super.mouseDragged(mx, my, button, dx, dy);
		}

		@Override
		public boolean mouseReleased(double mx, double my, int button) {
			if (dragSetting != null) {
				dragSetting = null;
				return true;
			}
			if (my >= top && my < bottom && mx >= px && mx < px + pw) {
				for (Row r : rows()) {
					int ry = top + r.y - (int) scroll;
					if (r.type == 0 && my >= ry && my < ry + 14) {
						((BoolSetting) r.setting).value = !((BoolSetting) r.setting).value;
						return true;
					}
				}
			}
			return super.mouseReleased(mx, my, button);
		}

		@Override
		public boolean mouseScrolled(double mx, double my, double sx, double sy) {
			scroll -= sy * 14;
			return true;
		}
	}
}
