package com.specshouts;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Shape;

/**
 * Draws one shout with its colour and effect, centred on (centerX, baselineY),
 * with the black drop shadow the game uses.
 */
final class ShoutRenderer
{
	private ShoutRenderer()
	{
	}

	static void draw(Graphics2D g, ShoutStyle style, int centerX, int baselineY, int cycle, int elapsed, int duration)
	{
		String text = style.text;
		if (text.isEmpty())
		{
			return;
		}

		FontMetrics fm = g.getFontMetrics();
		int width = fm.stringWidth(text);
		int x = centerX - width / 2;
		int y = baselineY;

		Shape oldClip = g.getClip();
		if (style.motion == ShoutStyle.MotionEffect.SCROLL)
		{
			g.clipRect(centerX - 50, baselineY - fm.getAscent() - 2, 100, fm.getHeight() + 4);
			x = centerX + ShoutStyle.scrollOffset(elapsed, duration, width);
		}
		else if (style.motion == ShoutStyle.MotionEffect.SLIDE)
		{
			g.clipRect(centerX - width / 2 - 10, baselineY - fm.getAscent() - 1, width + 20, fm.getHeight() + 6);
			y = baselineY + ShoutStyle.slideOffset(elapsed, duration);
		}

		boolean perChar = style.motion == ShoutStyle.MotionEffect.WAVE
			|| style.motion == ShoutStyle.MotionEffect.WAVE2
			|| style.motion == ShoutStyle.MotionEffect.SHAKE
			|| style.color == ShoutStyle.ColorEffect.RAINBOW;

		if (!perChar)
		{
			drawShadowed(g, text, x, y, style.colorAt(cycle, 0));
		}
		else
		{
			int cx = x;
			for (int i = 0; i < text.length(); i++)
			{
				String ch = text.substring(i, i + 1);
				drawShadowed(g, ch,
					cx + style.charOffsetX(i, cycle),
					y + style.charOffsetY(i, cycle, elapsed),
					style.colorAt(cycle, i));
				cx += fm.stringWidth(ch);
			}
		}

		g.setClip(oldClip);
	}

	private static void drawShadowed(Graphics2D g, String s, int x, int y, Color color)
	{
		g.setColor(Color.BLACK);
		g.drawString(s, x + 1, y + 1);
		g.setColor(color);
		g.drawString(s, x, y);
	}
}
