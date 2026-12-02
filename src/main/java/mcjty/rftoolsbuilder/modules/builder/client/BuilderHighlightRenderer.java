package mcjty.rftoolsbuilder.modules.builder.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.WeakHashMap;

public final class BuilderHighlightRenderer {

    // The Builder sends updates every five ticks. Keep the last target briefly between packets.
    private static final long HIGHLIGHT_LIFETIME_NANOS = 1_000_000_000L;
    private static final double OUTLINE_OFFSET = 0.01;
    private static final float LINE_WIDTH = 4.0f;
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

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Collection<Highlight> active = activeHighlights();
        if (active.isEmpty()) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var vertices = buffers.getBuffer(HighlightRenderType.OUTLINE);

        for (Highlight highlight : active) {
            AABB box = new AABB(highlight.target()).inflate(OUTLINE_OFFSET).move(-camera.x, -camera.y, -camera.z);
            LevelRenderer.renderLineBox(pose, vertices, box, 1.0f, 0.69f, 0.0f, 1.0f);
        }
        buffers.endBatch(HighlightRenderType.OUTLINE);
    }

    private static final class HighlightRenderType extends RenderType {

        private static final RenderType OUTLINE = create("rftoolsbuilder_highlight",
                DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 256, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(OptionalDouble.of(LINE_WIDTH)))
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private HighlightRenderType() {
            super("rftoolsbuilder_highlight", DefaultVertexFormat.POSITION_COLOR_NORMAL,
                    VertexFormat.Mode.LINES, 256, false, false, () -> {}, () -> {});
        }
    }
}
