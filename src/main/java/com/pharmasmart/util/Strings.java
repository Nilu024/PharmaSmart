package com.pharmasmart.util;

public final class Strings {
	private Strings() {
	}

	public static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
