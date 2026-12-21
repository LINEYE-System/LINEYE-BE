package com.lineye.lineye_be.product.service;

import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.product.dto.ProductResponse;
import com.lineye.lineye_be.product.dto.ProductSearchCondition;
import com.lineye.lineye_be.product.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductMapper productMapper;

    @Transactional(readOnly = true)
    public ListResponse<ProductResponse> search(ProductSearchCondition cond, PageQuery page) {
        List<ProductResponse> items = productMapper.search(cond, page.size(), page.offset()).stream()
                .map(ProductResponse::from)
                .toList();
        return new ListResponse<>(items, productMapper.count(cond));
    }
}
