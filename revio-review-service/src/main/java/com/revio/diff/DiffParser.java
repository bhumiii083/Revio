package com.revio.diff;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses unified diffs: `git diff`, GitHub compare/PR diffs, and plain `diff -u` output.
 * Hunk boundaries come from the line counts in the @@ header, so a content line that happens to
 * look like "diff --git" or "@@" cannot corrupt parsing.
 */
public final class DiffParser {

    private static final Pattern HUNK = Pattern.compile("^@@ -(\\d+)(?:,(\\d+))? \\+(\\d+)(?:,(\\d+))? @@(.*)$");

    private final int maxFiles;
    private final int maxHunks;

    public DiffParser(int maxFiles, int maxHunks) {
        this.maxFiles = maxFiles;
        this.maxHunks = maxHunks;
    }

    public ParsedDiff parse(String diffText) {
        ParsedDiff result = new ParsedDiff();
        if (diffText == null || diffText.isBlank()) {
            return result;
        }
        String[] lines = diffText.replace("\r\n", "\n").split("\n", -1);
        ParsedDiff.File cur = null;
        boolean curFromGitHeader = false;
        int hunkCount = 0;
        int i = 0;
        while (i < lines.length) {
            String line = lines[i];

            if (line.startsWith("diff --git ")) {
                cur = newFile(result);
                curFromGitHeader = true;
                applyGitHeaderPaths(cur, line);
                i++;
                continue;
            }
            if (cur != null && curFromGitHeader && cur.hunks.isEmpty()) {
                if (line.startsWith("new file mode")) {
                    cur.changeType = ParsedDiff.ChangeType.ADDED;
                    i++;
                    continue;
                }
                if (line.startsWith("deleted file mode")) {
                    cur.changeType = ParsedDiff.ChangeType.DELETED;
                    i++;
                    continue;
                }
                if (line.startsWith("rename from ")) {
                    cur.oldPath = unquote(line.substring("rename from ".length()));
                    cur.changeType = ParsedDiff.ChangeType.RENAMED;
                    i++;
                    continue;
                }
                if (line.startsWith("rename to ")) {
                    cur.path = unquote(line.substring("rename to ".length()));
                    cur.changeType = ParsedDiff.ChangeType.RENAMED;
                    i++;
                    continue;
                }
                if (line.startsWith("Binary files ") || line.startsWith("GIT binary patch")) {
                    cur.binary = true;
                    i++;
                    continue;
                }
            }
            if (line.startsWith("--- ") && i + 1 < lines.length && lines[i + 1].startsWith("+++ ")) {
                String oldP = stripPrefix(line.substring(4), "a/");
                String newP = stripPrefix(lines[i + 1].substring(4), "b/");
                if (cur == null || !curFromGitHeader || !cur.hunks.isEmpty()) {
                    // plain `diff -u` style: a new file starts here
                    cur = newFile(result);
                    curFromGitHeader = false;
                }
                if ("/dev/null".equals(oldP)) {
                    cur.changeType = ParsedDiff.ChangeType.ADDED;
                    cur.path = newP;
                } else if ("/dev/null".equals(newP)) {
                    cur.changeType = ParsedDiff.ChangeType.DELETED;
                    cur.path = oldP;
                } else {
                    cur.path = newP;
                    if (cur.oldPath == null && !oldP.equals(newP)) {
                        cur.oldPath = oldP;
                    }
                }
                i += 2;
                continue;
            }
            Matcher m = HUNK.matcher(line);
            if (cur != null && m.matches()) {
                hunkCount++;
                if (hunkCount > maxHunks) {
                    throw new DiffTooLargeException("Diff has more than " + maxHunks + " hunks");
                }
                ParsedDiff.Hunk h = new ParsedDiff.Hunk();
                h.header = line;
                h.oldStart = Integer.parseInt(m.group(1));
                h.oldLines = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
                h.newStart = Integer.parseInt(m.group(3));
                h.newLines = m.group(4) == null ? 1 : Integer.parseInt(m.group(4));
                int remOld = h.oldLines;
                int remNew = h.newLines;
                StringBuilder body = new StringBuilder();
                i++;
                while (i < lines.length && (remOld > 0 || remNew > 0)) {
                    String l = lines[i];
                    if (l.startsWith("\\")) {
                        body.append(l).append('\n');
                        i++;
                        continue;
                    }
                    char c = l.isEmpty() ? ' ' : l.charAt(0);
                    if (c == '+') {
                        remNew--;
                        h.additions++;
                    } else if (c == '-') {
                        remOld--;
                        h.deletions++;
                    } else if (c == ' ') {
                        remOld--;
                        remNew--;
                    } else {
                        break; // malformed / unexpected line: stop this hunk defensively
                    }
                    body.append(l).append('\n');
                    i++;
                }
                // a trailing "\ No newline at end of file" belongs to this hunk
                while (i < lines.length && lines[i].startsWith("\\")) {
                    body.append(lines[i]).append('\n');
                    i++;
                }
                h.changedLines = h.additions + h.deletions;
                h.content = body.length() > 0 ? body.substring(0, body.length() - 1) : "";
                cur.additions += h.additions;
                cur.deletions += h.deletions;
                cur.hunks.add(h);
                continue;
            }
            i++;
        }
        // drop entries that never got a usable path
        result.files.removeIf(f -> f.path == null || f.path.isBlank());
        return result;
    }

    private ParsedDiff.File newFile(ParsedDiff result) {
        if (result.files.size() >= maxFiles) {
            throw new DiffTooLargeException("Diff touches more than " + maxFiles + " files");
        }
        ParsedDiff.File f = new ParsedDiff.File();
        result.files.add(f);
        return f;
    }

    private static void applyGitHeaderPaths(ParsedDiff.File f, String line) {
        String rest = line.substring("diff --git ".length());
        if (rest.startsWith("a/")) {
            String body = rest.substring(2);
            int from = 0;
            int idx;
            // non-rename headers look like "X b/X"; find the split where both halves are equal
            while ((idx = body.indexOf(" b/", from)) >= 0) {
                String left = body.substring(0, idx);
                String right = body.substring(idx + 3);
                if (left.equals(right)) {
                    f.path = unquote(right);
                    return;
                }
                from = idx + 1;
            }
            int first = body.indexOf(" b/");
            if (first >= 0) {
                f.oldPath = unquote(body.substring(0, first));
                f.path = unquote(body.substring(first + 3));
            }
        }
    }

    private static String stripPrefix(String p, String prefix) {
        String s = unquote(p);
        int tab = s.indexOf('\t'); // `diff -u` appends a timestamp after a tab
        if (tab >= 0) {
            s = s.substring(0, tab);
        }
        return s.startsWith(prefix) ? s.substring(prefix.length()) : s;
    }

    private static String unquote(String s) {
        String t = s.trim();
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) {
            t = t.substring(1, t.length() - 1);
        }
        return t;
    }
}
