package com.revio.diff;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Review ordering (feature D). Instead of alphabetical order, produce an order where code a
 * change depends on is read before the code that uses it, and riskier files come first among
 * files that are otherwise free to go in any order.
 *
 * Dependencies are inferred only from the diff text itself (class names for JVM/C# languages,
 * import paths for JS/TS and Python). That is a heuristic and can miss edges the diff does not
 * show, but it never makes ordering worse than risk order, and cycles are broken by risk.
 */
public final class DependencyOrderer {

    public record Item(String path, ParsedDiff.ChangeType changeType, int risk, String text) {}

    private static final Pattern IDENT = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Pattern JS_IMPORT = Pattern.compile(
            "(?:from\\s+|require\\(\\s*|import\\(\\s*|import\\s+)['\"]([^'\"]+)['\"]");
    private static final Pattern PY_IMPORT = Pattern.compile(
            "^\\s*(?:from\\s+([\\w.]+)\\s+import\\s+([\\w., ]+)|import\\s+([\\w., ]+))", Pattern.MULTILINE);

    private DependencyOrderer() {}

    /** @return indexes into items, in review order. */
    public static List<Integer> dependencyOrder(List<Item> items) {
        int n = items.size();
        // module key -> item indexes that define it
        Map<String, List<Integer>> jvmDefs = new HashMap<>();   // ClassName -> files
        Map<String, List<Integer>> pathDefs = new HashMap<>();  // base name (no ext) -> files
        for (int i = 0; i < n; i++) {
            Item it = items.get(i);
            if (it.changeType() == ParsedDiff.ChangeType.DELETED) {
                continue;
            }
            String base = baseName(it.path());
            String ext = ext(it.path());
            if (isJvmLike(ext) && base.length() >= 4 && Character.isUpperCase(base.charAt(0))) {
                jvmDefs.computeIfAbsent(base, k -> new ArrayList<>()).add(i);
            }
            if (isJsLike(ext) || ext.equals("py")) {
                String key = base.equals("index") || base.equals("__init__") ? parentName(it.path()) : base;
                if (key.length() >= 3) {
                    pathDefs.computeIfAbsent(key.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(i);
                }
            }
        }

        // edges: dep -> dependents  (dep must come first)
        List<Set<Integer>> dependents = new ArrayList<>();
        int[] indegree = new int[n];
        for (int i = 0; i < n; i++) {
            dependents.add(new HashSet<>());
        }
        for (int a = 0; a < n; a++) {
            Item it = items.get(a);
            String ext = ext(it.path());
            Set<Integer> deps = new HashSet<>();
            if (isJvmLike(ext)) {
                Set<String> idents = new HashSet<>();
                Matcher m = IDENT.matcher(it.text());
                while (m.find()) {
                    idents.add(m.group());
                }
                for (String id : idents) {
                    List<Integer> defs = jvmDefs.get(id);
                    if (defs != null) {
                        deps.addAll(defs);
                    }
                }
            } else if (isJsLike(ext)) {
                Matcher m = JS_IMPORT.matcher(it.text());
                while (m.find()) {
                    String spec = m.group(1);
                    if (!spec.startsWith(".")) {
                        continue; // package import, not a changed local file
                    }
                    String[] parts = spec.split("/");
                    String last = parts[parts.length - 1];
                    if (last.equals(".") || last.equals("..")) {
                        continue;
                    }
                    last = last.replaceAll("\\.(js|jsx|ts|tsx|mjs|cjs|vue)$", "").toLowerCase(Locale.ROOT);
                    List<Integer> defs = pathDefs.get(last);
                    if (defs != null) {
                        deps.addAll(defs);
                    }
                }
            } else if (ext.equals("py")) {
                Matcher m = PY_IMPORT.matcher(it.text());
                while (m.find()) {
                    String modules = m.group(1) != null ? m.group(1) + "." + m.group(2) : m.group(3);
                    for (String tok : modules.split("[.,\\s]+")) {
                        List<Integer> defs = pathDefs.get(tok.toLowerCase(Locale.ROOT));
                        if (defs != null) {
                            deps.addAll(defs);
                        }
                    }
                }
            }
            for (int d : deps) {
                if (d != a && dependents.get(d).add(a)) {
                    indegree[a]++;
                }
            }
        }

        // Kahn's algorithm; among ready files pick highest risk, then path. Cycles: take best remaining.
        List<Integer> order = new ArrayList<>();
        boolean[] done = new boolean[n];
        for (int placed = 0; placed < n; placed++) {
            int best = -1;
            for (int i = 0; i < n; i++) {
                if (done[i]) {
                    continue;
                }
                if (indegree[i] == 0 && (best < 0 || better(items, i, best))) {
                    best = i;
                }
            }
            if (best < 0) { // cycle
                for (int i = 0; i < n; i++) {
                    if (!done[i] && (best < 0 || better(items, i, best))) {
                        best = i;
                    }
                }
            }
            done[best] = true;
            order.add(best);
            for (int d : dependents.get(best)) {
                if (!done[d] && indegree[d] > 0) {
                    indegree[d]--;
                }
            }
        }
        return order;
    }

    public static List<Integer> riskOrder(List<Item> items) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            idx.add(i);
        }
        idx.sort((x, y) -> better(items, x, y) ? -1 : (better(items, y, x) ? 1 : 0));
        return idx;
    }

    public static List<Integer> alphabeticalOrder(List<Item> items) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            idx.add(i);
        }
        idx.sort((x, y) -> items.get(x).path().compareTo(items.get(y).path()));
        return idx;
    }

    private static boolean better(List<Item> items, int a, int b) {
        Item x = items.get(a);
        Item y = items.get(b);
        if (x.risk() != y.risk()) {
            return x.risk() > y.risk();
        }
        return x.path().compareTo(y.path()) < 0;
    }

    private static String baseName(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String parentName(String path) {
        int slash = path.lastIndexOf('/');
        if (slash <= 0) {
            return "";
        }
        String parent = path.substring(0, slash);
        return parent.substring(parent.lastIndexOf('/') + 1);
    }

    private static String ext(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean isJvmLike(String ext) {
        return ext.equals("java") || ext.equals("kt") || ext.equals("scala") || ext.equals("groovy")
                || ext.equals("cs");
    }

    private static boolean isJsLike(String ext) {
        return ext.equals("js") || ext.equals("jsx") || ext.equals("ts") || ext.equals("tsx")
                || ext.equals("mjs") || ext.equals("cjs") || ext.equals("vue");
    }
}
