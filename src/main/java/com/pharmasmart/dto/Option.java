package com.pharmasmart.dto;

/** Value/label pair for select inputs. Templates call option.value() and option.label(). */
public record Option(Object value, String label) { }
