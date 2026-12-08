package cybershield;

record HistoryReportOptions(String title, boolean settings, boolean resultRows) {
    static final String DEFAULT_TITLE = "CyberShield run report";
    static final HistoryReportOptions DEFAULT = new HistoryReportOptions(DEFAULT_TITLE, true, true);

    HistoryReportOptions {
        title = title.strip();
        if (title.isEmpty() || title.length() > 120 || title.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Enter a report title of 1 to 120 printable characters.");
        }
    }
}
