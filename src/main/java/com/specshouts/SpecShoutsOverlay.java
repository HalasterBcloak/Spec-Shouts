package com.specshouts;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Iterator;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws active shouts above players' heads, with chat colours and effects.
 */
class SpecShoutsOverlay extends Overlay
{
	// Roughly where the game puts its own overhead chat
	private static final int HEIGHT_ABOVE_HEAD = 40;

	private final Client client;
	private final SpecShoutsPlugin plugin;

	@Inject
	SpecShoutsOverlay(Client client, SpecShoutsPlugin plugin)
	{
		this.client = client;
		this.plugin = plugin;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
		setPriority(PRIORITY_HIGH);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		int cycle = client.getGameCycle();
		graphics.setFont(FontManager.getRunescapeBoldFont());

		Iterator<SpecShoutsPlugin.ActiveShout> it = plugin.getActiveShouts().iterator();
		while (it.hasNext())
		{
			SpecShoutsPlugin.ActiveShout shout = it.next();
			int elapsed = cycle - shout.startCycle;
			if (elapsed >= shout.duration || elapsed < 0)
			{
				it.remove();
				continue;
			}

			Player player = shout.player;
			Point p = player.getCanvasTextLocation(graphics, shout.style.text, player.getLogicalHeight() + HEIGHT_ABOVE_HEAD);
			if (p == null)
			{
				continue; // off screen
			}

			ShoutRenderer.draw(graphics, shout.style, p.getX() + graphics.getFontMetrics().stringWidth(shout.style.text) / 2,
				p.getY(), cycle, elapsed, shout.duration);
		}
		return null;
	}
}
