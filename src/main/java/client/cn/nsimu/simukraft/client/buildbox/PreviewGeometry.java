package client.cn.nsimu.simukraft.client.buildbox;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 缓存预览模型的可见面，按区段提交并在渲染线程分帧烘焙。 */
final class PreviewGeometry {
    private final List<PreviewBlockData> blocks;
    private final Long2ObjectOpenHashMap<BlockState> states = new Long2ObjectOpenHashMap<>();
    private final Map<Long, Section> sections = new LinkedHashMap<>();
    private Object modelSet;
    private Object biome;
    private boolean ambientOcclusion;
    private boolean cutoutLeaves;
    private int cursor;

    PreviewGeometry(List<PreviewBlockData> blocks, Map<Long, BlockState> occluders) {
        this.blocks = blocks;
        states.defaultReturnValue(Blocks.AIR.defaultBlockState());
        states.putAll(occluders);
        for (PreviewBlockData block : blocks) {
            states.put(block.pos().asLong(), block.state());
        }
    }

    void prepare(Minecraft minecraft, ClientLevel level, BlockPos origin, long deadline) {
        Object currentModels = minecraft.getModelManager().getBlockStateModelSet();
        var currentBiome = level.getBiome(origin);
        boolean currentAO = minecraft.options.ambientOcclusion().get();
        boolean currentLeaves = minecraft.options.cutoutLeaves().get();
        if (currentModels != modelSet || !currentBiome.equals(biome)
                || currentAO != ambientOcclusion || currentLeaves != cutoutLeaves) {
            sections.clear();
            cursor = 0;
            modelSet = currentModels;
            biome = currentBiome;
            ambientOcclusion = currentAO;
            cutoutLeaves = currentLeaves;
        }
        if (cursor >= blocks.size() || System.nanoTime() >= deadline) {
            return;
        }
        // 这里只读取预览快照；几何提交后的回调不再访问客户端世界。
        MovingBlockRenderState view = blockView();
        view.biome = currentBiome;
        if (level instanceof BlockAndTintGetter getter) {
            view.cardinalLighting = getter.cardinalLighting();
        }
        ModelBlockRenderer renderer = new ModelBlockRenderer(ambientOcclusion, true, minecraft.getBlockColors());
        int count = 0;
        while (cursor < blocks.size() && count++ < 256 && System.nanoTime() < deadline) {
            PreviewBlockData block = blocks.get(cursor++);
            BlockPos pos = block.pos();
            view.blockPos = pos;
            view.blockState = block.state();
            EnumMap<ChunkSectionLayer, List<Quad>> layers = new EnumMap<>(ChunkSectionLayer.class);
            var model = minecraft.getModelManager().getBlockStateModelSet().get(block.state());
            boolean forceOpaque = ModelBlockRenderer.forceOpaque(cutoutLeaves, block.state());
            renderer.tesselateBlock((x, y, z, quad, instance) -> {
                ChunkSectionLayer layer = forceOpaque ? ChunkSectionLayer.SOLID : quad.materialInfo().layer();
                layers.computeIfAbsent(layer, ignored -> new ArrayList<>())
                        .add(new Quad(x, y, z, quad, copyInstance(instance, block.packedLight())));
            }, 0, 0, 0, view, pos, block.state(), model, block.state().getSeed(pos));
            if (!layers.isEmpty()) {
                long key = SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
                Section section = sections.computeIfAbsent(key, ignored -> new Section(pos));
                layers.forEach((layer, quads) -> section.add(layer, new Model(pos, List.copyOf(quads))));
            }
        }
    }

    // 以预览快照代替真实世界做邻面剔除，避免把地形障碍误当作建筑自身的一部分。
    MovingBlockRenderState blockView() {
        return new MovingBlockRenderState() {
            @Override
            public BlockState getBlockState(BlockPos pos) {
                return states.get(pos.asLong());
            }
        };
    }

    void submit(PoseStack poses, SubmitNodeCollector collector, Vec3 camera, BlockPos offset,
                Frustum frustum, Vec3 focus, double radiusSquared) {
        for (Section section : sections.values()) {
            AABB bounds = section.bounds.move(offset);
            Vec3 center = bounds.getCenter();
            double dx = Math.max(0, Math.abs(center.x - focus.x) - 8);
            double dz = Math.max(0, Math.abs(center.z - focus.z) - 8);
            if (dx * dx + dz * dz > radiusSquared || !frustum.isVisible(bounds.inflate(1))) {
                continue;
            }
            for (var entry : section.snapshot().entrySet()) {
                List<Model> models = entry.getValue();
                collector.submitCustomGeometry(poses, renderType(entry.getKey()), (pose, buffer) -> {
                    PoseStack local = new PoseStack();
                    local.mulPose(pose.pose());
                    for (Model model : models) {
                        local.pushPose();
                        local.translate(model.pos.getX() + offset.getX() - camera.x,
                                model.pos.getY() + offset.getY() - camera.y,
                                model.pos.getZ() + offset.getZ() - camera.z);
                        for (Quad quad : model.quads) {
                            local.pushPose();
                            local.translate(quad.x, quad.y, quad.z);
                            buffer.putBakedQuad(local.last(), quad.quad, quad.instance);
                            local.popPose();
                        }
                        local.popPose();
                    }
                });
            }
        }
    }

    private static RenderType renderType(ChunkSectionLayer layer) {
        return switch (layer) {
            case SOLID -> RenderTypes.solidMovingBlock();
            case CUTOUT -> RenderTypes.cutoutMovingBlock();
            case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
        };
    }

    private static QuadInstance copyInstance(QuadInstance source, int packedLight) {
        QuadInstance copy = new QuadInstance();
        for (int vertex = 0; vertex < 4; vertex++) {
            copy.setColor(vertex, source.getColor(vertex));
        }
        copy.setLightCoords(packedLight);
        copy.setOverlayCoords(source.overlayCoords());
        return copy;
    }

    private static final class Section {
        private final AABB bounds;
        private final EnumMap<ChunkSectionLayer, List<Model>> layers = new EnumMap<>(ChunkSectionLayer.class);
        private Map<ChunkSectionLayer, List<Model>> snapshot;

        private Section(BlockPos pos) {
            int x = (pos.getX() >> 4) << 4;
            int y = (pos.getY() >> 4) << 4;
            int z = (pos.getZ() >> 4) << 4;
            bounds = new AABB(x, y, z, x + 16, y + 16, z + 16);
        }

        private void add(ChunkSectionLayer layer, Model model) {
            layers.computeIfAbsent(layer, ignored -> new ArrayList<>()).add(model);
            snapshot = null;
        }

        private Map<ChunkSectionLayer, List<Model>> snapshot() {
            if (snapshot == null) {
                EnumMap<ChunkSectionLayer, List<Model>> copy = new EnumMap<>(ChunkSectionLayer.class);
                layers.forEach((layer, models) -> copy.put(layer, List.copyOf(models)));
                snapshot = copy;
            }
            return snapshot;
        }
    }

    private record Model(BlockPos pos, List<Quad> quads) { }
    private record Quad(float x, float y, float z, BakedQuad quad, QuadInstance instance) { }
}
