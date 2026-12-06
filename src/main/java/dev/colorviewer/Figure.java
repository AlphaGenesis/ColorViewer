package dev.colorviewer;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * A 3D preview: a figure of you (your skin) wearing four leather pieces in the colours given, helmet to boots, turned by
 * dragging it. Drawn as an entity, so only in a world.
 */
final class Figure {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static RemotePlayer figure;
	/** How far it is turned, in degrees: shared by every screen. */
	private static float yaw = 25;

	private Figure() {}

	static boolean available() {
		return Minecraft.getInstance().level != null && Minecraft.getInstance().player != null;
	}

	/** A drag of dx units: the figure follows the mouse. */
	static void turn(double dx) {
		yaw -= (float) dx * 2;
	}

	/** The figure in the box x1, y1 – x2, y2 (panel units); hexes helmet to boots, null for no piece in that slot. */
	static void draw(GuiGraphicsExtractor g, List<String> hexes, int x1, int y1, int x2, int y2) {
		if (!available()) return;
		Minecraft mc = Minecraft.getInstance();
		if (figure == null || figure.level() != mc.level) {
			figure = new RemotePlayer(mc.level, mc.player.getGameProfile());
			figure.setId(-4242); // never in the world: an id of its own for the renderer
		}
		for (int j = 0; j < 4; j++) {
			ItemStack it = j < hexes.size() && hexes.get(j) != null ? Ui.leather(j, hexes.get(j)) : null;
			figure.setItemSlot(SLOTS[j], it == null ? ItemStack.EMPTY : it.copy());
		}
		@SuppressWarnings({"unchecked", "rawtypes"})
		EntityRenderState st = ((EntityRenderer) mc.getEntityRenderDispatcher().getRenderer(figure)).createRenderState(figure, 1);
		st.shadowPieces.clear();
		st.outlineColor = 0;
		if (st instanceof LivingEntityRenderState l) {
			l.bodyRot = 180 + yaw;
			l.yRot = 0;
			l.xRot = 0;
			l.boundingBoxWidth /= l.scale;
			l.boundingBoxHeight /= l.scale;
			l.scale = 1;
		}
		// In window GUI units: an entity is drawn apart, the panel's pose is not applied to it.
		Vector2f a = g.pose().transformPosition(x1, y1, new Vector2f()), b = g.pose().transformPosition(x2, y2, new Vector2f());
		g.entity(st, (b.y - a.y) / 2.3f, new Vector3f(0, st.boundingBoxHeight / 2, 0), new Quaternionf().rotateZ((float) Math.PI), new Quaternionf(),
			Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y));
	}
}
