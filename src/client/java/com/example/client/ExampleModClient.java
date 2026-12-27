name: Kedi5Client
on: [push, workflow_dispatch]
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 17 }
      - uses: gradle/actions/setup-gradle@v4
        with: { gradle-version: '8.8' }
      - name: Dosyalari olustur
        run: |
          mkdir -p $(dirname settings.gradle)
          cat > settings.gradle <<'EOF'
          pluginManagement {
            repositories { maven { url = 'https://maven.fabricmc.net/' }; gradlePluginPortal() }
          }
          rootProject.name = 'kedi5client'
          EOF
          mkdir -p $(dirname build.gradle)
          cat > build.gradle <<'EOF'
          plugins { id 'fabric-loom' version '1.6-SNAPSHOT' }
          version = '0.1.0'
          dependencies {
            minecraft 'com.mojang:minecraft:1.20.1'
            mappings 'net.fabricmc:yarn:1.20.1+build.10:v2'
            modImplementation 'net.fabricmc:fabric-loader:0.15.11'
            modImplementation 'net.fabricmc.fabric-api:fabric-api:0.92.2+1.20.1'
          }
          tasks.withType(JavaCompile).configureEach { options.release = 17; options.encoding = 'UTF-8' }
          EOF
          mkdir -p $(dirname src/main/resources/fabric.mod.json)
          cat > src/main/resources/fabric.mod.json <<'EOF'
          {
            "schemaVersion": 1, "id": "kedi5client", "version": "0.1.0", "name": "Kedi5Client",
            "environment": "client",
            "entrypoints": { "client": ["com.kedi5.Kedi5Client"] },
            "mixins": ["kedi5.mixins.json"],
            "depends": { "minecraft": "1.20.1", "fabric-api": "*" }
          }
          EOF
          mkdir -p $(dirname src/main/resources/kedi5.mixins.json)
          cat > src/main/resources/kedi5.mixins.json <<'EOF'
          {
            "required": true, "package": "com.kedi5.mixin", "compatibilityLevel": "JAVA_17",
            "client": ["WorldMixin", "ParticleMixin", "EntityMixin", "FogMixin", "CameraMixin", "OverlayMixin", "BossMixin", "HudMixin", "LabelMixin", "BeaconMixin", "TimeMixin"],
            "injectors": { "defaultRequire": 1 }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/Kedi5Client.java)
          cat > src/main/java/com/kedi5/Kedi5Client.java <<'EOF'
          package com.kedi5;
          import java.nio.file.*;
          import java.util.*;
          import net.fabricmc.api.ClientModInitializer;
          import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
          import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
          import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
          import net.fabricmc.loader.api.FabricLoader;
          import net.minecraft.client.MinecraftClient;
          import net.minecraft.client.gui.DrawContext;
          import net.minecraft.client.option.KeyBinding;
          import net.minecraft.entity.effect.StatusEffectInstance;
          import net.minecraft.entity.effect.StatusEffects;
          import net.minecraft.item.ItemStack;
          import org.lwjgl.glfw.GLFW;

          public class Kedi5Client implements ClientModInitializer {
            public static final String[] NAMES = {"Gunes/ay yok", "Bulut yok", "Yagmur yok", "Partikul yok", "Mob gizle",
              "Esya gizle", "Sis yok", "XP topu gizle", "Zirhlik gizle", "Ates perdesi yok", "Hasar sallanma yok",
              "FPS/CPS", "Koordinat", "Ping", "Saat", "Tus goster", "Zirh goster", "Iksir sure",
              "Toggle sprint", "Gece gorusu", "Zoom",
              "Bossbar yok", "Skor tablosu yok", "Isim etiketi yok", "Beacon isini yok", "Tablo/cerceve yok",
              "Vinyet yok", "Hep gunduz", "Hiz", "Sunucu IP", "RAM", "Yon", "Oyuncu sayisi", "Ok sayisi"};
            public static final boolean[] ON = new boolean[NAMES.length];
            private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kedi5.txt");
            private final Deque<Long> clicks = new ArrayDeque<>();
            private boolean wasDown, sprinting, vision;

            public static void save() {
              StringBuilder s = new StringBuilder();
              for (boolean b : ON) s.append(b ? '1' : '0');
              try { Files.writeString(FILE, s); } catch (Exception e) { e.printStackTrace(); }
            }

            private static void load() {
              ON[11] = true;
              try {
                String s = Files.readString(FILE);
                for (int i = 0; i < Math.min(s.length(), ON.length); i++) ON[i] = s.charAt(i) == '1';
              } catch (Exception ignored) { }
            }

            private static KeyBinding key(String name, int code) {
              return KeyBindingHelper.registerKeyBinding(new KeyBinding(name, code, "Kedi5Client"));
            }

            public void onInitializeClient() {
              load();
              KeyBinding menu = key("Kedi5 Menu", GLFW.GLFW_KEY_RIGHT_SHIFT);
              KeyBinding zoom = key("Kedi5 Zoom", GLFW.GLFW_KEY_C);
              ClientTickEvents.END_CLIENT_TICK.register(c -> {
                while (menu.wasPressed()) c.setScreen(new MenuScreen());
                while (zoom.wasPressed()) ON[20] = !ON[20];
                boolean down = c.options.attackKey.isPressed();
                long now = System.currentTimeMillis();
                if (down && !wasDown) clicks.add(now);
                wasDown = down;
                while (!clicks.isEmpty() && now - clicks.peek() > 1000) clicks.poll();
                if (c.player == null) return;
                if (ON[18]) { c.options.sprintKey.setPressed(true); sprinting = true; }
                else if (sprinting) { c.options.sprintKey.setPressed(false); sprinting = false; }
                if (ON[19]) {
                  c.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false, false));
                  vision = true;
                } else if (vision) { c.player.removeStatusEffect(StatusEffects.NIGHT_VISION); vision = false; }
              });
              HudRenderCallback.EVENT.register((ctx, delta) -> hud(ctx));
            }

            private void hud(DrawContext ctx) {
              MinecraftClient c = MinecraftClient.getInstance();
              if (c.player == null) return;
              int y = 4;
              if (ON[11]) y = line(ctx, "FPS: " + c.getCurrentFps() + "  CPS: " + clicks.size(), y);
              if (ON[12]) y = line(ctx, "XYZ: " + c.player.getBlockX() + " " + c.player.getBlockY() + " " + c.player.getBlockZ(), y);
              if (ON[13] && c.getNetworkHandler() != null) {
                var entry = c.getNetworkHandler().getPlayerListEntry(c.player.getUuid());
                if (entry != null) y = line(ctx, "Ping: " + entry.getLatency() + " ms", y);
              }
              if (ON[14]) y = line(ctx, java.time.LocalTime.now().toString().substring(0, 5), y);
              if (ON[17]) for (StatusEffectInstance e : c.player.getStatusEffects())
                y = line(ctx, e.getEffectType().getName().getString() + " " + e.getDuration() / 20 + "s", y);
              if (ON[28]) {
                double dx = c.player.getX() - c.player.prevX, dz = c.player.getZ() - c.player.prevZ;
                y = line(ctx, String.format("Hiz: %.1f blok/s", Math.sqrt(dx * dx + dz * dz) * 20), y);
              }
              if (ON[29] && c.getCurrentServerEntry() != null) y = line(ctx, "IP: " + c.getCurrentServerEntry().address, y);
              if (ON[30]) {
                Runtime r = Runtime.getRuntime();
                y = line(ctx, "RAM: " + (r.totalMemory() - r.freeMemory()) / 1048576 + "/" + r.maxMemory() / 1048576 + " MB", y);
              }
              if (ON[31]) y = line(ctx, "Yon: " + c.player.getHorizontalFacing().asString(), y);
              if (ON[32] && c.getNetworkHandler() != null) y = line(ctx, "Oyuncu: " + c.getNetworkHandler().getPlayerList().size(), y);
              if (ON[33]) {
                int arrows = 0;
                for (int i = 0; i < c.player.getInventory().size(); i++) {
                  ItemStack s = c.player.getInventory().getStack(i);
                  if (s.getItem() instanceof net.minecraft.item.ArrowItem) arrows += s.getCount();
                }
                y = line(ctx, "Ok: " + arrows, y);
              }
              int w = ctx.getScaledWindowWidth();
              if (ON[15]) {
                var o = c.options;
                box(ctx, "W", w - 46, 4, o.forwardKey);
                box(ctx, "A", w - 68, 26, o.leftKey);
                box(ctx, "S", w - 46, 26, o.backKey);
                box(ctx, "D", w - 24, 26, o.rightKey);
                box(ctx, "L", w - 68, 48, o.attackKey);
                box(ctx, "R", w - 24, 48, o.useKey);
                box(ctx, "_", w - 46, 48, o.jumpKey);
              }
              if (ON[16]) {
                int ay = 74;
                for (ItemStack s : c.player.getArmorItems()) {
                  if (s.isEmpty()) continue;
                  ctx.drawItem(s, w - 24, ay);
                  ctx.drawItemInSlot(c.textRenderer, s, w - 24, ay);
                  ay += 18;
                }
              }
            }

            private int line(DrawContext ctx, String s, int y) {
              ctx.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, s, 4, y, 0xFFFFFF);
              return y + 10;
            }

            private void box(DrawContext ctx, String s, int x, int y, KeyBinding k) {
              ctx.fill(x, y, x + 20, y + 20, k.isPressed() ? 0xCCFFAA00 : 0x80000000);
              ctx.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, s, x + 10, y + 6, 0xFFFFFF);
            }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/MenuScreen.java)
          cat > src/main/java/com/kedi5/MenuScreen.java <<'EOF'
          package com.kedi5;
          import net.minecraft.client.gui.DrawContext;
          import net.minecraft.client.gui.screen.Screen;
          import net.minecraft.client.gui.widget.ButtonWidget;
          import net.minecraft.text.Text;

          public class MenuScreen extends Screen {
            private int page;
            public MenuScreen() { super(Text.literal("Kedi5Client")); }

            protected void init() {
              for (int i = 0; i < 18 && page * 18 + i < Kedi5Client.ON.length; i++) {
                final int n = page * 18 + i;
                addDrawableChild(ButtonWidget.builder(label(n), b -> {
                  Kedi5Client.ON[n] = !Kedi5Client.ON[n];
                  b.setMessage(label(n));
                  Kedi5Client.save();
                }).dimensions(width / 2 - 171 + (i % 3) * 115, 22 + (i / 3) * 22, 112, 20).build());
              }
              addDrawableChild(ButtonWidget.builder(Text.literal("PATATES MODU"), b -> {
                for (int i : new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 24, 25, 26}) Kedi5Client.ON[i] = true;
                Kedi5Client.save();
                clearAndInit();
              }).dimensions(width / 2 - 154, 178, 150, 20).build());
              addDrawableChild(ButtonWidget.builder(Text.literal("SONRAKI SAYFA"), b -> {
                page = (page + 1) % ((Kedi5Client.ON.length + 17) / 18);
                clearAndInit();
              }).dimensions(width / 2 + 4, 178, 150, 20).build());
            }

            private Text label(int n) {
              return Text.literal((Kedi5Client.ON[n] ? "\u00a7a" : "\u00a77") + Kedi5Client.NAMES[n]);
            }

            public void render(DrawContext ctx, int x, int y, float delta) {
              renderBackground(ctx);
              ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 8, 0xFFFFFF);
              super.render(ctx, x, y, delta);
            }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/WorldMixin.java)
          cat > src/main/java/com/kedi5/mixin/WorldMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          @Mixin(net.minecraft.client.render.WorldRenderer.class)
          public class WorldMixin {
            @Inject(method = "renderSky*", at = @At("HEAD"), cancellable = true)
            private void sky(CallbackInfo ci) { if (Kedi5Client.ON[0]) ci.cancel(); }
            @Inject(method = "renderClouds*", at = @At("HEAD"), cancellable = true)
            private void clouds(CallbackInfo ci) { if (Kedi5Client.ON[1]) ci.cancel(); }
            @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
            private void weather(CallbackInfo ci) { if (Kedi5Client.ON[2]) ci.cancel(); }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/ParticleMixin.java)
          cat > src/main/java/com/kedi5/mixin/ParticleMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          @Mixin(net.minecraft.client.particle.ParticleManager.class)
          public class ParticleMixin {
            @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
            private void particle(CallbackInfo ci) { if (Kedi5Client.ON[3]) ci.cancel(); }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/EntityMixin.java)
          cat > src/main/java/com/kedi5/mixin/EntityMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          import net.minecraft.entity.Entity;
          import net.minecraft.entity.ItemEntity;
          import net.minecraft.entity.mob.MobEntity;
          @Mixin(net.minecraft.client.render.entity.EntityRenderDispatcher.class)
          public class EntityMixin {
            @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
            private void hide(Entity e, net.minecraft.client.render.Frustum f, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
              if ((Kedi5Client.ON[4] && e instanceof MobEntity) || (Kedi5Client.ON[5] && e instanceof ItemEntity)
                  || (Kedi5Client.ON[7] && e instanceof net.minecraft.entity.ExperienceOrbEntity)
                  || (Kedi5Client.ON[8] && e instanceof net.minecraft.entity.decoration.ArmorStandEntity)
                  || (Kedi5Client.ON[25] && e instanceof net.minecraft.entity.decoration.AbstractDecorationEntity)) cir.setReturnValue(false);
            }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/FogMixin.java)
          cat > src/main/java/com/kedi5/mixin/FogMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          import com.mojang.blaze3d.systems.RenderSystem;
          @Mixin(net.minecraft.client.render.BackgroundRenderer.class)
          public class FogMixin {
            @Inject(method = "applyFog", at = @At("TAIL"))
            private static void noFog(CallbackInfo ci) {
              if (Kedi5Client.ON[6]) {
                RenderSystem.setShaderFogStart(100000f);
                RenderSystem.setShaderFogEnd(110000f);
              }
            }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/CameraMixin.java)
          cat > src/main/java/com/kedi5/mixin/CameraMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          @Mixin(net.minecraft.client.render.GameRenderer.class)
          public class CameraMixin {
            @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
            private void zoom(CallbackInfoReturnable<Double> cir) {
              if (Kedi5Client.ON[20]) cir.setReturnValue(cir.getReturnValue() / 4.0);
            }
            @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
            private void noTilt(CallbackInfo ci) { if (Kedi5Client.ON[10]) ci.cancel(); }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/OverlayMixin.java)
          cat > src/main/java/com/kedi5/mixin/OverlayMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          @Mixin(net.minecraft.client.gui.hud.InGameOverlayRenderer.class)
          public class OverlayMixin {
            @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
            private static void noFire(CallbackInfo ci) { if (Kedi5Client.ON[9]) ci.cancel(); }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/BossMixin.java)
          cat > src/main/java/com/kedi5/mixin/BossMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          @Mixin(net.minecraft.client.gui.hud.BossBarHud.class)
          public class BossMixin {
            @Inject(method = "render", at = @At("HEAD"), cancellable = true)
            private void boss(CallbackInfo ci) { if (Kedi5Client.ON[21]) ci.cancel(); }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/HudMixin.java)
          cat > src/main/java/com/kedi5/mixin/HudMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          @Mixin(net.minecraft.client.gui.hud.InGameHud.class)
          public class HudMixin {
            @Inject(method = "renderScoreboardSidebar", at = @At("HEAD"), cancellable = true)
            private void score(CallbackInfo ci) { if (Kedi5Client.ON[22]) ci.cancel(); }
            @Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
            private void vignette(CallbackInfo ci) { if (Kedi5Client.ON[26]) ci.cancel(); }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/LabelMixin.java)
          cat > src/main/java/com/kedi5/mixin/LabelMixin.java <<'EOF'
          package com.kedi5.mixin;
          import com.kedi5.Kedi5Client;
          import org.spongepowered.asm.mixin.Mixin;
          import org.spongepowered.asm.mixin.injection.*;
          import org.spongepowered.asm.mixin.injection.callback.*;
          @Mixin(net.minecraft.client.render.entity.EntityRenderer.class)
          public class LabelMixin {
            @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
            private void label(CallbackInfo ci) { if (Kedi5Client.ON[23]) ci.cancel(); }
          }
          EOF
          mkdir -p $(dirname src/main/java/com/kedi5/mixin/BeaconMixin.java)
    
