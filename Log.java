package dev.flay.streamgames.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Log {
	private static final Logger LOG = LoggerFactory.getLogger("FlayStream");
	/** Set -Dflaystream.debug=true to get verbose chat/simulation logs. */
	public static final boolean DEBUG = Boolean.getBoolean("flaystream.debug");

	private Log() {}

	public static void info(String s) { LOG.info(s); }
	public static void warn(String s) { LOG.warn(s); }
	public static void error(String s) { LOG.error(s); }
	public static void error(String s, Throwable t) { LOG.error(s, t); }
	public static void debug(String s) { if (DEBUG) LOG.info("[debug] " + s); }
}
