package dev.colorviewer.mixin;

import dev.colorviewer.Highlight;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Paints the slot of a rare piece before its item is drawn, so the colour sits behind the item. */
@Mixin(AbstractContainerScreen.class)
public abstract class SlotBackgroundMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void colorviewer$background(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		Highlight.background(g, slot);
	}
}
