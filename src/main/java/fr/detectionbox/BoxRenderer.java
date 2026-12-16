package fr.detectionbox;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Mod.EventBusSubscriber(modid = DetectionBoxMod.MODID, value = Dist.CLIENT)
public final class BoxRenderer {
    private static final Style FONT = Style.EMPTY.withFont(new ResourceLocation(DetectionBoxMod.MODID, "label"));
    private static final float NEAR = 0.05F;

    private static final Matrix4f matrix = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    private static float partialTick;
    private static boolean ready;
    private static boolean enabled = true;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        while (ClientSetup.TOGGLE.consumeClick()) enabled = !enabled;
    }

    /** Mémorise la caméra de l'image en cours (bobbing, FOV et zoom compris). */
    @SubscribeEvent
    public static void capture(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        PoseStack pose = event.getPoseStack();
        matrix.set(event.getProjectionMatrix()).mul(pose.last().pose());
        camera = event.getCamera().getPosition();
        partialTick = event.getPartialTick();
        ready = true;
    }

    /** Dessiné avec le HUD, donc après les shaders. */
    public static void render(ForgeGui gui, GuiGraphics graphics, float tickDelta, int guiWidth, int guiHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (!ready || !enabled || mc.level == null || mc.player == null || mc.options.hideGui) {
            Skeletons.FRAME.clear();
            return;
        }
        ready = false;

        Window window = mc.getWindow();
        int width = window.getWidth();
        int height = window.getHeight();
        float scale = Math.max(0.6F, height / 1080F) * Config.SCALE.get().floatValue();
        float toPixels = (float) (1.0 / window.getGuiScale());
        Config.Mode mode = Config.MODE.get();
        double boxMax = Config.DISTANCE.get(), trackMax = Config.TRACKING_DISTANCE.get();
        int color = Config.color(Config.COLOR);

        graphics.pose().pushPose();
        graphics.pose().scale(toPixels, toPixels, 1F); // on travaille en vrais pixels
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !wanted(mc, living)) continue;

            Vec3 origin = living.getPosition(partialTick);
            AABB box = living.getBoundingBox().move(origin.subtract(living.position()));
            double distance = box.getCenter().distanceTo(camera);
            List<Skeletons.Bone> bones = mode.tracking && distance <= trackMax
                    ? Skeletons.FRAME.get(living.getId()) : null;
            boolean showBox = mode.box && distance <= boxMax;
            if (!showBox && bones == null) continue;

            int[] rect = project(box, width, height);
            if (rect == null || !visible(mc, box)) continue;

            if (bones != null) {
                // Plus le mob est loin, plus les bâtons sont fins.
                float near = clamp((float) (6 / Math.max(distance, 0.1)), 0.4F, 1.2F);
                drawSkeleton(graphics, origin, bones, width, height, Math.max(1, Math.round(7 * scale * near)));
            }
            if (showBox) {
                drawBox(graphics, rect, Math.max(1, Math.round(2 * scale)), color);
                if (Config.SHOW_NAME.get()) drawName(mc, graphics, living, rect, scale, color);
            }
        }
        graphics.pose().popPose();
        Skeletons.FRAME.clear();
    }

    private static void drawSkeleton(GuiGraphics g, Vec3 origin, List<Skeletons.Bone> bones,
                                     int width, int height, int thickness) {
        int stick = Config.color(Config.TRACKING_COLOR);
        int joint = Config.color(Config.JOINT_COLOR);
        List<float[]> joints = new ArrayList<>();
        for (Skeletons.Bone bone : bones) {
            Vector4f a = clip(origin, bone.a()), b = clip(origin, bone.b());
            if (a.w >= NEAR) joints.add(screen(a, width, height));
            if (b.w >= NEAR) joints.add(screen(b, width, height));
            if (a.w < NEAR && b.w < NEAR) continue;
            if (a.w < NEAR) a = new Vector4f(a).lerp(b, (NEAR - a.w) / (b.w - a.w));
            if (b.w < NEAR) b = new Vector4f(b).lerp(a, (NEAR - b.w) / (a.w - b.w));
            line(g, screen(a, width, height), screen(b, width, height), thickness, stick);
        }
        // Les articulations passent au-dessus de tous les bâtons.
        for (float[] j : joints) dot(g, j, Math.max(1, Math.round(thickness * 0.9F)), joint);
    }

    private static Vector4f clip(Vec3 origin, Vector3f p) {
        return matrix.transform(new Vector4f(
                (float) (origin.x + p.x - camera.x),
                (float) (origin.y + p.y - camera.y),
                (float) (origin.z + p.z - camera.z),
                1F));
    }

    private static float[] screen(Vector4f v, int width, int height) {
        return new float[]{(v.x / v.w + 1) / 2 * width, (1 - v.y / v.w) / 2 * height};
    }

    private static void line(GuiGraphics g, float[] a, float[] b, int thickness, int color) {
        float dx = b[0] - a[0], dy = b[1] - a[1];
        int length = Math.round(Math.min((float) Math.sqrt(dx * dx + dy * dy), 8000F));
        g.pose().pushPose();
        g.pose().translate(a[0], a[1], 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(0, -thickness / 2, length, thickness - thickness / 2, color);
        g.pose().popPose();
    }

    private static void dot(GuiGraphics g, float[] at, int radius, int color) {
        int x = Math.round(at[0]), y = Math.round(at[1]);
        for (int row = -radius; row < radius; row++) {
            int half = (int) Math.round(Math.sqrt(radius * radius - (row + 0.5) * (row + 0.5)));
            g.fill(x - half, y + row, x + half, y + row + 1, color);
        }
    }

    private static boolean wanted(Minecraft mc, LivingEntity e) {
        boolean type = e instanceof Mob || (Config.INCLUDE_PLAYERS.get() && e instanceof Player);
        return type && e.isAlive() && !e.isInvisible()
                && e != mc.getCameraEntity() && e != mc.player.getVehicle();
    }

    /** Pas de vision à travers les murs : au moins un point du mob doit être visible. */
    private static boolean visible(Minecraft mc, AABB box) {
        Vec3 c = box.getCenter();
        double dx = box.getXsize() * 0.4, dz = box.getZsize() * 0.4;
        Vec3[] points = {
                c,
                new Vec3(c.x, box.maxY - 0.1, c.z),
                new Vec3(c.x, box.minY + 0.1, c.z),
                c.add(dx, 0, 0), c.add(-dx, 0, 0),
                c.add(0, 0, dz), c.add(0, 0, -dz)
        };
        for (Vec3 p : points) {
            HitResult hit = mc.level.clip(new ClipContext(camera, p,
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    /** Rectangle écran {x1, y1, x2, y2} englobant la hitbox, ou null si hors champ. */
    private static int[] project(AABB b, int width, int height) {
        Vector4f[] corners = new Vector4f[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = matrix.transform(new Vector4f(
                    (float) (((i & 1) == 0 ? b.minX : b.maxX) - camera.x),
                    (float) (((i & 2) == 0 ? b.minY : b.maxY) - camera.y),
                    (float) (((i & 4) == 0 ? b.minZ : b.maxZ) - camera.z),
                    1F));
        }
        float[] r = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        // Les 12 arêtes sont découpées au plan proche (mob collé à la caméra).
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) != 0) continue;
                Vector4f a = corners[i], z = corners[i | bit];
                if (a.w >= NEAR) include(r, a);
                if (z.w >= NEAR) include(r, z);
                if ((a.w >= NEAR) != (z.w >= NEAR)) {
                    include(r, new Vector4f(a).lerp(z, (NEAR - a.w) / (z.w - a.w)));
                }
            }
        }
        if (r[0] > 1 || r[2] < -1 || r[1] > 1 || r[3] < -1) return null;
        int m = 16; // les bords hors écran restent hors écran
        return new int[]{
                Math.round(clamp((r[0] + 1) / 2 * width, -m, width + m)),
                Math.round(clamp((1 - r[3]) / 2 * height, -m, height + m)),
                Math.round(clamp((r[2] + 1) / 2 * width, -m, width + m)),
                Math.round(clamp((1 - r[1]) / 2 * height, -m, height + m))
        };
    }

    private static void include(float[] r, Vector4f v) {
        float x = v.x / v.w, y = v.y / v.w;
        r[0] = Math.min(r[0], x);
        r[1] = Math.min(r[1], y);
        r[2] = Math.max(r[2], x);
        r[3] = Math.max(r[3], y);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static void drawBox(GuiGraphics g, int[] r, int t, int color) {
        g.fill(r[0], r[1], r[2], r[1] + t, color);
        g.fill(r[0], r[3] - t, r[2], r[3], color);
        g.fill(r[0], r[1] + t, r[0] + t, r[3] - t, color);
        g.fill(r[2] - t, r[1] + t, r[2], r[3] - t, color);
    }

    private static void drawName(Minecraft mc, GuiGraphics g, LivingEntity e, int[] r, float scale, int color) {
        Component name = Component.literal(e.getDisplayName().getString().toUpperCase(Locale.ROOT))
                .withStyle(FONT);
        g.pose().pushPose();
        g.pose().translate((r[0] + r[2]) / 2F, r[1] - 10 * scale, 0);
        g.pose().scale(scale, scale, 1F);
        // Centré au-dessus du cadre ; -17 place la ligne de base de la police.
        g.drawString(mc.font, name, -mc.font.width(name) / 2, -17, color, false);
        g.pose().popPose();
    }
}
