package com.pharmasmart.util;

import java.util.Map;

/**
 * Minimal JSON writer for flat audit payloads (strings, numbers, booleans,
 * null).
 */
public final class Json {
	private Json() {
	}

	public static String of(Map<String, ?> map) {
		if (map == null || map.isEmpty()) {
			return null;
		}
		StringBuilder sb = new StringBuilder("{");
		boolean first = true;
		for (Map.Entry<String, ?> e : map.entrySet()) {
			if (!first) {
				sb.append(',');
			}
			first = false;
			sb.append(quote(e.getKey())).append(':');
			Object v = e.getValue();
			if (v == null) {
				sb.append("null");
			} else if (v instanceof Number || v instanceof Boolean) {
				sb.append(v);
			} else {
				sb.append(quote(String.valueOf(v)));
			}
		}
		return sb.append('}').toString();
	}

	private static String quote(String s) {
		StringBuilder sb = new StringBuilder("\"");
		for (char c : s.toCharArray()) {
			switch (c) {
			case '"' -> sb.append("\\\"");
			case '\\' -> sb.append("\\\\");
			case '\n' -> sb.append("\\n");
			case '\r' -> sb.append("\\r");
			case '\t' -> sb.append("\\t");
			default -> {
				if (c < 0x20) {
					sb.append(String.format("\\u%04x", (int) c));
				} else {
					sb.append(c);
				}
			}
			}
		}
		return sb.append('"').toString();
	}
}
