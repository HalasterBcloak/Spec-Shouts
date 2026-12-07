package com.specshouts;

import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import javax.swing.SwingUtilities;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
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
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@PluginDescriptor(
	name = "Spec Shouts",
	description = "Shout a random custom phrase when you use a weapon's special attack",
	tags = {"special", "attack", "spec", "shout", "overhead", "text", "party"}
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

	private SpecShoutsPanel panel;
	private NavigationButton navButton;

	// Equipped weapon, for highlighting it in the panel (written on the client thread)
	private volatile int equippedId = -1;
	private volatile String equippedName;

	private volatile List<ShoutRule> rules = new ArrayList<>();
	private int lastSpecEnergy = -1;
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
			.tooltip("Spec Shouts")
			.icon(ImageUtil.loadImageResource(SpecShoutsPlugin.class, "icon.png"))
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);

		clientThread.invokeLater(this::updateEquippedWeapon);
		refreshPanel();
	}

	@Override
	protected void shutDown()
	{
		wsClient.unregisterMessage(SpecShoutMessage.class);
		clientToolbar.removeNavigation(navButton);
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
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarpId() != VarPlayerID.SA_ENERGY)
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

	private void onSpecialAttack()
	{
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

		String phrase = pickPhrase(rule.getPhrases());
		showOverhead(local, phrase);

		if (config.shareWithParty() && partyService.isInParty())
		{
			partyService.send(new SpecShoutMessage(phrase, client.getWorld(), local.getId()));
		}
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
		player.setOverheadText(text);
		player.setOverheadCycle(config.durationTicks() * CLIENT_CYCLES_PER_TICK);
	}
}
