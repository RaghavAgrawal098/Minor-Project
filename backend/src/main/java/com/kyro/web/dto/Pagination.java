package com.kyro.web.dto;

import lombok.Getter;
import org.springframework.data.domain.Page;

import java.util.List;

@Getter
public class Pagination<T> {

    private final List<T> items;
    private final int page;
    private final int pages;
    private final long total;

    public Pagination(Page<T> springPage) {
        this.items = springPage.getContent();
        this.page = springPage.getNumber() + 1;
        this.pages = springPage.getTotalPages();
        this.total = springPage.getTotalElements();
    }

    public boolean isHasPrev() {
        return page > 1;
    }

    public boolean isHas_prev() {
        return page > 1;
    }

    public int getPrevNum() {
        return page - 1;
    }

    public int getPrev_num() {
        return page - 1;
    }

    public boolean isHasNext() {
        return page < pages;
    }

    public boolean isHas_next() {
        return page < pages;
    }

    public int getNextNum() {
        return page + 1;
    }

    public int getNext_num() {
        return page + 1;
    }
}
