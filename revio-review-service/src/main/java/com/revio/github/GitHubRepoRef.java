package com.revio.github;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** owner/repo parsed from the many shapes a GitHub URL can take. */
public record GitHubRepoRef(String owner, String repo) {

    private static final Pattern HTTPS = Pattern.compile(
            "^https?://(?:www\\.)?github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?(?:/.*)?$");
    private static final Pattern SSH = Pattern.compile(
            "^git@github\\.com:([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?/?$");

    /** @return the reference, or null if the text is not a github.com repository URL */
    public static GitHubRepoRef parse(String url) {
        if (url == null) {
            return null;
        }
        String u = url.trim();
        Matcher m = HTTPS.matcher(u);
        if (!m.matches()) {
            m = SSH.matcher(u);
            if (!m.matches()) {
                return null;
            }
        }
        return new GitHubRepoRef(m.group(1), m.group(2));
    }

    public String fullName() {
        return owner + "/" + repo;
    }

    public boolean sameAs(String fullName) {
        return fullName != null && fullName.toLowerCase(Locale.ROOT).equals(fullName().toLowerCase(Locale.ROOT));
    }
}
