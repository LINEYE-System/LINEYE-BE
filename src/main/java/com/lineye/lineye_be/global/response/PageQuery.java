package com.lineye.lineye_be.global.response;

public record PageQuery(Integer page, Integer size) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public PageQuery {
        page = (page == null || page < 0) ? 0 : page;
        size = (size == null || size <= 0) ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
    }

    public int offset() {
        return page * size;
    }
}