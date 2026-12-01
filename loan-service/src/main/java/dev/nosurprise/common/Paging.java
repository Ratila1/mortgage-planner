package dev.nosurprise.common;

public final class Paging {

    public static final int MAX_SIZE = 100;

    private Paging() {
    }

    public static int page(int page) {
        return Math.max(page, 0);
    }

    public static int size(int size) {
        return Math.min(Math.max(size, 1), MAX_SIZE);
    }
}
