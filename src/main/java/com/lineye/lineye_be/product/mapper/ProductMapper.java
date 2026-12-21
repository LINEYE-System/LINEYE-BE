package com.lineye.lineye_be.product.mapper;

import com.lineye.lineye_be.product.dto.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ProductMapper {

    List<Product> search(@Param("cond") ProductSearchCondition cond,
                         @Param("limit") int limit, @Param("offset") int offset);

    long count(@Param("cond") ProductSearchCondition cond);

    Optional<Product> findById(String id);

    List<ProductRun> findRuns(String productId);

    List<ProductAlert> findAlerts(String productId);

    List<Inspection> findInspections(String productId);

    List<QualityEvent> findQualityEvents(String productId);
}