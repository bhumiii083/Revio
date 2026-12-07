package com.revio.diff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DiffParserTest {

    static final String GIT_DIFF = String.join("\n",
            "diff --git a/src/Auth.java b/src/Auth.java",
            "index 111..222 100644",
            "--- a/src/Auth.java",
            "+++ b/src/Auth.java",
            "@@ -1,4 +1,5 @@ class Auth",
            " line1",
            "-old",
            "+new",
            "+another",
            " line3",
            " line4",
            "@@ -20,2 +21,2 @@",
            " ctx",
            "-x",
            "+y",
            "diff --git a/README.md b/README.md",
            "new file mode 100644",
            "--- /dev/null",
            "+++ b/README.md",
            "@@ -0,0 +1,2 @@",
            "+# Title",
            "+text",
            "diff --git a/old/Name.java b/new/Name.java",
            "similarity index 100%",
            "rename from old/Name.java",
            "rename to new/Name.java",
            "diff --git a/img.png b/img.png",
            "Binary files a/img.png and b/img.png differ",
            "diff --git a/Gone.java b/Gone.java",
            "deleted file mode 100644",
            "--- a/Gone.java",
            "+++ /dev/null",
            "@@ -1,2 +0,0 @@",
            "-a",
            "-b",
            "");

    @Test
    void parsesFilesHunksAndCounts() {
        ParsedDiff d = new DiffParser(100, 1000).parse(GIT_DIFF);
        assertEquals(5, d.files.size());

        ParsedDiff.File auth = d.files.get(0);
        assertEquals("src/Auth.java", auth.path);
        assertEquals(ParsedDiff.ChangeType.MODIFIED, auth.changeType);
        assertEquals(2, auth.hunks.size());
        assertEquals(2, auth.hunks.get(0).additions);
        assertEquals(1, auth.hunks.get(0).deletions);
        assertEquals(3, auth.hunks.get(0).changedLines);
        assertEquals(3, auth.additions);
        assertEquals(2, auth.deletions);

        ParsedDiff.File readme = d.files.get(1);
        assertEquals(ParsedDiff.ChangeType.ADDED, readme.changeType);
        assertEquals(2, readme.additions);

        ParsedDiff.File renamed = d.files.get(2);
        assertEquals(ParsedDiff.ChangeType.RENAMED, renamed.changeType);
        assertEquals("new/Name.java", renamed.path);
        assertEquals("old/Name.java", renamed.oldPath);
        assertTrue(renamed.hunks.isEmpty());

        ParsedDiff.File bin = d.files.get(3);
        assertTrue(bin.binary);

        ParsedDiff.File gone = d.files.get(4);
        assertEquals(ParsedDiff.ChangeType.DELETED, gone.changeType);
        assertEquals("Gone.java", gone.path);
        assertEquals(2, gone.deletions);
        assertEquals(4, d.totalHunks());
    }

    @Test
    void contentLinesThatLookLikeHeadersDoNotBreakParsing() {
        String diff = String.join("\n",
                "diff --git a/a.txt b/a.txt",
                "--- a/a.txt",
                "+++ b/a.txt",
                "@@ -1,2 +1,2 @@",
                "-diff --git a/fake b/fake",
                "+@@ -9,9 +9,9 @@ not a header",
                " same",
                "");
        ParsedDiff d = new DiffParser(10, 10).parse(diff);
        assertEquals(1, d.files.size());
        assertEquals(1, d.files.get(0).hunks.size());
        assertEquals(2, d.files.get(0).hunks.get(0).changedLines);
    }

    @Test
    void parsesPlainDiffUStyle() {
        String diff = String.join("\n",
                "--- a/foo.py\t2024-01-01",
                "+++ b/foo.py\t2024-01-02",
                "@@ -1 +1 @@",
                "-print(1)",
                "+print(2)",
                "");
        ParsedDiff d = new DiffParser(10, 10).parse(diff);
        assertEquals(1, d.files.size());
        assertEquals("foo.py", d.files.get(0).path);
        assertEquals(1, d.files.get(0).hunks.size());
    }

    @Test
    void trailingFormatPatchSignatureIsNotCountedAsDeletion() {
        String diff = String.join("\n",
                "diff --git a/a b/a",
                "--- a/a",
                "+++ b/a",
                "@@ -1 +1 @@",
                "-x",
                "+y",
                "-- ",
                "2.39.0",
                "");
        ParsedDiff d = new DiffParser(10, 10).parse(diff);
        assertEquals(2, d.files.get(0).hunks.get(0).changedLines);
    }

    @Test
    void enforcesSizeLimits() {
        assertThrows(DiffTooLargeException.class, () -> new DiffParser(2, 1000).parse(GIT_DIFF));
        assertThrows(DiffTooLargeException.class, () -> new DiffParser(100, 2).parse(GIT_DIFF));
    }

    @Test
    void emptyInputGivesEmptyResult() {
        assertFalse(new DiffParser(1, 1).parse("   ").files.size() > 0);
    }
}
