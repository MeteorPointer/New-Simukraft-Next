package client.cn.nsimu.simukraft.client.buildbox;

import common.cn.nsimu.simukraft.MinecraftTestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PreviewMeshTest {
    @BeforeAll
    static void bootstrap() {
        MinecraftTestBootstrap.ensure();
    }

    @Test
    void repeatedMovesKeepGeometryAndWorldBoundsInAgreement() {
        PreviewMesh mesh = PreviewMeshBuilder.build(List.of(
                new PreviewBlockData(new BlockPos(-18, 60, 2), Blocks.STONE.defaultBlockState(), 15728880),
                new PreviewBlockData(new BlockPos(3, 66, 7), Blocks.GLASS.defaultBlockState(), 15728880)));
        var originalGeometry = mesh.geometry();
        var originalBlocks = mesh.baseBlocks();
        mesh.offsetOrigin(35, 4, -20);
        mesh.offsetOrigin(-3, -2, 1);

        assertEquals(new BlockPos(14, 62, -17), mesh.origin());
        assertEquals(new AABB(14, 62, -17, 36, 69, -11), mesh.bounds());
        assertEquals(List.of(new BlockPos(14, 62, -17), new BlockPos(35, 68, -12)),
                mesh.blocks().stream().map(PreviewBlockData::pos).toList());
        assertSame(originalGeometry, mesh.geometry());
        assertSame(originalBlocks, mesh.baseBlocks());
        assertEquals(new BlockPos(-18, 60, 2), originalBlocks.getFirst().pos());

        mesh.offsetOrigin(-32, -2, 19);
        assertEquals(new AABB(-18, 60, 2, 4, 67, 8), mesh.bounds());
        assertEquals(originalBlocks, mesh.blocks());
        mesh.close();
        assertNull(mesh.bounds());
        assertTrue(mesh.blocks().isEmpty());
        assertNull(mesh.geometry());
    }

    @Test
    void stationaryRtsPreviewDoesNotInvalidateDetectionCache() {
        try {
            var structure = new common.cn.nsimu.simukraft.building.BuildingStructure(
                    "test", "test", "test", "0", "test", "", "1x1x1", new BlockPos(1, 1, 1),
                    List.of(), List.of(), List.of(), BlockPos.ZERO, 0);
            BuildingPreviewManager.startPreview(structure, new BlockPos(20, 60, 20));
            long revision = BuildingPreviewManager.getPreviewRevision();
            assertTrue(BuildingPreviewManager.movePreviewRelative(0, 0, 0));
            assertEquals(revision, BuildingPreviewManager.getPreviewRevision());
        } finally {
            BuildingPreviewManager.clearPreview();
        }
    }

    @Test
    void solidCubeKeepsItsOuterSurfaceAndCullsAllInternalFaces() {
        int side = 12;
        List<PreviewBlockData> blocks = new ArrayList<>();
        for (int x = 0; x < side; x++) {
            for (int y = 0; y < side; y++) {
                for (int z = 0; z < side; z++) {
                    blocks.add(new PreviewBlockData(new BlockPos(x - 6, y + 60, z - 6),
                            Blocks.STONE.defaultBlockState(), 15728880));
                }
            }
        }
        PreviewMesh mesh = PreviewMeshBuilder.build(blocks);
        var view = mesh.geometry().blockView();
        int faces = 0;
        for (var block : blocks) {
            for (Direction direction : Direction.values()) {
                if (Block.shouldRenderFace(view, block.pos(), block.state(),
                        view.getBlockState(block.pos().relative(direction)), direction)) {
                    faces++;
                }
            }
        }
        assertEquals(6 * side * side, faces);
    }

    @Test
    void repairPreviewOccludersHideSharedFacesButKeepExposedFaces() {
        BlockPos pos = new BlockPos(-1, 60, -1);
        var state = Blocks.STONE.defaultBlockState();
        PreviewMesh mesh = PreviewMeshBuilder.build(List.of(new PreviewBlockData(pos, state, 15728880)),
                Map.of(pos.east().asLong(), state));
        var view = mesh.geometry().blockView();
        assertFalse(Block.shouldRenderFace(view, pos, state, view.getBlockState(pos.east()), Direction.EAST));
        assertTrue(Block.shouldRenderFace(view, pos, state, view.getBlockState(pos.west()), Direction.WEST));
        assertTrue(view.getBlockState(pos.above()).isAir());
    }
}
