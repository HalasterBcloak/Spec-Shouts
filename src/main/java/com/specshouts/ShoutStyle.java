package com.specshouts;

import java.awt.Color;
import java.util.Locale;

/**
 * Chat effects, written the same way as in game: an optional colour, then an optional effect,
 * then the text. For example "red:wave:Stab stab!" or "flash1:Big hit".
 *
 * Timings use client cycles (20ms each), like the game's own overhead text.
 */
final class ShoutStyle
{
	enum ColorEffect
	{
		YELLOW, RED, GREEN, CYAN, PURPLE, WHITE,
		FLASH1, FLASH2, FLASH3,
		GLOW1, GLOW2, GLOW3,
		RAINBOW
	}

	enum MotionEffect
	{
		NONE, WAVE, WAVE2, SHAKE, SCROLL, SLIDE
	}

	final ColorEffect color;
	final MotionEffect motion;
	final String text;

	private ShoutStyle(ColorEffect color, MotionEffect motion, String text)
	{
		this.color = color;
		this.motion = motion;
		this.text = text;
	}

	/**
	 * Reads up to one colour and one effect prefix. Unknown prefixes are left as part of the text,
	 * same as the game.
	 */
	static ShoutStyle parse(String raw)
	{
		ColorEffect color = null;
		MotionEffect motion = null;
		String rest = raw == null ? "" : raw.trim();

		for (int i = 0; i < 2; i++)
		{
			int colon = rest.indexOf(':');
			if (colon <= 0)
			{
				break;
			}
			String prefix = rest.substring(0, colon).trim().toLowerCase(Locale.ROOT);

			ColorEffect c = color == null ? colorFor(prefix) : null;
			MotionEffect m = motion == null ? motionFor(prefix) : null;
			if (c != null)
			{
				color = c;
			}
			else if (m != null)
			{
				motion = m;
			}
			else
			{
				break;
			}
			rest = rest.substring(colon + 1).trim();
		}

		return new ShoutStyle(
			color == null ? ColorEffect.YELLOW : color,
			motion == null ? MotionEffect.NONE : motion,
			rest);
	}

	private static ColorEffect colorFor(String prefix)
	{
		for (ColorEffect c : ColorEffect.values())
		{
			if (c.name().toLowerCase(Locale.ROOT).equals(prefix))
			{
				return c;
			}
		}
		return null;
	}

	private static MotionEffect motionFor(String prefix)
	{
		for (MotionEffect m : MotionEffect.values())
		{
			if (m != MotionEffect.NONE && m.name().toLowerCase(Locale.ROOT).equals(prefix))
			{
				return m;
			}
		}
		return null;
	}

	// ---- colours ----

	/**
	 * Colour of character {@code index} at game cycle {@code cycle}.
	 */
	Color colorAt(int cycle, int index)
	{
		int c = Math.floorMod(cycle, 150);
		switch (color)
		{
			case RED:
				return new Color(0xFF0000);
			case GREEN:
				return new Color(0x00FF00);
			case CYAN:
				return new Color(0x00FFFF);
			case PURPLE:
				return new Color(0xFF00FF);
			case WHITE:
				return new Color(0xFFFFFF);
			case FLASH1:
				return new Color(Math.floorMod(cycle, 20) < 10 ? 0xFF0000 : 0xFFFF00);
			case FLASH2:
				return new Color(Math.floorMod(cycle, 20) < 10 ? 0x0000FF : 0x00FFFF);
			case FLASH3:
				return new Color(Math.floorMod(cycle, 20) < 10 ? 0x00B000 : 0x80FF80);
			case GLOW1: // red -> yellow -> green -> cyan
				if (c < 50)
				{
					return new Color(0xFF0000 + 0x500 * c);
				}
				if (c < 100)
				{
					return new Color(0xFFFF00 - 0x50000 * (c - 50));
				}
				return new Color(0x00FF00 + 5 * (c - 100));
			case GLOW2: // red -> magenta -> blue -> red
				if (c < 50)
				{
					return new Color(0xFF0000 + 5 * c);
				}
				if (c < 100)
				{
					return new Color(0xFF00FF - 0x50000 * (c - 50));
				}
				return new Color(0x0000FF + 0x50000 * (c - 100) - 5 * (c - 100));
			case GLOW3: // white -> green -> white -> cyan
				if (c < 50)
				{
					return new Color(0xFFFFFF - 0x50005 * c);
				}
				if (c < 100)
				{
					return new Color(0x00FF00 + 0x50005 * (c - 50));
				}
				return new Color(0xFFFFFF - 0x50000 * (c - 100));
			case RAINBOW:
				float hue = (Math.floorMod(cycle * 2 + index * 12, 360)) / 360f;
				return Color.getHSBColor(hue, 1f, 1f);
			case YELLOW:
			default:
				return new Color(0xFFFF00);
		}
	}

	/**
	 * A fixed colour for showing the shout in the side panel.
	 */
	Color previewColor()
	{
		return colorAt(0, 0);
	}

	// ---- motion ----

	/** Sideways wobble per character (wave2 only). */
	int charOffsetX(int index, int cycle)
	{
		if (motion == MotionEffect.WAVE2)
		{
			return (int) (Math.sin(index / 5.0 + cycle / 5.0) * 5.0);
		}
		return 0;
	}

	int charOffsetY(int index, int cycle, int elapsed)
	{
		switch (motion)
		{
			case WAVE:
				return (int) (Math.sin(index / 2.0 + cycle / 5.0) * 5.0);
			case WAVE2:
				return (int) (Math.sin(index / 3.0 + cycle / 5.0) * 5.0);
			case SHAKE:
				double amplitude = Math.max(0, 7.0 - elapsed / 8.0);
				return (int) (Math.sin(index / 1.5 + cycle) * amplitude);
			default:
				return 0;
		}
	}

	/**
	 * Scroll: text moves right to left across a 100px window over the whole display time.
	 */
	static int scrollOffset(int elapsed, int duration, int textWidth)
	{
		return 50 - elapsed * (textWidth + 100) / Math.max(1, duration);
	}

	/**
	 * Slide: drops in from above for the first 25 cycles, drops away for the last 25.
	 */
	static int slideOffset(int elapsed, int duration)
	{
		if (elapsed < 25)
		{
			return elapsed - 25;
		}
		int left = duration - elapsed;
		if (left < 25)
		{
			return 25 - left;
		}
		return 0;
	}
}
