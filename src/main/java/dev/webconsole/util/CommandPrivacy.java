package dev.webconsole.util;

import java.util.regex.Pattern;

/** Redaction for storage and display only. Never change the command sent to Bukkit. */
public final class CommandPrivacy {
    private static final String BWC = "(?:betterwebconsole|bwc|webconsole|bwconsole|betterconsole)"
            + "\\s+(?:adduser|useradd|createuser|setpassword|passwd|password)";
    private static final String AUTH = "(?:login|l|register|reg|changepassword|changepass|unregister)";
    private static final String NAMESPACE = "(?:[\\w.-]+:)?";
    private static final Pattern COMMAND = Pattern.compile(
            "(?i)(?:^|&&|->|\\brun)\\s*/?" + NAMESPACE + "(?:" + BWC + "|" + AUTH + ")\\s+");
    private static final Pattern LOG = Pattern.compile(
            "(?i)(?:^|\\s)(?:/?" + NAMESPACE + BWC + "|/" + NAMESPACE + AUTH + ")\\s+");

    private CommandPrivacy() {}

    public static String redactCommand(String value) {
        return redact(value, COMMAND);
    }

    public static String redactLog(String line) {
        // Avoid scanning ordinary output with a regex unless it could contain a command.
        if (line.indexOf('/') < 0 && line.indexOf('b') < 0 && line.indexOf('B') < 0
                && line.indexOf('w') < 0 && line.indexOf('W') < 0) return line;
        return redact(line, LOG);
    }

    private static String redact(String value, Pattern pattern) {
        var match = pattern.matcher(value);
        return match.find() ? value.substring(0, match.end()) + "[redacted]" : value;
    }
}
