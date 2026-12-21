package com.lineye.lineye_be.product.mapper;

import com.lineye.lineye_be.product.dto.Product;
import com.lineye.lineye_be.product.dto.ProductSearchCondition;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ProductMapper {

    List<Product> search(@Param("cond") ProductSearchCondition cond,
                         @Param("limit") int limit, @Param("offset") int offset);

    long count(@Param("cond") ProductSearchCondition cond);
}