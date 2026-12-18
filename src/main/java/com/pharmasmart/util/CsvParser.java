package com.pharmasmart.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Small RFC-4180 style CSV reader (quoted fields, doubled quotes, embedded
 * commas and newlines).
 */
public final class CsvParser {
	private CsvParser() {
	}

	public static List<String[]> parse(String text) {
		List<String[]> rows = new ArrayList<>();
		List<String> cur = new ArrayList<>();
		StringBuilder f = new StringBuilder();
		boolean quoted = false;
		String t = text.startsWith("\uFEFF") ? text.substring(1) : text;
		for (int i = 0; i < t.length(); i++) {
			char c = t.charAt(i);
			if (quoted) {
				if (c == '"') {
					if (i + 1 < t.length() && t.charAt(i + 1) == '"') {
						f.append('"');
						i++;
					} else {
						quoted = false;
					}
				} else {
					f.append(c);
				}
			} else if (c == '"') {
				quoted = true;
			} else if (c == ',') {
				cur.add(f.toString().trim());
				f.setLength(0);
			} else if (c == '\n' || c == '\r') {
				if (c == '\r' && i + 1 < t.length() && t.charAt(i + 1) == '\n') {
					i++;
				}
				cur.add(f.toString().trim());
				f.setLength(0);
				if (!(cur.size() == 1 && cur.get(0).isEmpty())) {
					rows.add(cur.toArray(new String[0]));
				}
				cur = new ArrayList<>();
			} else {
				f.append(c);
			}
		}
		if (f.length() > 0 || !cur.isEmpty()) {
			cur.add(f.toString().trim());
			if (!(cur.size() == 1 && cur.get(0).isEmpty())) {
				rows.add(cur.toArray(new String[0]));
			}
		}
		return rows;
	}
}
