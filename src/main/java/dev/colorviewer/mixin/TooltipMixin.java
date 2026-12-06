package dev.colorviewer.mixin;

import dev.colorviewer.InfoPanel;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** An item's tooltip lines as they are about to show (containers, profile viewers…): after every mod has added its own. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class TooltipMixin {
	@ModifyVariable(method = "setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;IILnet/minecraft/resources/Identifier;)V",
		at = @At("HEAD"), argsOnly = true)
	private List<Component> colorviewer$kind(List<Component> lines) {
		return InfoPanel.tooltipLines(lines);
	}
}
