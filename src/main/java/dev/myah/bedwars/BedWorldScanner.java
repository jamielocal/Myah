package dev.myah.bedwars;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Feeds a {@link BedFootSearch} straight from chunk section arrays. Reading the packed block-state chars skips
 * the per-block BlockPos allocation, chunk lookup and state decoding that {@code World.getBlockState} does, and
 * empty sections (air) are skipped whole, so the full search box is read in one tick in well under a
 * millisecond. World data is not thread-safe in 1.8.9, so this must run on the client thread; it is cheap
 * enough that splitting it up or copying sections to a worker would cost more than it saves.
 */
final class BedWorldScanner {
    private BedWorldScanner() {}

    /** Result of one pass: the resolved bed (may be null) and whether any chunk in range was still missing. */
    static final class Pass {
        final BedFootSearch.Bed bed;
        final boolean missingChunks;
        Pass(BedFootSearch.Bed bed, boolean missingChunks) { this.bed = bed; this.missingChunks = missingChunks; }
    }

    static Pass scan(World world, BlockPos origin) {
        BedFootSearch search = new BedFootSearch(origin);
        int bedId = Block.getIdFromBlock(Blocks.bed);
        // One block of margin so a bed straddling the box edge still pairs with its outer half.
        int r = BedFootSearch.HORIZONTAL_RADIUS + 1;
        int minX = origin.getX() - r, maxX = origin.getX() + r;
        int minZ = origin.getZ() - r, maxZ = origin.getZ() + r;
        int minY = Math.max(0, origin.getY() - BedFootSearch.VERTICAL_RADIUS);
        int maxY = Math.min(255, origin.getY() + BedFootSearch.VERTICAL_RADIUS);
        boolean missing = false;
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                if (chunk == null || chunk.isEmpty()) { missing = true; continue; }
                ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
                int x0 = Math.max(minX, cx << 4) & 15, x1 = Math.min(maxX, (cx << 4) + 15) & 15;
                int z0 = Math.max(minZ, cz << 4) & 15, z1 = Math.min(maxZ, (cz << 4) + 15) & 15;
                for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
                    ExtendedBlockStorage section = sections[sy];
                    if (section == null || section.isEmpty()) continue;
                    char[] data = section.getData();
                    int y0 = Math.max(minY, sy << 4) & 15, y1 = Math.min(maxY, (sy << 4) + 15) & 15;
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            int row = y << 8 | z << 4;
                            for (int x = x0; x <= x1; x++) {
                                char packed = data[row | x];
                                if (packed >> 4 != bedId) continue;
                                IBlockState state = Blocks.bed.getStateFromMeta(packed & 15);
                                search.accept(new BlockPos((cx << 4) + x, (sy << 4) + y, (cz << 4) + z),
                                    state.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD,
                                    state.getValue(BlockBed.FACING));
                            }
                        }
                    }
                }
            }
        }
        return new Pass(search.result(), missing);
    }

    /** True while the block at {@code position} is still the expected half of the tracked bed. */
    static boolean isHalf(World world, BlockPos position, boolean head, EnumFacing facing) {
        IBlockState state = world.getBlockState(position);
        return state.getBlock() == Blocks.bed && state.getValue(BlockBed.FACING) == facing
            && (state.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD) == head;
    }
}
