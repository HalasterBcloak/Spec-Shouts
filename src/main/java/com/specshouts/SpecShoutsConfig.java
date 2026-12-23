package com.specshouts;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(SpecShoutsConfig.GROUP)
public interface SpecShoutsConfig extends Config
{
	String GROUP = "specshouts";
	String SHOUTS_KEY = "shouts";

	@ConfigItem(
		keyName = SHOUTS_KEY,
		name = "Weapon shouts",
		description = "One weapon per line:  Weapon name : phrase | phrase | phrase. "
			+ "Weapon can be its exact name, an item ID, or a name ending in * to match variants "
			+ "(e.g. Dragon dagger*). A line starting with * on its own matches any weapon. "
			+ "Lines starting with # are ignored. Chat effects work like in game, e.g. red:wave:Stab stab! "
			+ "In place of a weapon you can use [Vengeance], [Vengeance Other], [Vengeance trigger], [Death], "
			+ "[Cure Me], [Heal Other], [Cure Other], [Humidify], [Thrall], [Death Charge] or [Mark of Darkness].",
		position = 0
	)
	default String shouts()
	{
		return "# Weapon : phrase | phrase | phrase\n"
			+ "Dragon dagger* : red:wave:Stab stab! | Double trouble!\n"
			+ "Armadyl godsword : flash1:For Armadyl! | glow1:shake:Big number incoming";
	}

	@Range(min = 1, max = 20)
	@Units(Units.TICKS)
	@ConfigItem(
		keyName = "durationTicks",
		name = "Display time",
		description = "How long the text stays above the head (1 tick = 0.6 seconds)",
		position = 1
	)
	default int durationTicks()
	{
		return 5;
	}

	@ConfigItem(
		keyName = "shareWithParty",
		name = "Share with party",
		description = "Send your shouts to your party so they see them above your head",
		position = 2
	)
	default boolean shareWithParty()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showPartyShouts",
		name = "Show party shouts",
		description = "Show shouts from party members above their heads",
		position = 3
	)
	default boolean showPartyShouts()
	{
		return true;
	}
}
