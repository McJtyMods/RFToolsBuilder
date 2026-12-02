package mcjty.rftoolsbuilder.setup;

import mcjty.lib.McJtyLib;
import mcjty.lib.typed.Key;
import mcjty.lib.typed.Type;
import mcjty.rftoolsbuilder.RFToolsBuilder;
import mcjty.rftoolsbuilder.modules.builder.client.BuilderHighlightRenderer;
import mcjty.rftoolsbuilder.shapes.ScanDataManagerClient;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;

import java.util.List;

public class ClientCommandHandler {

    public static final String CMD_RETURN_SCANNER_CONTENTS = "returnScannerContents";
    public static final Key<List<ItemStack>> PARAM_STACKS = new Key<>("stacks", Type.ITEMSTACK_LIST);

    public static final String CMD_RETURN_SCANNER_SEARCH = "returnScannerSearch";
    public static final Key<List<BlockPos>> PARAM_INVENTORIES = new Key<>("inventories", Type.POS_LIST);

    public static final Key<Integer> PARAM_ID = new Key<>("id", Type.INTEGER);
    public static final Key<String> PARAM_NAME = new Key<>("name", Type.STRING);


    public static final String CMD_RETURN_SCAN_DIRTY = "returnScanDirty";
    public static final Key<Integer> PARAM_SCANID = new Key<>("scanid", Type.INTEGER);
    public static final Key<Integer> PARAM_COUNTER = new Key<>("counter", Type.INTEGER);

    public static final String CMD_RETURN_ENERGY_CONSUMPTION = "returnEnergyConsumption";
    public static final Key<Integer> PARAM_ENERGY = new Key<>("energy", Type.INTEGER);


    public static final String CMD_POSITION_TO_CLIENT = "positionToClient";
    public static final Key<BlockPos> PARAM_POS = new Key<>("pos", Type.BLOCKPOS);
    public static final Key<BlockPos> PARAM_SCAN = new Key<>("scan", Type.BLOCKPOS);


    public static void registerCommands() {
        McJtyLib.registerClientCommand(RFToolsBuilder.MODID, CMD_RETURN_SCAN_DIRTY, (player, arguments) -> {
            ScanDataManagerClient.getScansClient().getOrCreateScan(arguments.get(PARAM_SCANID))
                    .setDirtyCounter(arguments.get(PARAM_COUNTER));
            return true;
        });
//        McJtyLib.registerClientCommand(RFToolsBuilder.MODID, CMD_RETURN_ENERGY_CONSUMPTION, (player, arguments) -> {
//            GuiLocator.energyConsumption = arguments.get(PARAM_ENERGY);
//            return true;
//        });
        McJtyLib.registerClientCommand(RFToolsBuilder.MODID, CMD_POSITION_TO_CLIENT, (player, arguments) -> {
            BuilderHighlightRenderer.update(arguments.get(PARAM_POS), arguments.get(PARAM_SCAN));
            return true;
        });
    }
}
