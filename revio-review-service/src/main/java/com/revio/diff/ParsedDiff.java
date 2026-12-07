package com.revio.diff;

import java.util.ArrayList;
import java.util.List;

/** Result of parsing a unified diff. Plain data, no framework dependencies. */
public final class ParsedDiff {

    public enum ChangeType { ADDED, MODIFIED, DELETED, RENAMED }

    public static final class Hunk {
        public String header;       // "@@ -1,3 +1,4 @@ optional context"
        public int oldStart;
        public int oldLines;
        public int newStart;
        public int newLines;
        public String content;      // the hunk body lines (without the header), joined by \n
        public int changedLines;    // number of '+' and '-' lines
        public int additions;
        public int deletions;
    }

    public static final class File {
        public String path;         // new path (old path for deleted files)
        public String oldPath;      // set for renames
        public ChangeType changeType = ChangeType.MODIFIED;
        public boolean binary;
        public int additions;
        public int deletions;
        public final List<Hunk> hunks = new ArrayList<>();
    }

    public final List<File> files = new ArrayList<>();

    public int totalHunks() {
        int n = 0;
        for (File f : files) {
            n += f.hunks.size();
        }
        return n;
    }
}
