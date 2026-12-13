package client.cn.nsimu.simukraft.client.buildbox;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import java.util.Collections;
import java.util.List;

public final class PreviewMesh implements AutoCloseable {
    public static final PreviewMesh EMPTY = new PreviewMesh(BlockPos.ZERO, Collections.emptyList());

    private BlockPos origin;
    private List<PreviewBlockData> blocks;
    private List<PreviewBlockData> translatedBlocks;
    private final BlockPos initialOrigin;
    private final AABB initialBounds;
    private PreviewGeometry geometry;

    public PreviewMesh(BlockPos origin, List<PreviewBlockData> blocks) {
        this.origin = origin;
        this.initialOrigin = origin;
        this.blocks = blocks == null ? List.of() : List.copyOf(blocks);
        AABB bounds = null;
        for (PreviewBlockData block : this.blocks) {
            AABB box = new AABB(block.pos());
            bounds = bounds == null ? box : bounds.minmax(box);
        }
        this.initialBounds = bounds;
    }

    public BlockPos origin() {
        return origin;
    }

    public void offsetOrigin(int dx, int dy, int dz) {
        if (this == EMPTY) {
            return;
        }
        origin = origin.offset(dx, dy, dz);
        translatedBlocks = null;
    }

    public List<PreviewBlockData> blocks() {
        BlockPos offset = offset();
        if (offset.equals(BlockPos.ZERO)) {
            return blocks;
        }
        if (translatedBlocks == null) {
            translatedBlocks = blocks.stream()
                    .map(block -> new PreviewBlockData(block.pos().offset(offset), block.state(), block.packedLight(), block.blockEntityData()))
                    .toList();
        }
        return translatedBlocks;
    }

    public List<PreviewBlockData> entityBlocks() {
        return blocks();
    }

    // 预览平移只改原点，几何及内部邻接关系保持不变。
    BlockPos offset() {
        return origin.subtract(initialOrigin);
    }

    List<PreviewBlockData> baseBlocks() {
        return blocks;
    }

    void setGeometry(PreviewGeometry geometry) {
        this.geometry = geometry;
    }

    PreviewGeometry geometry() {
        return geometry;
    }

    /**
     * 返回缓存的世界包围盒，避免逐帧遍历整栋建筑。
     */
    public AABB bounds() {
        return initialBounds == null || blocks.isEmpty() ? null : initialBounds.move(offset());
    }

    public boolean isEmpty() {
        return blocks.isEmpty();
    }

    @Override
    public void close() {
        if (this == EMPTY) {
            return;
        }
        blocks = List.of();
        translatedBlocks = null;
        geometry = null;
    }
}
