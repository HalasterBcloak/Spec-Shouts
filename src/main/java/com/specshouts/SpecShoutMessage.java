package com.specshouts;

import lombok.EqualsAndHashCode;
import lombok.Value;
import net.runelite.client.party.messages.PartyMemberMessage;

/**
 * Sent to party members when you shout (spec, spell, death...), so they can show
 * the same phrase above your head on their client.
 */
@Value
@EqualsAndHashCode(callSuper = true)
public class SpecShoutMessage extends PartyMemberMessage
{
	String text;
	int world;
	int playerIndex;
	/** True for a Vengeance trigger shout, so receivers hide the normal "Taste vengeance!" */
	boolean replacesVengeance;
}
