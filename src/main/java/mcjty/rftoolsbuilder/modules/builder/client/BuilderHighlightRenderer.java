package mcjty.rftoolsbuilder.modules.builder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import mcjty.lib.client.CustomRenderTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class BuilderHighlightRenderer {

    // The Builder sends updates every five ticks. Keep the last target briefly between packets.
    private static final long HIGHLIGHT_LIFETIME_NANOS = 1_000_000_000L;
    private static final double OUTLINE_OFFSET = 0.01;
    private static final float LINE_WIDTH = 4.0f;
    private static final int HIGHLIGHT_COLOR = 0xffffb000;
    private static final VoxelShape OUTLINE = Shapes.box(
            -OUTLINE_OFFSET, -OUTLINE_OFFSET, -OUTLINE_OFFSET,
            1 + OUTLINE_OFFSET, 1 + OUTLINE_OFFSET, 1 + OUTLINE_OFFSET);
    private static final Map<ClientLevel, Map<BlockPos, Highlight>> HIGHLIGHTS = new WeakHashMap<>();

    private record Highlight(BlockPos target, long receivedAt) {
    }

    private BuilderHighlightRenderer() {
    }

    public static void update(BlockPos builder, BlockPos target) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            HIGHLIGHTS.computeIfAbsent(level, key -> new HashMap<>())
                    .put(builder, new Highlight(target, System.nanoTime()));
        }
    }

    private static Collection<Highlight> activeHighlights() {
        Map<BlockPos, Highlight> current = HIGHLIGHTS.get(Minecraft.getInstance().level);
        if (current == null) {
            return List.of();
        }

        long now = System.nanoTime();
        current.values().removeIf(highlight -> now - highlight.receivedAt() >= HIGHLIGHT_LIFETIME_NANOS);
        return current.values();
    }

    public static void render(SubmitCustomGeometryEvent event) {
        Collection<Highlight> active = activeHighlights();
        if (active.isEmpty()) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        for (Highlight highlight : active) {
            BlockPos target = highlight.target();
            double x = target.getX() - camera.x;
            double y = target.getY() - camera.y;
            double z = target.getZ() - camera.z;
            event.getSubmitNodeCollector().submitCustomGeometry(pose, CustomRenderTypes.OVERLAY_LINES,
                    (transform, vertices) -> renderOutline(transform, vertices, x, y, z));
        }
    }

    private static void renderOutline(PoseStack.Pose pose, VertexConsumer vertices, double x, double y, double z) {
        OUTLINE.forAllEdges((x1, y1, z1, x2, y2, z2) -> {
            Vector3f normal = new Vector3f((float) (x2 - x1), (float) (y2 - y1), (float) (z2 - z1)).normalize();
            vertices.addVertex(pose, (float) (x + x1), (float) (y + y1), (float) (z + z1))
                    .setColor(HIGHLIGHT_COLOR).setNormal(pose, normal).setLineWidth(LINE_WIDTH);
            vertices.addVertex(pose, (float) (x + x2), (float) (y + y2), (float) (z + z2))
                    .setColor(HIGHLIGHT_COLOR).setNormal(pose, normal).setLineWidth(LINE_WIDTH);
        });
    }
}
