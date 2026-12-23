package com.specshouts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * One line of the "Weapon shouts" config: which weapon it applies to and the phrases to pick from.
 */
class ShoutRule
{
	static final int MAX_PHRASE_LENGTH = 80;

	// Special entries that aren't weapons
	static final String VENGEANCE = "[Vengeance]";
	static final String VENGEANCE_OTHER = "[Vengeance Other]";
	static final String VENGEANCE_TRIGGER = "[Vengeance trigger]";
	static final String DEATH = "[Death]";
	static final String CURE_ME = "[Cure Me]";
	static final String HEAL_OTHER = "[Heal Other]";
	static final String CURE_OTHER = "[Cure Other]";
	static final String HUMIDIFY = "[Humidify]";
	static final String THRALL = "[Thrall]";
	static final String DEATH_CHARGE = "[Death Charge]";
	static final String MARK_OF_DARKNESS = "[Mark of Darkness]";

	private final String weapon;    // as the user typed it, e.g. "Dragon dagger*"
	private final String name;      // lower-case name, or prefix when wildcard
	private final boolean wildcard; // name ended in *
	private final int itemId;       // -1 unless the weapon was given as an item ID

	private final List<String> phrases;

	private ShoutRule(String weapon, String name, boolean wildcard, int itemId, List<String> phrases)
	{
		this.weapon = weapon;
		this.name = name;
		this.wildcard = wildcard;
		this.itemId = itemId;
		this.phrases = Collections.unmodifiableList(phrases);
	}

	String getWeapon()
	{
		return weapon;
	}

	List<String> getPhrases()
	{
		return phrases;
	}

	/** True for the [Vengeance] style entries, which never match a weapon. */
	boolean isSpecial()
	{
		return weapon.startsWith("[") && weapon.endsWith("]");
	}

	boolean isKey(String key)
	{
		return weapon.equalsIgnoreCase(key);
	}

	boolean matches(int weaponId, String weaponName)
	{
		if (isSpecial())
		{
			return false;
		}

		if (itemId != -1)
		{
			return itemId == weaponId;
		}

		String lower = weaponName == null ? "" : weaponName.toLowerCase(Locale.ROOT);
		return wildcard ? lower.startsWith(name) : lower.equals(name);
	}

	/**
	 * Parses the config text. Bad lines are skipped rather than failing the whole config.
	 */
	static List<ShoutRule> parseAll(String config)
	{
		List<ShoutRule> rules = new ArrayList<>();
		if (config == null)
		{
			return rules;
		}

		for (String rawLine : config.split("\\r?\\n"))
		{
			ShoutRule rule = parse(rawLine);
			if (rule != null)
			{
				rules.add(rule);
			}
		}
		return rules;
	}

	static ShoutRule parse(String rawLine)
	{
		String line = rawLine.trim();
		if (line.isEmpty() || line.startsWith("#"))
		{
			return null;
		}

		int colon = line.indexOf(':');
		if (colon <= 0)
		{
			return null;
		}

		String weapon = line.substring(0, colon).trim();
		List<String> phrases = new ArrayList<>();
		for (String phrase : line.substring(colon + 1).split("\\|"))
		{
			phrase = phrase.trim();
			if (!phrase.isEmpty())
			{
				phrases.add(phrase.length() > MAX_PHRASE_LENGTH ? phrase.substring(0, MAX_PHRASE_LENGTH) : phrase);
			}
		}

		if (weapon.isEmpty() || phrases.isEmpty())
		{
			return null;
		}

		if (weapon.matches("\\d+"))
		{
			try
			{
				return new ShoutRule(weapon, "", false, Integer.parseInt(weapon), phrases);
			}
			catch (NumberFormatException e)
			{
				return null;
			}
		}

		boolean wildcard = weapon.endsWith("*");
		String name = wildcard ? weapon.substring(0, weapon.length() - 1).trim() : weapon;
		return new ShoutRule(weapon, name.toLowerCase(Locale.ROOT), wildcard, -1, phrases);
	}

	/**
	 * Builds a config line. Strips characters that would break the line format.
	 */
	static String toLine(String weapon, List<String> phrases)
	{
		StringBuilder sb = new StringBuilder(cleanWeapon(weapon)).append(" : ");
		for (int i = 0; i < phrases.size(); i++)
		{
			if (i > 0)
			{
				sb.append(" | ");
			}
			sb.append(cleanPhrase(phrases.get(i)));
		}
		return sb.toString();
	}

	static String cleanWeapon(String weapon)
	{
		return weapon.replace(":", "").replace("\n", " ").replace("\r", " ").trim();
	}

	static String cleanPhrase(String phrase)
	{
		String p = phrase.replace("|", "/").replace("\n", " ").replace("\r", " ").trim();
		return p.length() > MAX_PHRASE_LENGTH ? p.substring(0, MAX_PHRASE_LENGTH) : p;
	}
}
