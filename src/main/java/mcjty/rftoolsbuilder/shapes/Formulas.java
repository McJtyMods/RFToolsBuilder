package mcjty.rftoolsbuilder.shapes;

import mcjty.lib.varia.Check32;
import mcjty.lib.varia.Tools;
import mcjty.rftoolsbuilder.modules.builder.data.ShapeCardData.ShapeCardChild;
import mcjty.rftoolsbuilder.modules.builder.items.ShapeCardItem;
import mcjty.rftoolsbuilder.modules.scanner.ScannerConfiguration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public class Formulas {

    public static class Bounds {
        private BlockPos p1;
        private BlockPos p2;
        private BlockPos offset;

        public Bounds(BlockPos p1, BlockPos p2, BlockPos offset) {
            this.p1 = p1;
            this.p2 = p2;
            this.offset = offset;
        }

        public BlockPos getP1() {
            return p1;
        }

        public BlockPos getP2() {
            return p2;
        }

        public BlockPos getOffset() {
            return offset;
        }

        public boolean in(BlockPos p) {
            int x = p.getX();
            int y = p.getY();
            int z = p.getZ();
            return in(x, y, z);
        }

        public boolean in(int x, int y, int z) {
            return x >= p1.getX() && x < p2.getX() && y >= p1.getY() && y < p2.getY() && z >= p1.getZ() && z < p2.getZ();
        }
    }


    static class FormulaScan implements IFormula {
        private byte[] data;
        private List<BlockState> palette = new ArrayList<>();
        private int x1;
        private int y1;
        private int z1;
        private int dx;
        private int dy;
        private int dz;
        private BlockState lastState = null;

        @Override
        public void getCheckSumClient(ItemStack tc, Check32 crc) {
            ShapeCardItem.getLocalChecksum(tc, crc);
            int scanId = ShapeCardItem.getScanId(tc);
            crc.add(scanId);
            if (scanId != 0) {
                crc.add(ScanDataManagerClient.getScansClient().getScanDirtyCounterClient(scanId));
            }
        }

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            data = null;

            if (card == null) {
                return;
            }
            dx = dimension.getX();
            dy = dimension.getY();
            dz = dimension.getZ();
            if (dx <= 0 || dy <= 0 || dz <= 0) {
                return;
            }
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            BlockPos tl = new BlockPos(xCoord - dx / 2 + offset.getX(), yCoord - dy / 2 + offset.getY(), zCoord - dz / 2 + offset.getZ());
            x1 = tl.getX();
            y1 = tl.getY();
            z1 = tl.getZ();

            palette.clear();

            int scanId = ShapeCardItem.getScanId(card);
            if (scanId != 0) {
                Scan scan = ScanDataManager.get(world).loadScan(world, scanId);
                palette = new ArrayList<>(scan.getMaterialPalette());
                byte[] datas = scan.getRledata();
                data = new byte[dx * dy * dz];
                int j = 0;
                for (int i = 0; i < datas.length / 2; i++) {
                    int cnt = (datas[i * 2]) & 0xff;
                    int c = datas[i * 2 + 1] & 0xff;
                    if (c == 255) {
                        c = 0;
                    }
                    while (cnt > 0 && j < data.length) {
                        data[j++] = (byte) c;
                        cnt--;
                    }
                    if (j >= data.length) {
                        break;
                    }
                }
            }
        }

        @Override
        public boolean isBorder(int x, int y, int z) {
            if (x <= x1 || x >= x1+dx-1 || y <= y1 || y >= y1+dy-1 || z <= z1 || z >= z1+dz-1) {
                return isInsideSafe(x, y, z);
            }
            if (data == null) {
                return false;
            }
            int index = (x-x1) * dy * dz + (z-z1) * dy + (y-y1);
            if (!isInsideInternal(index-1) || !isInsideInternal(index+1) || !isInsideInternal(index-dy) || !isInsideInternal(index+dy) || !isInsideInternal(index-dy*dz) || !isInsideInternal(index+dy*dz)) {
                return isInsideInternal(index);
            }
            return false;
        }

        @Override
        public boolean isVisible(int x, int y, int z) {
            int index = (x-x1) * dy * dz + (z-z1) * dy + (y-y1);
            return isClear(index-1) || isClear(index+1) || isClear(index-dy) || isClear(index+dy) || isClear(index-dy*dz) || isClear(index+dy*dz);
        }

        public boolean isClear(int index) {
            if (!isInsideInternal(index)) {
                return true;
            }
            BlockState state = getLastState();
            if (state != null) {
                return ShapeBlockInfo.isNonSolidBlock(state.getBlock());
            } else {
                return false;
            }
        }

        private boolean isInsideInternal(int index) {
            if (index < 0 || index >= data.length) {
                return false;
            }
            if (data[index] == 0) {
                return false;
            } else {
                int idx = ((data[index]) & 0xff)-1;
                lastState = palette.get(idx);
                return true;
            }
        }

        @Override
        public boolean isInsideSafe(int x, int y, int z) {
            if (x < x1 || x >= x1+dx || y < y1 || y >= y1+dy || z < z1 || z >= z1+dz) {
                return false;
            }
            return isInside(x, y, z);
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            if (data == null) {
                return false;
            }
            int index = (x-x1) * dy * dz + (z-z1) * dy + (y-y1);
            return isInsideInternal(index);
        }

        @Override
        public BlockState getLastState() {
            return lastState;
        }
    }

    static class FormulaComposition implements IFormula {
        private BlockPos thisCoord;
        private BlockState blockState;
        private List<IFormula> formulas = new ArrayList<>();
        private List<Bounds> bounds = new ArrayList<>();
        private List<ShapeModifier> modifiers = new ArrayList<>();
        private List<BlockState> blockStates = new ArrayList<>();

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            this.thisCoord = thisCoord;

            if (card == null) {
                return;
            }

            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            if (dx <= 0 || dy <= 0 || dz <= 0) {
                return;
            }

            for (ShapeCardChild child : ShapeCardItem.getChildren(card)) {
                ItemStack childStack = child.stack();
                IFormula formula = ShapeCardItem.createCorrectFormula(childStack);

                ShapeModifier modifier = ShapeCardItem.getModifier(childStack);
                ShapeRotation rotation = modifier.getRotation();
                modifiers.add(modifier);

                BlockPos dim = ShapeCardItem.getClampedDimension(childStack, ScannerConfiguration.maxScannerDimension.get());
                BlockPos off = ShapeCardItem.getClampedOffset(childStack, ScannerConfiguration.maxScannerOffset.get());
                BlockPos o = off.offset(offset);
                formula.setup(world, thisCoord, dim, o, childStack);
                formulas.add(formula);

                dim = rotation.transformDimension(dim);
                BlockPos tl = new BlockPos(o.getX() - dim.getX()/2, o.getY() - dim.getY()/2, o.getZ() - dim.getZ()/2);
                bounds.add(new Bounds(tl, tl.offset(dim), o));

                BlockState state = null;
                if (child.ghostBlock().isPresent()) {
                    Block block = Tools.getBlock(child.ghostBlock().get());
                    if (block != null) {
                        state = block.defaultBlockState();
                    }
                }
                blockStates.add(state);
            }
        }

        @Override
        public void getCheckSumClient(ItemStack card, Check32 crc) {
            ShapeCardItem.getLocalChecksum(card, crc);
            for (ShapeCardChild child : ShapeCardItem.getChildren(card)) {
                ItemStack childStack = child.stack();
                IFormula formula = ShapeCardItem.createCorrectFormula(childStack);
                formula.getCheckSumClient(childStack, crc);

                ShapeModifier modifier = ShapeCardItem.getModifier(childStack);
                crc.add(modifier.isFlipY() ? 1 : 0);

                ShapeRotation rotation = modifier.getRotation();
                crc.add(rotation.ordinal());

                ShapeOperation operation = modifier.getOperation();
                crc.add(operation.ordinal());

                if (child.ghostBlock().isPresent()) {
                    Block block = Tools.getBlock(child.ghostBlock().get());
                    if (block != null) {
                        crc.add(Block.getId(block.defaultBlockState()));
                    }
                }
            }
        }

        @Override
        public BlockState getLastState() {
            return blockState;
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            blockState = null;
            x -= thisCoord.getX();
            y -= thisCoord.getY();
            z -= thisCoord.getZ();
            boolean ok = false;
            for (int i = 0 ; i < formulas.size() ; i++) {
                IFormula formula = formulas.get(i);
                Bounds bounds = this.bounds.get(i);
                ShapeModifier modifier = modifiers.get(i);

                boolean inside = false;
                if (bounds.in(x, y, z)) {
                    int tx = x;
                    int ty = y;
                    int tz = z;
                    BlockPos o = bounds.getOffset();
                    switch (modifier.getRotation()) {
                        case X -> {
                            tx = x;
                            ty = (z - o.getZ()) + o.getY();
                            tz = (y - o.getY()) + o.getZ();
                        }
                        case Y -> {
                            tx = (z - o.getZ()) + o.getX();
                            ty = y;
                            tz = (x - o.getX()) + o.getZ();
                        }
                        case Z -> {
                            tx = (y - o.getY()) + o.getX();
                            ty = (x - o.getX()) + o.getY();
                            tz = z;
                        }
                        case NONE -> {
                        }
                    }

                    if (modifier.isFlipY()) {
                        ty = bounds.getP1().getY() + bounds.getP2().getY() - 1 - ty;
                    }

                    inside = formula.isInside(tx+thisCoord.getX(), ty+thisCoord.getY(), tz+thisCoord.getZ());
                }

                switch (modifier.getOperation()) {
                    case UNION:
                        if (inside) {
                            ok = true;
                            blockState = blockStates.get(i);
                            if (blockState == null) {
                                blockState = formula.getLastState();
                            }
                        }
                        break;
                    case SUBTRACT:
                        if (inside) {
                            ok = false;
                        }
                        break;
                    case INTERSECT:
                        if (inside && ok) {
                            if (blockState == null) {
                                blockState = blockStates.get(i);
                                if (blockState == null) {
                                    blockState = formula.getLastState();
                                }
                            }
                        } else {
                            ok = false;
                        }
                        break;
                }
            }
            return ok;
        }

        @Override
        public boolean isCustom() {
            return true;
        }
    }

    static class FormulaTorus implements IFormula {
        private float smallRadius;
        private float bigRadius;
        private float centerx;
        private float centery;
        private float centerz;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            smallRadius = (dy - 2) / 2.0f;
            bigRadius = (dx - 2) / 2.0f - smallRadius;

            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centery = yCoord + offset.getY() + ((dy % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            double rr = bigRadius - Math.sqrt((x - centerx) * (x - centerx) + (z - centerz) * (z - centerz));
            double f = rr * rr + (y - centery) * (y - centery) - smallRadius * smallRadius;
            return f < 0;
        }
    }

    static class FormulaHeart implements IFormula {
        private float centerx;
        private float centery;
        private float centerz;
        private int dx;
        private int dy;
        private int dz;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            dx = dimension.getX();
            dy = dimension.getY();
            dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centery = yCoord + offset.getY() + ((dy % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            double xx = (x - centerx) * 2.6 / dx + .1;
            double zz = (y - centery) * 2.4 / dy + .2;
            double yy = (z - centerz) * 1.6 / dz + .1;
            double f1 = Math.pow(xx * xx + (9.0 / 4.0) * yy * yy + zz * zz - 1, 3.0);
            double f2 = xx * xx * zz * zz * zz;
            double f3 = (9.0 / 80.0) * yy * yy * zz * zz * zz;
            double f = f1 - f2 - f3;
            return f < 0;
        }
    }

    static class FormulaSphere implements IFormula {
        private float centerx;
        private float centery;
        private float centerz;
        private float dx2;
        private float dy2;
        private float dz2;
        private int davg;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centery = yCoord + offset.getY() + ((dy % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);

            float factor = 1.8f;
            dx2 = dx == 0 ? .5f : ((dx + factor) * (dx + factor)) / 4.0f;
            dy2 = dy == 0 ? .5f : ((dy + factor) * (dy + factor)) / 4.0f;
            dz2 = dz == 0 ? .5f : ((dz + factor) * (dz + factor)) / 4.0f;
            davg = (int) ((dx + dy + dz + factor * 3) / 3);
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            double distance = Math.sqrt(squaredDistance3D(centerx, centery, centerz, x, y, z, dx2, dy2, dz2));
            return ((int) (distance * (davg / 2 + 1))) <= (davg / 2 - 1);
        }
    }

    static class FormulaTopDome implements IFormula {
        private float centerx;
        private float centery;
        private float centerz;
        private float dx2;
        private float dy2;
        private float dz2;
        private int davg;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centery = yCoord + offset.getY() + ((dy % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);

            float factor = 1.8f;
            dx2 = dx == 0 ? .5f : ((dx + factor) * (dx + factor)) / 4.0f;
            dy2 = dy == 0 ? .5f : ((dy + factor) * (dy + factor)) / 4.0f;
            dz2 = dz == 0 ? .5f : ((dz + factor) * (dz + factor)) / 4.0f;
            davg = (int) ((dx + dy + dz + factor * 3) / 3);
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            if (y < centery) {
                return false;
            }
            double distance = Math.sqrt(squaredDistance3D(centerx, centery, centerz, x, y, z, dx2, dy2, dz2));
            return ((int) (distance * (davg / 2 + 1))) <= (davg / 2 - 1);
        }
    }

    static class FormulaBottomDome implements IFormula {
        private float centerx;
        private float centery;
        private float centerz;
        private float dx2;
        private float dy2;
        private float dz2;
        private int davg;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centery = yCoord + offset.getY() + ((dy % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);

            float factor = 1.8f;
            dx2 = dx == 0 ? .5f : ((dx + factor) * (dx + factor)) / 4.0f;
            dy2 = dy == 0 ? .5f : ((dy + factor) * (dy + factor)) / 4.0f;
            dz2 = dz == 0 ? .5f : ((dz + factor) * (dz + factor)) / 4.0f;
            davg = (int) ((dx + dy + dz + factor * 3) / 3);
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            if (y > centery) {
                return false;
            }
            double distance = Math.sqrt(squaredDistance3D(centerx, centery, centerz, x, y, z, dx2, dy2, dz2));
            return ((int) (distance * (davg / 2 + 1))) <= (davg / 2 - 1);
        }
    }

    static class FormulaBox implements IFormula {
        private int x1;
        private int y1;
        private int z1;
        private int x2;
        private int y2;
        private int z2;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            BlockPos tl = new BlockPos(xCoord - dx / 2 + offset.getX(), yCoord - dy / 2 + offset.getY(), zCoord - dz / 2 + offset.getZ());
            x1 = tl.getX();
            y1 = tl.getY();
            z1 = tl.getZ();
            x2 = x1 + dx;
            y2 = y1 + dy;
            z2 = z1 + dz;
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            return (x >= x1 && x < x2 && y >= y1 && y < y2 && z >= z1 && z < z2);
        }

        @Override
        public boolean isBorder(int x, int y, int z) {
            return (x == x1 || x == x2-1) || (y == y1 || y == y2-1) || (z == z1 || z == z2-1);
        }
    }

    static class FormulaCappedCylinder implements IFormula {
        private float centerx;
        private float centerz;
        private float dx2;
        private float dz2;
        private int davg;
        private int y1;
        private int y2;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);

            float factor = 1.7f;
            dx2 = dx == 0 ? .5f : ((dx + factor) * (dx + factor)) / 4.0f;
            dz2 = dz == 0 ? .5f : ((dz + factor) * (dz + factor)) / 4.0f;
            davg = (int) ((dx + dz + factor * 2) / 2);

            y1 = yCoord - dy / 2 + offset.getY();
            y2 = y1 + dy;
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            if (y < y1 || y >= y2) {
                return false;
            }
            double distance = Math.sqrt(squaredDistance2D(centerx, centerz, x, z, dx2, dz2));
            return ((int) (distance * (davg / 2 + 1))) <= (davg / 2 - 1);
        }
    }

    static class FormulaCylinder implements IFormula {
        private float centerx;
        private float centerz;
        private float dx2;
        private float dz2;
        private int davg;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);

            float factor = 1.7f;
            dx2 = dx == 0 ? .5f : ((dx + factor) * (dx + factor)) / 4.0f;
            dz2 = dz == 0 ? .5f : ((dz + factor) * (dz + factor)) / 4.0f;
            davg = (int) ((dx + dz + factor * 2) / 2);
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            double distance = Math.sqrt(squaredDistance2D(centerx, centerz, x, z, dx2, dz2));
            return ((int) (distance * (davg / 2 + 1))) <= (davg / 2 - 1);
        }
    }

    static class FormulaCone implements IFormula {
        private float centerx;
        private float centerz;
        private float dx2;
        private float dz2;
        private float dy;
        private float topy;
        private int davg;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            centerx = xCoord + offset.getX() + ((dx % 2 != 0) ? 0.0f : -.5f);
            centerz = zCoord + offset.getZ() + ((dz % 2 != 0) ? 0.0f : -.5f);

            float factor = 1.7f;
            dx2 = dx == 0 ? .5f : ((dx + factor) * (dx + factor)) / 4.0f;
            dz2 = dz == 0 ? .5f : ((dz + factor) * (dz + factor)) / 4.0f;
            davg = (int) ((dx + dz + factor * 2) / 2);
            this.dy = dy + .5f;     // Avoid division by zero
            topy = yCoord + offset.getY() + dy / 2;
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            double distance = Math.sqrt(squaredDistance2D(centerx, centerz, x, z, dx2, dz2));
            return ((int) (distance * (davg / 2 + 1))) <= (davg / 2 - 1) *  (topy-y) / dy;
        }
    }
    static class FormulaPrism implements IFormula {
        private int x1;
        private int y1;
        private int z1;
        private int x2;
        private int y2;
        private int z2;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            int dx = dimension.getX();
            int dy = dimension.getY();
            int dz = dimension.getZ();
            int xCoord = thisCoord.getX();
            int yCoord = thisCoord.getY();
            int zCoord = thisCoord.getZ();
            BlockPos tl = new BlockPos(xCoord - dx / 2 + offset.getX(), yCoord - dy / 2 + offset.getY(), zCoord - dz / 2 + offset.getZ());
            x1 = tl.getX();
            y1 = tl.getY();
            z1 = tl.getZ();
            x2 = x1 + dx;
            y2 = y1 + dy;
            z2 = z1 + dz;
        }

        @Override
        public boolean isInside(int x, int y, int z) {
            if (y < y1 || y >= y2) {
                return false;
            }
            int dy = y - y1;
            return (x >= x1 + dy && x < x2 - dy && z >= z1 + dy && z < z2 - dy);
        }
    }

    private abstract static class BoundedFormula implements IFormula {
        private int minZ;
        protected int minX;
        protected int minY;
        protected int width;
        protected int height;
        protected int depth;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            width = dimension.getX();
            height = dimension.getY();
            depth = dimension.getZ();
            minX = thisCoord.getX() + offset.getX() - width / 2;
            minY = thisCoord.getY() + offset.getY() - height / 2;
            minZ = thisCoord.getZ() + offset.getZ() - depth / 2;
        }

        @Override
        public final boolean isInside(int x, int y, int z) {
            int localX = x - minX;
            int localY = y - minY;
            int localZ = z - minZ;
            return localX >= 0 && localX < width && localY >= 0 && localY < height && localZ >= 0 && localZ < depth
                    && isInsideBounds(localX, localY, localZ);
        }

        protected abstract boolean isInsideBounds(int x, int y, int z);
    }

    static class FormulaArch extends BoundedFormula {
        private int[] columnTops;
        private int thickness;

        @Override
        public void setup(Level world, BlockPos thisCoord, BlockPos dimension, BlockPos offset, ItemStack card) {
            super.setup(world, thisCoord, dimension, offset, card);
            int halfSpan = Math.max(0, (width - 1) / 2);
            int rise = Math.min(halfSpan, (height - 1) / 2);
            int springline = height - 1 - rise;
            thickness = Math.max(1, Math.min(width, height) / 6);
            columnTops = new int[halfSpan + 1];
            for (int distance = 0; distance <= halfSpan; distance++) {
                double fraction = (double) distance / Math.max(1, halfSpan);
                columnTops[distance] = springline + (int) (rise * Math.sqrt(1 - fraction * fraction));
            }
        }

        @Override
        protected boolean isInsideBounds(int x, int y, int z) {
            int distance = distanceFromMiddle(x, width);
            int openingEdge = distance + thickness;
            // Inset the opening from the sides and top so the stepped arch stays connected.
            return y <= columnTops[distance]
                    && (openingEdge >= columnTops.length || y + thickness > columnTops[openingEdge]);
        }
    }

    static class FormulaGableRoof extends BoundedFormula {

        @Override
        protected boolean isInsideBounds(int x, int y, int z) {
            int run = Math.min(x, width - 1 - x);
            int halfSpan = (width - 1) / 2;
            return (long) y * halfSpan <= (long) run * (height - 1);
        }

        @Override
        public boolean isBorder(int x, int y, int z) {
            if (!isInside(x, y, z)) {
                return false;
            }
            // In hollow mode, expose the stepped slopes and leave the underside and gable ends open.
            int halfSpan = (width - 1) / 2;
            if (halfSpan == 0) {
                return y - minY == height - 1;
            }
            int localX = x - minX;
            int run = Math.min(localX, width - 1 - localX);
            int lowerRun = Math.max(0, run - 1);
            return y - minY >= (long) lowerRun * (height - 1) / halfSpan;
        }
    }

    static class FormulaHexagonalPrism extends BoundedFormula {

        @Override
        protected boolean isInsideBounds(int x, int y, int z) {
            int halfWidth = (width - 1) / 2;
            int halfDepth = (depth - 1) / 2;
            int dx = distanceFromMiddle(x, width);
            int dz = distanceFromMiddle(z, depth);
            return (long) dx * halfDepth <= 2L * (halfDepth - dz) * halfWidth;
        }
    }

    static class FormulaWedge extends BoundedFormula {

        @Override
        protected boolean isInsideBounds(int x, int y, int z) {
            return (long) y * (width - 1) <= (long) x * (height - 1);
        }
    }

    private static int distanceFromMiddle(int coordinate, int size) {
        return (size - 1) / 2 - Math.min(coordinate, size - 1 - coordinate);
    }

    private static float squaredDistance3D(float cx, float cy, float cz, float x1, float y1, float z1, float dx2, float dy2, float dz2) {
        return (x1 - cx) * (x1 - cx) / dx2 + (y1 - cy) * (y1 - cy) / dy2 + (z1 - cz) * (z1 - cz) / dz2;
    }

    private static float squaredDistance2D(float cx, float cz, float x1, float z1, float dx2, float dz2) {
        return (x1 - cx) * (x1 - cx) / dx2 + (z1 - cz) * (z1 - cz) / dz2;
    }

}
