package com.nfeinsights.importing;

final class Sizes {

    private Sizes() {}

    static String describe(long bytes) {
        long mb = 1024 * 1024;
        return bytes >= mb && bytes % mb == 0 ? (bytes / mb) + " MB" : (bytes / 1024) + " KB";
    }
}
