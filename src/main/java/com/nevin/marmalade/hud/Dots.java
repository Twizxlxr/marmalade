package com.nevin.marmalade.hud;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.nevin.marmalade.hooks.Hooks;
import com.nevin.marmalade.mixin.GuiGraphicsExtractorAccessor;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/** Many small squares of one colour, drawn as a single shape: thousands of separate fills would slow the frame down. */
public final class Dots {
	private float[] at = new float[256];
	private int count;

	public void add(float x, float y) {
		if (count + 2 > at.length) {
			at = Arrays.copyOf(at, at.length * 2);
		}
		at[count++] = x;
		at[count++] = y;
	}

	/** The dots added since the last time, to draw now or again later. */
	public float[] take() {
		float[] dots = Arrays.copyOf(at, count);
		count = 0;
		return dots;
	}

	/** Draws the dots added since the last time, each size by size GUI pixels from its top left corner. */
	public void draw(GuiGraphicsExtractor g, float size, int color) {
		draw(g, take(), size, color);
	}

	public static void draw(GuiGraphicsExtractor g, float[] dots, float size, int color) {
		if (dots.length == 0) {
			return;
		}
		if (!Hooks.isOk("GuiGraphicsExtractorAccessor")) {
			for (int i = 0; i < dots.length; i += 2) {
				g.pose().pushMatrix();
				g.pose().translate(dots[i], dots[i + 1]);
				g.fill(0, 0, (int) size, (int) size, color);
				g.pose().popMatrix();
			}
			return;
		}
		float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
		for (int i = 0; i < dots.length; i += 2) {
			x0 = Math.min(x0, dots[i]);
			y0 = Math.min(y0, dots[i + 1]);
			x1 = Math.max(x1, dots[i] + size);
			y1 = Math.max(y1, dots[i + 1] + size);
		}
		int left = (int) Math.floor(x0), top = (int) Math.floor(y0);
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		var bounds = new ScreenRectangle(left, top, (int) Math.ceil(x1) - left, (int) Math.ceil(y1) - top).transformMaxBounds(pose);
		((GuiGraphicsExtractorAccessor) g).marmalade$guiRenderState().addGuiElement(new Shape(pose, dots, size, color, bounds));
	}

	private record Shape(Matrix3x2f pose, float[] dots, float size, int color, ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < dots.length; i += 2) {
				float x = dots[i], y = dots[i + 1];
				out.addVertexWith2DPose(pose, x, y).setColor(color);
				out.addVertexWith2DPose(pose, x, y + size).setColor(color);
				out.addVertexWith2DPose(pose, x + size, y + size).setColor(color);
				out.addVertexWith2DPose(pose, x + size, y).setColor(color);
			}
		}

		@Override
		public GuiPipeline pipeline() {
			return GuiPipeline.DEFAULT;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public @Nullable ScreenRectangle scissorArea() {
			return null;
		}
	}
}
