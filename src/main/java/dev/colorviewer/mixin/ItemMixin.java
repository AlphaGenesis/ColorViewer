package dev.colorviewer.mixin;

import dev.colorviewer.Highlight;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every item drawn in a GUI: on a screen without slots (a profile viewer), a rare piece gets its background behind it. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class ItemMixin {
	@Inject(method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V", at = @At("HEAD"))
	private void colorviewer$background(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, CallbackInfo ci) {
		Highlight.viewerItem((GuiGraphicsExtractor) (Object) this, stack, x, y);
	}
}
