package com.pharmasmart.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

/**
 * Formats money in rupees with Indian digit grouping (12,34,567.89). Exposed to
 * Thymeleaf as the bean "currencyFormatter":
 * {@code ${@currencyFormatter.format(amount)}}.
 */
@Component("currencyFormatter")
public class CurrencyFormatter {

	private static final String SYMBOL = "\u20B9";

	public String format(BigDecimal amount) {
		BigDecimal value = (amount == null ? BigDecimal.ZERO : amount).setScale(2, RoundingMode.HALF_UP);
		boolean negative = value.signum() < 0;
		String plain = value.abs().toPlainString();
		int dot = plain.indexOf('.');
		String integerPart = plain.substring(0, dot);
		String fraction = plain.substring(dot + 1);
		return (negative ? "-" : "") + SYMBOL + group(integerPart) + "." + fraction;
	}

	private static String group(String digits) {
		if (digits.length() <= 3) {
			return digits;
		}
		String lastThree = digits.substring(digits.length() - 3);
		String rest = digits.substring(0, digits.length() - 3);
		StringBuilder out = new StringBuilder();
		int firstGroup = rest.length() % 2;
		if (firstGroup > 0) {
			out.append(rest, 0, firstGroup);
		}
		for (int i = firstGroup; i < rest.length(); i += 2) {
			if (out.length() > 0) {
				out.append(',');
			}
			out.append(rest, i, i + 2);
		}
		return out + "," + lastThree;
	}
}
