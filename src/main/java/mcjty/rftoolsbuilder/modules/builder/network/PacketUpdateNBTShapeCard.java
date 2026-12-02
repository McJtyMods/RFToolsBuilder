package mcjty.rftoolsbuilder.modules.builder.network;

import mcjty.lib.network.CustomPacketPayload;
import mcjty.lib.network.PlayPayloadContext;
import mcjty.lib.network.TypedMapTools;
import mcjty.lib.typed.Key;
import mcjty.lib.typed.Type;
import mcjty.lib.typed.TypedMap;
import mcjty.rftoolsbuilder.RFToolsBuilder;
import mcjty.rftoolsbuilder.modules.builder.items.ShapeCardItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;

/**
 * This is a packet that can be used to update the NBT on the held item of a player.
 */
public record PacketUpdateNBTShapeCard(TypedMap args) implements CustomPacketPayload {

    public static final ResourceLocation ID = new ResourceLocation(RFToolsBuilder.MODID, "updatenbtshapecard");

    @Override
    public void write(FriendlyByteBuf buf) {
        TypedMapTools.writeArguments(buf, args);
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    public static PacketUpdateNBTShapeCard create(FriendlyByteBuf buf) {
        return new PacketUpdateNBTShapeCard(TypedMapTools.readArguments(buf));
    }

    public static PacketUpdateNBTShapeCard create(TypedMap arguments) {
        return new PacketUpdateNBTShapeCard(arguments);
    }

    public void handle(PlayPayloadContext ctx) {
        ctx.workHandler().submitAsync(() -> {
            ctx.player().ifPresent(playerEntity -> {
                ItemStack heldItem = playerEntity.getItemInHand(InteractionHand.MAIN_HAND);
                if (!(heldItem.getItem() instanceof ShapeCardItem)) {
                    return;
                }
                CompoundTag edits = new CompoundTag();
                for (Key<?> akey : args.getKeys()) {
                    String key = akey.name();
                    if (Type.STRING.equals(akey.type())) {
                        edits.putString(key, (String) args.get(akey));
                    } else if (Type.INTEGER.equals(akey.type())) {
                        edits.putInt(key, (Integer) args.get(akey));
                    } else if (Type.BOOLEAN.equals(akey.type())) {
                        edits.putBoolean(key, (Boolean) args.get(akey));
                    }
                }
                PacketUpdateNBTItemInventoryShape.applyCardEdits(heldItem, edits, false);
            });
        });
    }
}
