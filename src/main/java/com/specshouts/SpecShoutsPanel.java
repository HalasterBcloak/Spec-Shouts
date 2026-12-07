package com.specshouts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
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
 * Side panel for adding weapons and their shouts. It edits the same list as the
 * "Weapon shouts" box in the plugin settings, so changes in either place show in both.
 */
class SpecShoutsPanel extends PluginPanel
{
	private static final Color ACTIVE_COLOR = ColorScheme.BRAND_ORANGE;
	private static final int TEXT_WIDTH = 150;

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

		JLabel title = new JLabel("Spec Shouts");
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

		JLabel addLabel = new JLabel(html("Add a weapon by name or item ID. End a name with * to match all its variants."));
		addLabel.setFont(FontManager.getRunescapeSmallFont());
		addLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		top.add(leftAligned(addLabel));
		top.add(spacer(2));

		weaponField.addActionListener(e -> addWeaponFromField());
		top.add(inputRow(weaponField, "Add", this::addWeaponFromField));
		top.add(spacer(6));

		JLabel hint = new JLabel(html("Click a shout to preview it above your head."));
		hint.setFont(FontManager.getRunescapeSmallFont());
		hint.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		top.add(leftAligned(hint));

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

		addEquippedButton.setEnabled(equippedName != null && indexOfWeapon(equippedName) == -1);

		listPanel.removeAll();
		if (rules.isEmpty())
		{
			JLabel empty = new JLabel(html("No weapons yet. Add one above, then give it some shouts."));
			empty.setFont(FontManager.getRunescapeSmallFont());
			empty.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			listPanel.add(leftAligned(empty));
		}
		for (int i = 0; i < rules.size(); i++)
		{
			listPanel.add(weaponCard(i, rules.get(i) == active));
			listPanel.add(spacer(6));
		}

		revalidate();
		repaint();
	}

	private JPanel weaponCard(int index, boolean active)
	{
		ShoutRule rule = rules.get(index);

		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 3, 0, 0, active ? ACTIVE_COLOR : ColorScheme.DARKER_GRAY_COLOR),
			new EmptyBorder(6, 6, 6, 6)));
		card.setAlignmentX(LEFT_ALIGNMENT);

		// Header: weapon name + delete
		JPanel header = new JPanel(new BorderLayout(4, 0));
		header.setOpaque(false);
		JLabel name = new JLabel(html(rule.getWeapon().equals("*") ? "Any other weapon (*)" : rule.getWeapon()));
		name.setFont(FontManager.getRunescapeBoldFont());
		name.setForeground(active ? ACTIVE_COLOR : Color.WHITE);
		header.add(name, BorderLayout.CENTER);
		header.add(iconButton("✕", "Remove this weapon", () ->
		{
			int answer = JOptionPane.showConfirmDialog(this,
				"Remove " + rule.getWeapon() + " and all its shouts?", "Spec Shouts",
				JOptionPane.YES_NO_OPTION);
			if (answer == JOptionPane.YES_OPTION)
			{
				edit(list -> list.remove(index));
			}
		}), BorderLayout.EAST);
		header.setAlignmentX(LEFT_ALIGNMENT);
		card.add(header);
		card.add(spacer(4));

		// Shouts
		List<String> phrases = rule.getPhrases();
		for (int p = 0; p < phrases.size(); p++)
		{
			final int phraseIndex = p;
			String phrase = phrases.get(p);

			JPanel row = new JPanel(new BorderLayout(4, 0));
			row.setOpaque(false);
			row.setBorder(new EmptyBorder(2, 0, 2, 0));

			JLabel text = new JLabel(html("“" + phrase + "”"));
			text.setFont(FontManager.getRunescapeSmallFont());
			text.setForeground(ColorScheme.TEXT_COLOR);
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
			row.add(iconButton("✕", "Remove this shout", () -> editOrCancel(list ->
			{
				List<String> updated = new ArrayList<>(list.get(index).getPhrases());
				updated.remove(phraseIndex);
				if (updated.isEmpty())
				{
					// A weapon needs at least one shout; ask before dropping the weapon too
					int answer = JOptionPane.showConfirmDialog(this,
						"That was the last shout. Remove " + rule.getWeapon() + " too?", "Spec Shouts",
						JOptionPane.YES_NO_OPTION);
					if (answer != JOptionPane.YES_OPTION)
					{
						return false;
					}
					list.remove(index);
				}
				else
				{
					list.set(index, rebuild(list.get(index).getWeapon(), updated));
				}
				return true;
			})), BorderLayout.EAST);
			row.setAlignmentX(LEFT_ALIGNMENT);
			card.add(row);
		}

		card.add(spacer(4));

		JTextField phraseField = new JTextField();
		Runnable addPhrase = () ->
		{
			String phrase = ShoutRule.cleanPhrase(phraseField.getText());
			if (phrase.isEmpty())
			{
				return;
			}
			edit(list ->
			{
				List<String> updated = new ArrayList<>(list.get(index).getPhrases());
				updated.add(phrase);
				list.set(index, rebuild(list.get(index).getWeapon(), updated));
			});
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
		if (indexOfWeapon(weapon) != -1)
		{
			JOptionPane.showMessageDialog(this, weapon + " is already in the list.", "Spec Shouts",
				JOptionPane.INFORMATION_MESSAGE);
			return;
		}

		String shout = JOptionPane.showInputDialog(this, "First shout for " + weapon + ":", "Spec Shouts",
			JOptionPane.PLAIN_MESSAGE);
		if (shout == null || ShoutRule.cleanPhrase(shout).isEmpty())
		{
			return; // cancelled; a weapon with no shouts wouldn't do anything
		}

		List<String> phrases = new ArrayList<>();
		phrases.add(ShoutRule.cleanPhrase(shout));
		ShoutRule rule = rebuild(weapon, phrases);
		if (rule != null)
		{
			// Specific weapons go above any catch-all "*" line so they still win
			edit(list ->
			{
				int insertAt = list.size();
				while (insertAt > 0 && list.get(insertAt - 1).getWeapon().equals("*"))
				{
					insertAt--;
				}
				list.add(insertAt, rule);
			});
		}
	}

	private int indexOfWeapon(String weapon)
	{
		for (int i = 0; i < rules.size(); i++)
		{
			if (rules.get(i).getWeapon().equalsIgnoreCase(weapon.trim()))
			{
				return i;
			}
		}
		return -1;
	}

	private static ShoutRule rebuild(String weapon, List<String> phrases)
	{
		return ShoutRule.parse(ShoutRule.toLine(weapon, phrases));
	}

	private interface Edit
	{
		/** @return false to cancel */
		boolean apply(List<ShoutRule> list);
	}

	private void edit(Consumer<List<ShoutRule>> change)
	{
		editOrCancel(list ->
		{
			change.accept(list);
			return true;
		});
	}

	private void editOrCancel(Edit change)
	{
		List<ShoutRule> copy = new ArrayList<>(rules);
		if (change.apply(copy))
		{
			plugin.saveRules(copy);
		}
	}

	// ---- small UI helpers ----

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

	private static JLabel iconButton(String symbol, String tooltip, Runnable onClick)
	{
		JLabel label = new JLabel(symbol);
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

	/** Wraps user text so long names/shouts wrap instead of being cut off. */
	private static String html(String text)
	{
		String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		return "<html><body style='width:" + TEXT_WIDTH + "px'>" + escaped + "</body></html>";
	}
}
