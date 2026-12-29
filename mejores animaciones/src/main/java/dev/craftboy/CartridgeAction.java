package dev.craftboy;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** El cliente pide al servidor que mueva o grabe un cartucho. */
public record CartridgeAction(int action, String rom) implements CustomPacketPayload {
	public static final int WRITE = 0, INSERT = 1, EJECT = 2;
	public static final CustomPacketPayload.Type<CartridgeAction> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(CraftBoyMod.ID, "cartridge"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CartridgeAction> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, CartridgeAction::action,
			ByteBufCodecs.STRING_UTF8, CartridgeAction::rom,
			CartridgeAction::new);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
