package fr.detectionbox;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

/** Construit un squelette à partir du modèle animé de chaque mob. */
@Mod.EventBusSubscriber(modid = DetectionBoxMod.MODID, value = Dist.CLIENT)
public final class Skeletons {
    /** Segment exprimé par rapport à la position de l'entité. */
    public record Bone(Vector3f a, Vector3f b) {}

    /** Membre principal d'un élément du modèle ; m = transformation dans le modèle. */
    private record Part(String path, Matrix4f m, ModelPart.Cube cube) {}

    static final Map<Integer, List<Bone>> FRAME = new HashMap<>();

    private static final Matrix4f base = new Matrix4f();
    private static Entity current;
    private static Vec3 renderOffset = Vec3.ZERO;

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void before(RenderLivingEvent.Pre<?, ?> event) {
        current = event.getEntity();
        base.set(event.getPoseStack().last().pose());
        renderOffset = ((EntityRenderer) event.getRenderer()).getRenderOffset(current, event.getPartialTick());
    }

    /** Couche invisible : appelée quand le modèle est animé et la matrice prête. */
    static final class CaptureLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
        CaptureLayer(RenderLayerParent<T, M> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing,
                           float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
            capture(pose, entity, getParentModel());
        }
    }

    private static void capture(PoseStack pose, LivingEntity entity, EntityModel<?> model) {
        if (entity != current || !Config.MODE.get().tracking || entity.isInvisible()) return;
        double max = Config.TRACKING_DISTANCE.get() + 4;
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (entity.position().distanceToSqr(camera) > max * max) return;

        // Indépendant de la caméra : reste juste avec les passes d'ombre des shaders.
        Matrix4f rel = new Matrix4f(base).invert().mul(pose.last().pose());
        List<Bone> bones = new ArrayList<>();
        if (model instanceof HumanoidModel<?> humanoid) humanoid(humanoid, rel, bones);
        else generic(model, rel, bones);

        Vector3f offset = new Vector3f((float) renderOffset.x, (float) renderOffset.y, (float) renderOffset.z);
        List<Bone> shifted = new ArrayList<>(bones.size());
        for (Bone bone : bones) {
            shifted.add(new Bone(new Vector3f(bone.a()).add(offset), new Vector3f(bone.b()).add(offset)));
        }
        FRAME.put(entity.getId(), shifted);
    }

    // ---------- Humanoïdes : coudes et genoux comme avec une Kinect ----------

    private static void humanoid(HumanoidModel<?> m, Matrix4f rel, List<Bone> out) {
        Matrix4f head = new Matrix4f(rel);
        Matrix4f body = new Matrix4f(rel);
        if (m.young) { // mêmes réductions que le rendu des bébés
            head.scale(0.75F).translate(0, 1, 0);
            body.scale(0.5F).translate(0, 1.5F, 0);
        }
        Part torso = main(m.body);
        if (torso == null) return;
        Vector3f neck = point(body, torso, 0, 1, 0);
        Vector3f spine = point(body, torso, 0, 6, 0);
        Vector3f hips = point(body, torso, 0, 11, 0);
        out.add(new Bone(neck, spine));
        out.add(new Bone(spine, hips));

        Part h = main(m.head);
        if (h != null) out.add(new Bone(neck, point(head, h, 0, -4, 0)));

        for (ModelPart arm : new ModelPart[]{m.rightArm, m.leftArm}) limb(arm, body, neck, out);
        for (ModelPart leg : new ModelPart[]{m.rightLeg, m.leftLeg}) limb(leg, body, hips, out);
    }

    private static void limb(ModelPart part, Matrix4f model, Vector3f anchor, List<Bone> out) {
        Part p = part.visible ? main(part) : null;
        if (p == null) return;
        float x = (p.cube().minX + p.cube().maxX) / 2F;
        float z = (p.cube().minZ + p.cube().maxZ) / 2F;
        float end = p.cube().maxY;
        Vector3f start = point(model, p, x, 0, z);
        Vector3f middle = point(model, p, x, end / 2F, z);
        out.add(new Bone(anchor, start));
        out.add(new Bone(start, middle));
        out.add(new Bone(middle, point(model, p, x, end, z)));
    }

    // ---------- Tous les autres modèles ----------

    private static void generic(EntityModel<?> model, Matrix4f rel, List<Bone> out) {
        Map<String, Part> parts = collect(model);
        parts.values().removeIf(p -> volume(p.cube()) < 8);
        Part torso = torso(parts.values());
        if (torso == null) return;

        // Les éléments superposés (bec, caroncule...) partagent un pivot : on garde le plus gros.
        Map<String, Part> unique = new HashMap<>();
        for (Part p : parts.values()) {
            Vector3f v = p.m().transformPosition(new Vector3f());
            String key = Math.round(v.x * 16) + ":" + Math.round(v.y * 16) + ":" + Math.round(v.z * 16);
            unique.merge(key, p, (a, b) -> volume(a.cube()) >= volume(b.cube()) ? a : b);
        }

        Map<Part, Matrix4f> matrices = new HashMap<>();
        for (Part p : parts.values()) matrices.put(p, rel);
        if (model instanceof AgeableListModel<?> ageable && model.young) baby(ageable, parts.values(), torso, rel, matrices);

        // Colonne vertébrale : grand axe du torse.
        ModelPart.Cube c = torso.cube();
        float[] center = {(c.minX + c.maxX) / 2F, (c.minY + c.maxY) / 2F, (c.minZ + c.maxZ) / 2F};
        float[] size = {c.maxX - c.minX, c.maxY - c.minY, c.maxZ - c.minZ};
        int axis = size[1] >= size[0] && size[1] >= size[2] ? 1 : size[2] >= size[0] ? 2 : 0;
        float[] from = center.clone(), to = center.clone();
        float half = Math.max(0, size[axis] / 2F - 1);
        from[axis] -= half;
        to[axis] += half;
        Matrix4f tm = matrices.get(torso);
        Bone spine = new Bone(point(tm, torso, from[0], from[1], from[2]), point(tm, torso, to[0], to[1], to[2]));
        Vector3f middle = point(tm, torso, center[0], center[1], center[2]);
        out.add(new Bone(spine.a(), middle));
        out.add(new Bone(middle, spine.b()));

        Map<String, Bone> done = new HashMap<>();
        done.put(torso.path(), spine);
        List<Part> ordered = new ArrayList<>(unique.values());
        ordered.sort(Comparator.comparingInt(p -> p.path().length())); // parents d'abord

        for (Part p : ordered) {
            if (p.path().equals(torso.path())) continue;
            Bone parent = spine;
            for (String path = p.path(); path.contains("/"); ) {
                path = path.substring(0, path.lastIndexOf('/'));
                Bone found = done.get(path);
                if (found != null) {
                    parent = found;
                    break;
                }
            }
            Matrix4f m = matrices.get(p);
            Vector3f pivot = point(m, p, 0, 0, 0);
            float[] tipLocal = tip(p.cube());
            Vector3f tip = point(m, p, tipLocal[0], tipLocal[1], tipLocal[2]);
            out.add(new Bone(closest(parent, pivot), pivot));

            String name = p.path().substring(p.path().lastIndexOf('/') + 1);
            if (name.contains("leg") || name.contains("arm") || lowest(p) > 1.3F) {
                Vector3f knee = new Vector3f(pivot).lerp(tip, 0.5F);
                out.add(new Bone(pivot, knee));
                out.add(new Bone(knee, tip));
            } else {
                out.add(new Bone(pivot, tip));
            }
            done.put(p.path(), new Bone(pivot, tip));
        }
    }

    private static Map<String, Part> collect(EntityModel<?> model) {
        if (model instanceof HierarchicalModel<?> h) return scan(h.root(), "0");

        // Autres modèles : on lit leurs champs ModelPart, par type (noms obfusqués en jeu).
        List<Map<String, Part>> scans = new ArrayList<>();
        for (Class<?> type = model.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType() != ModelPart.class) continue;
                try {
                    field.setAccessible(true);
                    ModelPart part = (ModelPart) field.get(model);
                    if (part != null && part.visible) scans.add(scan(part, String.valueOf(scans.size())));
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // élément illisible : on s'en passe
                }
            }
        }
        List<Set<ModelPart.Cube>> cubes = new ArrayList<>();
        for (Map<String, Part> s : scans) {
            Set<ModelPart.Cube> set = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Part p : s.values()) set.add(p.cube());
            cubes.add(set);
        }
        Map<String, Part> result = new LinkedHashMap<>();
        for (int i = 0; i < scans.size(); i++) {
            boolean child = false;
            for (int j = 0; j < scans.size() && !child; j++) {
                // Un champ déjà contenu dans un autre aurait une position fausse.
                child = i != j && cubes.get(j).containsAll(cubes.get(i))
                        && (cubes.get(j).size() > cubes.get(i).size() || j < i);
            }
            if (!child) result.putAll(scans.get(i));
        }
        return result;
    }

    private static Map<String, Part> scan(ModelPart root, String prefix) {
        Map<String, Part> out = new LinkedHashMap<>();
        ModelPart.Visitor visitor = (pose, path, index, cube) -> {
            String key = prefix + path;
            Part old = out.get(key);
            if (old == null || volume(cube) > volume(old.cube())) {
                out.put(key, new Part(key, new Matrix4f(pose.pose()), cube));
            }
        };
        root.visit(new PoseStack(), visitor);
        return out;
    }

    /** Cube principal d'un élément, sans ses enfants. */
    private static Part main(ModelPart part) {
        return scan(part, "").get("");
    }

    private static Part torso(Collection<Part> parts) {
        Part best = null;
        int bestRank = -1;
        for (Part p : parts) {
            String name = p.path().substring(p.path().lastIndexOf('/') + 1);
            int rank = name.equals("body") ? 2 : name.startsWith("body") ? 1 : 0;
            if (rank > bestRank || (rank == bestRank && volume(p.cube()) > volume(best.cube()))) {
                best = p;
                bestRank = rank;
            }
        }
        return best;
    }

    /** Bébés animaux : reproduit les réductions d'AgeableListModel (champs lus par type). */
    private static void baby(AgeableListModel<?> model, Collection<Part> parts, Part torso,
                             Matrix4f rel, Map<Part, Matrix4f> matrices) {
        List<Float> values = new ArrayList<>();
        boolean scaleHead = false;
        try {
            for (Field field : AgeableListModel.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                if (field.getType() == float.class) values.add(field.getFloat(model));
                if (field.getType() == boolean.class) scaleHead = field.getBoolean(model);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return;
        }
        if (values.size() < 5) return;

        Part head = null;
        float best = -Float.MAX_VALUE;
        for (Part p : parts) {
            if (p == torso || lowest(p) > 1.3F) continue;
            float[] t = tip(p.cube());
            Vector3f v = p.m().transformPosition(new Vector3f(t[0], t[1], t[2]).div(16));
            float score = -v.y - v.z; // le plus en haut et en avant
            if (score > best) {
                best = score;
                head = p;
            }
        }

        Matrix4f body = new Matrix4f(rel).scale(1F / values.get(3)).translate(0, values.get(4) / 16F, 0);
        Matrix4f headMatrix = new Matrix4f(rel);
        if (scaleHead) headMatrix.scale(1.5F / values.get(2));
        headMatrix.translate(0, values.get(0) / 16F, values.get(1) / 16F);
        for (Part p : parts) matrices.put(p, p == head ? headMatrix : body);
    }

    // ---------- Géométrie ----------

    private static float volume(ModelPart.Cube c) {
        return (c.maxX - c.minX) * (c.maxY - c.minY) * (c.maxZ - c.minZ);
    }

    /** Centre de la face la plus éloignée du pivot : le bout du membre. */
    private static float[] tip(ModelPart.Cube c) {
        float x = (c.minX + c.maxX) / 2F, y = (c.minY + c.maxY) / 2F, z = (c.minZ + c.maxZ) / 2F;
        float[][] faces = {{c.minX, y, z}, {c.maxX, y, z}, {x, c.minY, z}, {x, c.maxY, z}, {x, y, c.minZ}, {x, y, c.maxZ}};
        float[] best = faces[0];
        for (float[] f : faces) {
            if (f[0] * f[0] + f[1] * f[1] + f[2] * f[2] > best[0] * best[0] + best[1] * best[1] + best[2] * best[2]) {
                best = f;
            }
        }
        return best;
    }

    /** Point le plus bas en coordonnées modèle (Y vers le bas, sol à 1,5). */
    private static float lowest(Part p) {
        ModelPart.Cube c = p.cube();
        float low = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            Vector3f v = new Vector3f((i & 1) == 0 ? c.minX : c.maxX, (i & 2) == 0 ? c.minY : c.maxY,
                    (i & 4) == 0 ? c.minZ : c.maxZ).div(16);
            low = Math.max(low, p.m().transformPosition(v).y);
        }
        return low;
    }

    private static Vector3f point(Matrix4f rel, Part p, float x, float y, float z) {
        return rel.transformPosition(p.m().transformPosition(new Vector3f(x, y, z).div(16)));
    }

    private static Vector3f closest(Bone bone, Vector3f p) {
        Vector3f d = new Vector3f(bone.b()).sub(bone.a());
        float length = d.lengthSquared();
        float t = length < 1.0E-6F ? 0 : Math.max(0, Math.min(1, new Vector3f(p).sub(bone.a()).dot(d) / length));
        return d.mul(t).add(bone.a());
    }
}
