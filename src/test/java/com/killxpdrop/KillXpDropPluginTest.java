package com.killxpdrop;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class KillXpDropPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(KillXpDropPlugin.class);
		RuneLite.main(args);
	}
}
