package com.specshouts;

import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import javax.swing.SwingUtilities;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.OverheadTextChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.WSClient;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@PluginDescriptor(
	name = "Battle Shouts",
	description = "Shout custom phrases above your head on specs, Vengeance, Lunar and Arceuus spells, and deaths",
	tags = {"special", "attack", "spec", "shout", "overhead", "text", "party", "vengeance", "lunar", "arceuus", "thrall", "battle"}
)
public class SpecShoutsPlugin extends Plugin
{
	// Overhead text timers count client cycles (20ms), and a game tick is 600ms.
	private static final int CLIENT_CYCLES_PER_TICK = 30;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private SpecShoutsConfig config;

	@Inject
	private PartyService partyService;

	@Inject
	private WSClient wsClient;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private SpecShoutsOverlay overlay;

	/** A shout currently being drawn. Only touched on the client thread. */
	static final class ActiveShout
	{
		final Player player;
		final ShoutStyle style;
		final int startCycle;
		final int duration;

		ActiveShout(Player player, ShoutStyle style, int startCycle, int duration)
		{
			this.player = player;
			this.style = style;
			this.startCycle = startCycle;
			this.duration = duration;
		}
	}

	// One shout per player; a new one replaces the old
	private final Map<Player, ActiveShout> activeShouts = new LinkedHashMap<>();

	private SpecShoutsPanel panel;
	private NavigationButton navButton;

	// Equipped weapon, for highlighting it in the panel (written on the client thread)
	private volatile int equippedId = -1;
	private volatile String equippedName;

	private volatile List<ShoutRule> rules = new ArrayList<>();
	private int lastSpecEnergy = -1;
	private int lastSpecShoutTick = -1;

	/**
	 * Specials that don't use special attack energy, so they're spotted by their animation instead.
	 * Soulreaper axe's Behead uses soul stacks; the (o) version has its own animation.
	 */
	private static final Set<Integer> NO_ENERGY_SPEC_ANIMATIONS = Set.of(
		AnimationID.VFX_HUMAN_AXE_SOULREAPER_SPECIAL,
		AnimationID.VFX_HUMAN_AXE_SOULREAPER_ORN_SPECIAL
	);

	// Vengeance: the cooldown varbit starts on both spells; the "active" varbit only on Vengeance (self)
	private static final String TASTE_VENGEANCE = "Taste vengeance!";
	private int lastVengCooldown;
	private int lastVengActive;
	private int vengCooldownStartTick = -1;
	private int vengActiveStartTick = -1;
	private boolean loggingIn = true;
	private int ignoreVengUntilTick = -1;
	// Lunar spells that share a casting animation: remember which one was clicked, then wait for its Magic XP
	private static final Map<String, String> XP_CONFIRMED_SPELLS = Map.of(
		"cure me", ShoutRule.CURE_ME,
		"heal other", ShoutRule.HEAL_OTHER,
		"cure other", ShoutRule.CURE_OTHER
	);
	// Long enough to walk over to a party member for Heal Other / Cure Other
	private static final int SPELL_CONFIRM_TICKS = 10;
	private String pendingSpell;
	private int pendingSpellUntilTick = -1;
	private int lastMagicXp = -1;

	// Arceuus: Death Charge is spotted by its cooldown starting; thralls and Mark of Darkness by their game messages
	private int lastDeathChargeCooldown;

	// Party members whose "Taste vengeance!" should be hidden because they sent a custom one
	private final Map<Player, Integer> hideVengeanceUntil = new HashMap<>();
	private String lastPhrase;

	@Provides
	SpecShoutsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SpecShoutsConfig.class);
	}

	@Override
	protected void startUp()
	{
		wsClient.registerMessage(SpecShoutMessage.class);
		rules = ShoutRule.parseAll(config.shouts());
		lastSpecEnergy = -1;

		panel = new SpecShoutsPanel(this);
		navButton = NavigationButton.builder()
			.tooltip("Battle Shouts")
			.icon(ImageUtil.loadImageResource(SpecShoutsPlugin.class, "icon.png"))
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);

		clientThread.invokeLater(this::updateEquippedWeapon);
		refreshPanel();
	}

	@Override
	protected void shutDown()
	{
		wsClient.unregisterMessage(SpecShoutMessage.class);
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(overlay);
		clientThread.invoke(activeShouts::clear);
		navButton = null;
		panel = null;
		equippedId = -1;
		equippedName = null;
		rules = new ArrayList<>();
		lastSpecEnergy = -1;
		lastPhrase = null;
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (SpecShoutsConfig.GROUP.equals(event.getGroup()) && SpecShoutsConfig.SHOUTS_KEY.equals(event.getKey()))
		{
			rules = ShoutRule.parseAll(config.shouts());
			refreshPanel();
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == InventoryID.WORN)
		{
			updateEquippedWeapon();
		}
	}

	private void updateEquippedWeapon()
	{
		int id = -1;
		String name = null;
		ItemContainer equipment = client.getItemContainer(InventoryID.WORN);
		if (equipment != null)
		{
			Item weapon = equipment.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
			if (weapon != null && weapon.getId() > 0)
			{
				id = weapon.getId();
				name = client.getItemDefinition(id).getName();
			}
		}

		if (id != equippedId || !Objects.equals(name, equippedName))
		{
			equippedId = id;
			equippedName = name;
			refreshPanel();
		}
	}

	private void refreshPanel()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.update(rules, equippedName, equippedId);
			}
		});
	}

	/**
	 * Called by the panel. Writes the list back to the config; onConfigChanged then reloads it.
	 */
	void saveRules(List<ShoutRule> newRules)
	{
		StringBuilder text = new StringBuilder("# Weapon : phrase | phrase | phrase");
		for (ShoutRule rule : newRules)
		{
			text.append('\n').append(ShoutRule.toLine(rule.getWeapon(), rule.getPhrases()));
		}
		configManager.setConfiguration(SpecShoutsConfig.GROUP, SpecShoutsConfig.SHOUTS_KEY, text.toString());
	}

	private static final String COLLAPSED_KEY = "collapsedSections";

	boolean isSectionCollapsed(String section)
	{
		return collapsedSections().contains(section);
	}

	/**
	 * Saves which side panel sections are folded, so they stay that way next time.
	 */
	void setSectionCollapsed(String section, boolean collapsed)
	{
		java.util.Set<String> sections = collapsedSections();
		if (collapsed ? sections.add(section) : sections.remove(section))
		{
			configManager.setConfiguration(SpecShoutsConfig.GROUP, COLLAPSED_KEY, String.join(",", sections));
		}
		refreshPanel();
	}

	private java.util.Set<String> collapsedSections()
	{
		java.util.Set<String> sections = new java.util.LinkedHashSet<>();
		String saved = configManager.getConfiguration(SpecShoutsConfig.GROUP, COLLAPSED_KEY);
		if (saved != null)
		{
			for (String s : saved.split(","))
			{
				if (!s.trim().isEmpty())
				{
					sections.add(s.trim());
				}
			}
		}
		return sections;
	}

	/**
	 * Shows a shout above your own head without using a spec, from clicking it in the panel.
	 */
	void preview(String phrase)
	{
		clientThread.invoke(() ->
		{
			Player local = client.getLocalPlayer();
			if (local != null)
			{
				showOverhead(local, phrase);
			}
		});
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			lastSpecEnergy = -1;
			activeShouts.clear();
			hideVengeanceUntil.clear();
			lastVengCooldown = 0;
			lastVengActive = 0;
			lastDeathChargeCooldown = 0;
			vengCooldownStartTick = -1;
			vengActiveStartTick = -1;
			loggingIn = true;
			pendingSpell = null;
			lastMagicXp = -1;
		}
		else if (state == GameState.LOGGED_IN && loggingIn)
		{
			// Varbits get restored right after login; don't mistake that for a cast
			loggingIn = false;
			ignoreVengUntilTick = client.getTickCount() + 2;
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		int varbit = event.getVarbitId();
		if (varbit == VarbitID.VENGEANCE_TIMELIMIT || varbit == VarbitID.VENGEANCE_REBOUND)
		{
			onVengeanceVarbit(varbit, event.getValue());
			return;
		}

		if (varbit == VarbitID.ARCEUUS_DEATH_CHARGE_COOLDOWN)
		{
			int value = event.getValue();
			// Same login guard as Vengeance: a cooldown restored at login isn't a cast
			if (value == 1 && lastDeathChargeCooldown == 0 && client.getTickCount() > ignoreVengUntilTick)
			{
				shoutFor(ShoutRule.DEATH_CHARGE);
			}
			lastDeathChargeCooldown = value;
			return;
		}

		if (event.getVarpId() != VarPlayerID.SA_ENERGY || varbit != -1)
		{
			return;
		}

		// Spec energy only goes down when a special attack is used; regen and restores push it up.
		int energy = event.getValue();
		boolean specUsed = lastSpecEnergy != -1 && energy < lastSpecEnergy;
		lastSpecEnergy = energy;

		if (specUsed)
		{
			onSpecialAttack();
		}
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		Player local = client.getLocalPlayer();
		if (local == null || event.getActor() != local)
		{
			return;
		}

		int animation = local.getAnimation();
		if (NO_ENERGY_SPEC_ANIMATIONS.contains(animation))
		{
			onSpecialAttack();
		}
		else if (animation == AnimationID.DREAM_PLAYER_HUMIDIFY_SPELL)
		{
			// Humidify has its own animation, so this works anywhere, including dousing Olm's fire wall
			shoutFor(ShoutRule.HUMIDIFY);
		}
	}

	// ---- Cure Me / Heal Other / Cure Other ----

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (!"cast".equalsIgnoreCase(Text.removeTags(event.getMenuOption()).trim()))
		{
			return;
		}

		// Target looks like "Heal Other" when picking the spell, or "Heal Other -> Name" when casting it
		String target = Text.removeTags(event.getMenuTarget());
		int arrow = target.indexOf("->");
		String spell = (arrow == -1 ? target : target.substring(0, arrow)).trim().toLowerCase(Locale.ROOT);

		String key = XP_CONFIRMED_SPELLS.get(spell);
		if (key != null)
		{
			pendingSpell = key;
			pendingSpellUntilTick = client.getTickCount() + SPELL_CONFIRM_TICKS;
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (event.getSkill() != Skill.MAGIC)
		{
			return;
		}

		int xp = event.getXp();
		boolean gained = lastMagicXp != -1 && xp > lastMagicXp;
		lastMagicXp = xp;

		if (gained && pendingSpell != null && client.getTickCount() <= pendingSpellUntilTick)
		{
			String key = pendingSpell;
			pendingSpell = null;
			shoutFor(key);
		}
	}

	private void onSpecialAttack()
	{
		// Don't shout twice if one spec is seen both ways in the same tick
		int tick = client.getTickCount();
		if (tick == lastSpecShoutTick)
		{
			return;
		}

		Player local = client.getLocalPlayer();
		ItemContainer equipment = client.getItemContainer(InventoryID.WORN);
		if (local == null || equipment == null)
		{
			return;
		}

		Item weapon = equipment.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
		if (weapon == null || weapon.getId() <= 0)
		{
			return;
		}

		String weaponName = client.getItemDefinition(weapon.getId()).getName();
		ShoutRule rule = findRule(weapon.getId(), weaponName);
		if (rule == null)
		{
			return;
		}

		lastSpecShoutTick = tick;
		shout(local, rule, false);
	}

	/**
	 * Picks a phrase from the rule, shows it above your head and shares it with the party.
	 */
	private void shout(Player local, ShoutRule rule, boolean replacesVengeance)
	{
		String phrase = pickPhrase(rule.getPhrases());
		showOverhead(local, phrase);

		if (config.shareWithParty() && partyService.isInParty())
		{
			partyService.send(new SpecShoutMessage(phrase, client.getWorld(), local.getId(), replacesVengeance));
		}
	}

	// ---- Vengeance ----

	private void onVengeanceVarbit(int varbit, int value)
	{
		int tick = client.getTickCount();
		boolean ignore = tick <= ignoreVengUntilTick;

		if (varbit == VarbitID.VENGEANCE_TIMELIMIT)
		{
			if (value == 1 && lastVengCooldown == 0 && !ignore)
			{
				vengCooldownStartTick = tick;
			}
			lastVengCooldown = value;
		}
		else
		{
			if (value == 1 && lastVengActive == 0 && !ignore)
			{
				vengActiveStartTick = tick;
			}
			lastVengActive = value;
		}

		// Both started together: you cast Vengeance on yourself
		if (vengCooldownStartTick != -1 && vengActiveStartTick != -1)
		{
			vengCooldownStartTick = -1;
			vengActiveStartTick = -1;
			shoutFor(ShoutRule.VENGEANCE);
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		int tick = client.getTickCount();

		// Cooldown started but Vengeance didn't go active on you: you cast Vengeance Other
		if (vengCooldownStartTick != -1 && tick > vengCooldownStartTick)
		{
			vengCooldownStartTick = -1;
			shoutFor(ShoutRule.VENGEANCE_OTHER);
		}
		// Vengeance went active without your cooldown: someone cast it on you. Nothing to say.
		if (vengActiveStartTick != -1 && tick > vengActiveStartTick)
		{
			vengActiveStartTick = -1;
		}

		hideVengeanceUntil.values().removeIf(until -> until < tick);
	}

	private void shoutFor(String key)
	{
		Player local = client.getLocalPlayer();
		ShoutRule rule = findKey(key);
		if (local != null && rule != null)
		{
			shout(local, rule, false);
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		// Only real game messages, so nobody can set it off by typing the same words in chat
		if (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM)
		{
			return;
		}

		String message = Text.removeTags(event.getMessage()).trim();
		if (message.startsWith("You resurrect a ") && message.endsWith(" thrall."))
		{
			shoutFor(ShoutRule.THRALL);
		}
		else if (message.equals("You have placed a Mark of Darkness upon yourself."))
		{
			shoutFor(ShoutRule.MARK_OF_DARKNESS);
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (event.getActor() == client.getLocalPlayer())
		{
			shoutFor(ShoutRule.DEATH);
		}
	}

	@Subscribe
	public void onOverheadTextChanged(OverheadTextChanged event)
	{
		if (!(event.getActor() instanceof Player) || !TASTE_VENGEANCE.equals(event.getOverheadText()))
		{
			return;
		}

		Player player = (Player) event.getActor();
		if (player == client.getLocalPlayer())
		{
			ShoutRule rule = findKey(ShoutRule.VENGEANCE_TRIGGER);
			if (rule != null)
			{
				hideTasteVengeance(player);
				shout(player, rule, true);
			}
			return;
		}

		Integer until = hideVengeanceUntil.get(player);
		if (until != null && client.getTickCount() <= until)
		{
			hideTasteVengeance(player);
		}
	}

	/**
	 * Hides the game's own "Taste vengeance!" so it doesn't overlap the custom shout.
	 * Done a moment later because the game sets the text's timer right after this event.
	 */
	private void hideTasteVengeance(Player player)
	{
		clientThread.invokeLater(() ->
		{
			if (TASTE_VENGEANCE.equals(player.getOverheadText()))
			{
				player.setOverheadText("");
				player.setOverheadCycle(0);
			}
		});
	}

	private ShoutRule findKey(String key)
	{
		for (ShoutRule rule : rules)
		{
			if (rule.isKey(key))
			{
				return rule;
			}
		}
		return null;
	}

	private ShoutRule findRule(int weaponId, String weaponName)
	{
		for (ShoutRule rule : rules)
		{
			if (rule.matches(weaponId, weaponName))
			{
				return rule;
			}
		}
		return null;
	}

	/**
	 * Random phrase, avoiding saying the same thing twice in a row when there's a choice.
	 */
	private String pickPhrase(List<String> phrases)
	{
		String phrase;
		int attempts = 0;
		do
		{
			phrase = phrases.get(ThreadLocalRandom.current().nextInt(phrases.size()));
		}
		while (phrases.size() > 1 && phrase.equals(lastPhrase) && ++attempts < 5);

		lastPhrase = phrase;
		return phrase;
	}

	@Subscribe
	public void onSpecShoutMessage(SpecShoutMessage message)
	{
		if (!config.showPartyShouts())
		{
			return;
		}

		PartyMember localMember = partyService.getLocalMember();
		if (localMember != null && localMember.getMemberId() == message.getMemberId())
		{
			return; // our own message echoed back; already shown locally
		}

		PartyMember sender = partyService.getMemberById(message.getMemberId());
		if (sender == null || message.getText() == null)
		{
			return;
		}

		// Party messages arrive off the client thread
		clientThread.invoke(() ->
		{
			if (message.getWorld() != client.getWorld())
			{
				return;
			}

			Player player = client.getTopLevelWorldView().players().byIndex(message.getPlayerIndex());
			if (player == null || !sameName(player.getName(), sender.getDisplayName()))
			{
				return;
			}

			String text = Text.removeTags(message.getText());
			if (text.length() > ShoutRule.MAX_PHRASE_LENGTH)
			{
				text = text.substring(0, ShoutRule.MAX_PHRASE_LENGTH);
			}
			showOverhead(player, text);

			if (message.isReplacesVengeance())
			{
				// Their "Taste vengeance!" may already be showing, or may arrive in a moment
				hideTasteVengeance(player);
				hideVengeanceUntil.put(player, client.getTickCount() + 3);
			}
		});
	}

	private static boolean sameName(String a, String b)
	{
		if (a == null || b == null)
		{
			return false;
		}
		return Objects.equals(Text.toJagexName(a).toLowerCase(), Text.toJagexName(b).toLowerCase());
	}

	private void showOverhead(Player player, String text)
	{
		ShoutStyle style = ShoutStyle.parse(text);
		if (style.text.isEmpty())
		{
			return;
		}
		activeShouts.put(player, new ActiveShout(player, style, client.getGameCycle(),
			config.durationTicks() * CLIENT_CYCLES_PER_TICK));
	}

	Collection<ActiveShout> getActiveShouts()
	{
		return activeShouts.values();
	}
}
