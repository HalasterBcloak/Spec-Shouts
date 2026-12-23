package com.specshouts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/**
 * Side panel for adding weapons, Vengeance, Lunar spell and death shouts, and their phrases. It edits the same list as the
 * "Weapon shouts" box in the plugin settings, so changes in either place show in both.
 */
class SpecShoutsPanel extends PluginPanel
{
	private static final Color ACTIVE_COLOR = ColorScheme.BRAND_ORANGE;
	private static final int TEXT_WIDTH = 150;

	// Fixed Vengeance cards: config key and the title shown on the card
	private static final String[][] VENGEANCE_CARDS = {
		{ShoutRule.VENGEANCE, "When you cast Vengeance"},
		{ShoutRule.VENGEANCE_OTHER, "When you cast Vengeance Other"},
		{ShoutRule.VENGEANCE_TRIGGER, "When your Vengeance triggers"},
	};

	private static final String[][] LUNAR_CARDS = {
		{ShoutRule.CURE_ME, "When you cast Cure Me"},
		{ShoutRule.HEAL_OTHER, "When you cast Heal Other"},
		{ShoutRule.CURE_OTHER, "When you cast Cure Other"},
		{ShoutRule.HUMIDIFY, "When you cast Humidify"},
	};

	private static final String[][] ARCEUUS_CARDS = {
		{ShoutRule.THRALL, "When you summon a thrall"},
		{ShoutRule.DEATH_CHARGE, "When you cast Death Charge"},
		{ShoutRule.MARK_OF_DARKNESS, "When you cast Mark of Darkness"},
	};

	private static final String[][] DEATH_CARDS = {
		{ShoutRule.DEATH, "When you die"},
	};

	// Section names; also how their folded state is saved
	private static final String SECTION_WEAPONS = "Weapons";
	private static final String[] ALL_SECTIONS = {SECTION_WEAPONS, "Vengeance", "Lunar spells", "Arceuus spells", "Death"};

	private final SpecShoutsPlugin plugin;

	private final JLabel equippedLabel = new JLabel();
	private final JButton addEquippedButton = new JButton("Add equipped weapon");
	private final JTextField weaponField = new JTextField();
	private final JPanel listPanel = new JPanel();

	private List<ShoutRule> rules = new ArrayList<>();
	private String equippedName;

	SpecShoutsPanel(SpecShoutsPlugin plugin)
	{
		this.plugin = plugin;

		setLayout(new BorderLayout(0, 8));
		setBorder(new EmptyBorder(10, 10, 10, 10));

		JPanel top = new JPanel();
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		top.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Battle Shouts");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		top.add(leftAligned(title));
		top.add(spacer(4));

		equippedLabel.setFont(FontManager.getRunescapeSmallFont());
		top.add(leftAligned(equippedLabel));
		top.add(spacer(4));

		addEquippedButton.setFocusPainted(false);
		addEquippedButton.addActionListener(e ->
		{
			if (equippedName != null)
			{
				addWeapon(equippedName);
			}
		});
		top.add(leftAligned(addEquippedButton));
		top.add(spacer(8));

		top.add(leftAligned(smallGrey("Add a weapon by name or item ID. End a name with * to match all its variants.")));
		top.add(spacer(2));

		weaponField.addActionListener(e -> addWeaponFromField());
		top.add(inputRow(weaponField, "Add", this::addWeaponFromField));
		top.add(spacer(6));

		top.add(leftAligned(smallGrey("Click a shout to preview it above your head. "
			+ "Chat effects work like in game, e.g. red:wave:Stab stab! or flash1:Big hit")));

		add(top, BorderLayout.NORTH);

		listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
		listPanel.setBackground(ColorScheme.DARK_GRAY_COLOR);
		add(listPanel, BorderLayout.CENTER);

		update(rules, null, -1);
	}

	/**
	 * Redraws the panel. Must be called on the Swing thread.
	 */
	void update(List<ShoutRule> rules, String equippedName, int equippedId)
	{
		this.rules = new ArrayList<>(rules);
		this.equippedName = equippedName;

		ShoutRule active = null;
		if (equippedName != null)
		{
			for (ShoutRule rule : rules)
			{
				if (rule.matches(equippedId, equippedName))
				{
					active = rule;
					break;
				}
			}
		}

		if (equippedName == null)
		{
			equippedLabel.setText("Equipped: nothing");
			equippedLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		}
		else if (active == null)
		{
			equippedLabel.setText(html("Equipped: " + equippedName + " (no shouts)"));
			equippedLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		}
		else
		{
			int count = active.getPhrases().size();
			equippedLabel.setText(html("Equipped: " + equippedName + " (" + count + (count == 1 ? " shout)" : " shouts)")));
			equippedLabel.setForeground(ACTIVE_COLOR);
		}

		addEquippedButton.setEnabled(equippedName != null && indexOfKey(rules, equippedName) == -1);

		listPanel.removeAll();

		// Expand / collapse all
		JPanel allLinks = new JPanel(new BorderLayout());
		allLinks.setOpaque(false);
		JPanel links = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
		links.setOpaque(false);
		links.add(link("Expand all", () -> setAllCollapsed(false)));
		links.add(link("Collapse all", () -> setAllCollapsed(true)));
		allLinks.add(links, BorderLayout.EAST);
		allLinks.setAlignmentX(LEFT_ALIGNMENT);
		listPanel.add(allLinks);
		listPanel.add(spacer(4));

		// Weapons
		int weaponCount = 0;
		int weaponShouts = 0;
		for (ShoutRule rule : rules)
		{
			if (!rule.isSpecial())
			{
				weaponCount++;
				weaponShouts += rule.getPhrases().size();
			}
		}
		boolean weaponsCollapsed = plugin.isSectionCollapsed(SECTION_WEAPONS);
		listPanel.add(sectionHeader(SECTION_WEAPONS, weaponsCollapsed, weaponShouts == 0 ? "" : shoutCount(weaponShouts)));
		if (!weaponsCollapsed)
		{
			for (ShoutRule rule : rules)
			{
				if (!rule.isSpecial())
				{
					listPanel.add(card(rule.getWeapon(), displayName(rule.getWeapon()), rule.getPhrases(), rule == active, true));
					listPanel.add(spacer(6));
				}
			}
			if (weaponCount == 0)
			{
				listPanel.add(leftAligned(smallGrey("No weapons yet. Add one above, then give it some shouts.")));
				listPanel.add(spacer(6));
			}
		}

		fixedSection("Vengeance", VENGEANCE_CARDS,
			"Your trigger shout replaces \"Taste vengeance!\" for you and your party.");
		fixedSection("Lunar spells", LUNAR_CARDS,
			"Shouts only when the spell actually goes off.");
		fixedSection("Arceuus spells", ARCEUUS_CARDS, "The thrall card covers all nine Resurrect spells.");
		fixedSection("Death", DEATH_CARDS, null);

		revalidate();
		repaint();
	}

	/**
	 * A section of cards that are always there (not added or removed like weapons).
	 */
	private void fixedSection(String title, String[][] cards, String note)
	{
		int total = 0;
		for (String[] c : cards)
		{
			int i = indexOfKey(rules, c[0]);
			total += i == -1 ? 0 : rules.get(i).getPhrases().size();
		}

		boolean collapsed = plugin.isSectionCollapsed(title);
		listPanel.add(spacer(6));
		listPanel.add(sectionHeader(title, collapsed, total == 0 ? "" : shoutCount(total)));
		if (collapsed)
		{
			return;
		}

		for (String[] c : cards)
		{
			int i = indexOfKey(rules, c[0]);
			List<String> phrases = i == -1 ? new ArrayList<>() : rules.get(i).getPhrases();
			listPanel.add(card(c[0], c[1], phrases, false, false));
			listPanel.add(spacer(6));
		}
		if (note != null)
		{
			listPanel.add(leftAligned(smallGrey(note)));
			listPanel.add(spacer(6));
		}
	}

	/**
	 * One card: a title, its shouts, and a box to add more.
	 *
	 * @param key       the entry's name in the list (weapon text, or a [Vengeance] key)
	 * @param removable weapons can be removed as a whole; the Vengeance cards always stay
	 */
	private JPanel card(String key, String titleText, List<String> phrases, boolean active, boolean removable)
	{
		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 3, 0, 0, active ? ACTIVE_COLOR : ColorScheme.DARKER_GRAY_COLOR),
			new EmptyBorder(6, 6, 6, 6)));
		card.setAlignmentX(LEFT_ALIGNMENT);

		JPanel header = new JPanel(new BorderLayout(4, 0));
		header.setOpaque(false);
		JLabel name = new JLabel(html(titleText));
		name.setFont(FontManager.getRunescapeBoldFont());
		name.setForeground(active ? ACTIVE_COLOR : Color.WHITE);
		header.add(name, BorderLayout.CENTER);
		if (removable)
		{
			header.add(iconButton("Remove this weapon", () ->
			{
				int answer = JOptionPane.showConfirmDialog(this,
					"Remove " + titleText + " and all its shouts?", "Battle Shouts", JOptionPane.YES_NO_OPTION);
				if (answer == JOptionPane.YES_OPTION)
				{
					changePhrases(key, list -> new ArrayList<>());
				}
			}), BorderLayout.EAST);
		}
		header.setAlignmentX(LEFT_ALIGNMENT);
		card.add(header);
		card.add(spacer(4));

		if (phrases.isEmpty())
		{
			card.add(leftAligned(smallGrey("No shouts yet.")));
		}

		for (int p = 0; p < phrases.size(); p++)
		{
			final int phraseIndex = p;
			String phrase = phrases.get(p);

			JPanel row = new JPanel(new BorderLayout(4, 0));
			row.setOpaque(false);
			row.setBorder(new EmptyBorder(2, 0, 2, 0));

			ShoutStyle style = ShoutStyle.parse(phrase);
			JLabel text = new JLabel(styledHtml(style, effectLabel(style)));
			text.setFont(FontManager.getRunescapeSmallFont());
			text.setToolTipText("Click to preview above your head");
			text.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			text.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					plugin.preview(phrase);
				}
			});
			row.add(text, BorderLayout.CENTER);
			row.add(iconButton("Remove this shout", () -> changePhrases(key, list ->
			{
				list.remove(phraseIndex);
				if (list.isEmpty() && removable)
				{
					// A weapon needs at least one shout; ask before dropping the weapon too
					int answer = JOptionPane.showConfirmDialog(this,
						"That was the last shout. Remove " + titleText + " too?", "Battle Shouts",
						JOptionPane.YES_NO_OPTION);
					if (answer != JOptionPane.YES_OPTION)
					{
						return null;
					}
				}
				return list;
			})), BorderLayout.EAST);
			row.setAlignmentX(LEFT_ALIGNMENT);
			card.add(row);
		}

		card.add(spacer(4));

		JTextField phraseField = new JTextField();
		Runnable addPhrase = () ->
		{
			String phrase = ShoutRule.cleanPhrase(phraseField.getText());
			if (!phrase.isEmpty())
			{
				changePhrases(key, list ->
				{
					list.add(phrase);
					return list;
				});
			}
		};
		phraseField.addActionListener(e -> addPhrase.run());
		phraseField.setToolTipText("Type a shout and press Enter");
		card.add(inputRow(phraseField, "+", addPhrase));

		return card;
	}

	private void addWeaponFromField()
	{
		String weapon = ShoutRule.cleanWeapon(weaponField.getText());
		if (!weapon.isEmpty())
		{
			addWeapon(weapon);
			weaponField.setText("");
		}
	}

	private void addWeapon(String weapon)
	{
		if (weapon.startsWith("["))
		{
			JOptionPane.showMessageDialog(this, "Weapon names can't start with [", "Battle Shouts",
				JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		if (indexOfKey(rules, weapon) != -1)
		{
			JOptionPane.showMessageDialog(this, weapon + " is already in the list.", "Battle Shouts",
				JOptionPane.INFORMATION_MESSAGE);
			return;
		}

		String shout = JOptionPane.showInputDialog(this, "First shout for " + weapon + ":", "Battle Shouts",
			JOptionPane.PLAIN_MESSAGE);
		if (shout == null || ShoutRule.cleanPhrase(shout).isEmpty())
		{
			return; // cancelled; a weapon with no shouts wouldn't do anything
		}

		String phrase = ShoutRule.cleanPhrase(shout);
		changePhrases(weapon, list ->
		{
			list.add(phrase);
			return list;
		});
	}

	/**
	 * Changes the shouts of one entry and saves. Creates the entry if it's new, removes it if it ends up
	 * with no shouts. The change function can return null to cancel.
	 */
	private void changePhrases(String key, UnaryOperator<List<String>> change)
	{
		List<ShoutRule> copy = new ArrayList<>(rules);
		int index = indexOfKey(copy, key);
		List<String> phrases = index == -1 ? new ArrayList<>() : new ArrayList<>(copy.get(index).getPhrases());

		List<String> updated = change.apply(phrases);
		if (updated == null)
		{
			return;
		}

		if (updated.isEmpty())
		{
			if (index != -1)
			{
				copy.remove(index);
			}
		}
		else
		{
			ShoutRule rule = ShoutRule.parse(ShoutRule.toLine(key, updated));
			if (rule == null)
			{
				return;
			}
			if (index != -1)
			{
				copy.set(index, rule);
			}
			else if (rule.isSpecial())
			{
				copy.add(rule);
			}
			else
			{
				// New weapons go above any catch-all "*" line so they still win
				int insertAt = indexOfKey(copy, "*");
				copy.add(insertAt == -1 ? copy.size() : insertAt, rule);
			}
		}
		plugin.saveRules(copy);
	}

	private static int indexOfKey(List<ShoutRule> list, String key)
	{
		for (int i = 0; i < list.size(); i++)
		{
			if (list.get(i).isKey(key.trim()))
			{
				return i;
			}
		}
		return -1;
	}

	private static String displayName(String weapon)
	{
		return weapon.equals("*") ? "Any other weapon (*)" : weapon;
	}

	// ---- small UI helpers ----

	/**
	 * Clickable section header: arrow, title, and how many shouts are inside.
	 */
	private JPanel sectionHeader(String title, boolean collapsed, String summary)
	{
		JPanel header = new JPanel(new BorderLayout(6, 0));
		header.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		header.setBorder(new EmptyBorder(5, 6, 5, 6));
		header.setAlignmentX(LEFT_ALIGNMENT);
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		header.setToolTipText(collapsed ? "Show " + title : "Hide " + title);

		JLabel label = new JLabel(title.toUpperCase());
		label.setIcon(new ArrowIcon(collapsed));
		label.setIconTextGap(6);
		label.setFont(FontManager.getRunescapeBoldFont());
		label.setForeground(Color.WHITE);
		header.add(label, BorderLayout.WEST);

		JLabel count = new JLabel(summary);
		count.setFont(FontManager.getRunescapeSmallFont());
		count.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		header.add(count, BorderLayout.EAST);

		header.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				plugin.setSectionCollapsed(title, !collapsed);
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				header.setBackground(ColorScheme.DARKER_GRAY_HOVER_COLOR);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				header.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			}
		});

		JPanel wrapper = leftAligned(header);
		wrapper.setBorder(new EmptyBorder(0, 0, 6, 0));
		wrapper.setMaximumSize(new Dimension(Integer.MAX_VALUE, header.getPreferredSize().height + 6));
		return wrapper;
	}

	private void setAllCollapsed(boolean collapsed)
	{
		for (String section : ALL_SECTIONS)
		{
			plugin.setSectionCollapsed(section, collapsed);
		}
	}

	private static String shoutCount(int n)
	{
		return n + (n == 1 ? " shout" : " shouts");
	}

	private static JLabel link(String text, Runnable onClick)
	{
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		label.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				onClick.run();
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				label.setForeground(Color.WHITE);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			}
		});
		return label;
	}

	private static JLabel smallGrey(String text)
	{
		JLabel label = new JLabel(html(text));
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return label;
	}

	private static JPanel inputRow(JTextField field, String buttonText, Runnable onClick)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		JButton button = new JButton(buttonText);
		button.setFocusPainted(false);
		button.addActionListener(e -> onClick.run());
		row.add(field, BorderLayout.CENTER);
		row.add(button, BorderLayout.EAST);
		row.setAlignmentX(LEFT_ALIGNMENT);
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, field.getPreferredSize().height + 6));
		return row;
	}

	private static JLabel iconButton(String tooltip, Runnable onClick)
	{
		JLabel label = new JLabel(new CrossIcon());
		label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		label.setToolTipText(tooltip);
		label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		label.setVerticalAlignment(JLabel.TOP);
		label.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				onClick.run();
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				label.setForeground(ColorScheme.PROGRESS_ERROR_COLOR);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			}
		});
		return label;
	}

	private static JPanel leftAligned(java.awt.Component c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(c, BorderLayout.CENTER);
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}

	private static java.awt.Component spacer(int height)
	{
		JPanel p = new JPanel();
		p.setOpaque(false);
		p.setPreferredSize(new Dimension(0, height));
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}

	/** Shout text in its own colour, with the effect names in grey after it. */
	private static String styledHtml(ShoutStyle style, String effects)
	{
		Color c = style.previewColor();
		String hex = String.format("%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
		String body = "<font color='#" + hex + "'>“" + escape(style.text) + "”</font>";
		if (!effects.isEmpty())
		{
			body += " <font color='#a5a5a5'>" + effects + "</font>";
		}
		return "<html><body style='width:" + TEXT_WIDTH + "px'>" + body + "</body></html>";
	}

	private static String effectLabel(ShoutStyle style)
	{
		List<String> parts = new ArrayList<>();
		switch (style.color)
		{
			case FLASH1:
			case FLASH2:
			case FLASH3:
			case GLOW1:
			case GLOW2:
			case GLOW3:
			case RAINBOW:
				parts.add(style.color.name().toLowerCase());
				break;
			default:
				break;
		}
		if (style.motion != ShoutStyle.MotionEffect.NONE)
		{
			parts.add(style.motion.name().toLowerCase());
		}
		return String.join(" · ", parts);
	}

	private static String escape(String text)
	{
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** Wraps user text so long names/shouts wrap instead of being cut off. */
	private static String html(String text)
	{
		return "<html><body style='width:" + TEXT_WIDTH + "px'>" + escape(text) + "</body></html>";
	}

	/** Small triangle: pointing right when folded, down when open. */
	private static final class ArrowIcon implements Icon
	{
		private final boolean collapsed;

		ArrowIcon(boolean collapsed)
		{
			this.collapsed = collapsed;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(ColorScheme.LIGHT_GRAY_COLOR);
			if (collapsed)
			{
				g2.fillPolygon(new int[]{x + 2, x + 8, x + 2}, new int[]{y + 1, y + 5, y + 9}, 3);
			}
			else
			{
				g2.fillPolygon(new int[]{x, x + 10, x + 5}, new int[]{y + 2, y + 2, y + 8}, 3);
			}
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 10;
		}

		@Override
		public int getIconHeight()
		{
			return 10;
		}
	}

	/** Small x for remove buttons; takes the label's colour so it turns red on hover. */
	private static final class CrossIcon implements Icon
	{
		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(c.getForeground());
			g2.setStroke(new java.awt.BasicStroke(1.6f));
			g2.drawLine(x + 1, y + 1, x + 8, y + 8);
			g2.drawLine(x + 8, y + 1, x + 1, y + 8);
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 10;
		}

		@Override
		public int getIconHeight()
		{
			return 10;
		}
	}
}
