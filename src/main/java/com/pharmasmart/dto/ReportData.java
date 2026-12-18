package com.pharmasmart.dto;

import java.util.List;

/** A tabular report ready to render as HTML, Excel or PDF. */
public record ReportData(String title, String subtitle, List<String> headers, List<List<String>> rows, List<String> footer) { }
