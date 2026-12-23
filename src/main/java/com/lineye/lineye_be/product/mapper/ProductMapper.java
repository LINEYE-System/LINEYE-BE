package com.lineye.lineye_be.product.mapper;

import com.lineye.lineye_be.product.dto.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Mapper
public interface ProductMapper {

    List<Product> search(@Param("cond") ProductSearchCondition cond,
                         @Param("limit") int limit, @Param("offset") int offset);

    long count(@Param("cond") ProductSearchCondition cond);

    Optional<Product> findById(String id);

    List<RelatedProduct> findRelated(@Param("incidentId") Long incidentId, @Param("machineId") String machineId,
                                     @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to,
                                     @Param("limit") int limit, @Param("offset") int offset);

    long countRelated(@Param("incidentId") Long incidentId, @Param("machineId") String machineId,
                      @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    List<Product> findLinkable(@Param("machineId") String machineId, @Param("ids") List<String> ids);

    void linkToIncident(@Param("incidentId") Long incidentId, @Param("productId") String productId,
                        @Param("reason") String reason, @Param("linkedBy") Long linkedBy);

    int holdForLink(@Param("id") String id, @Param("fromStatus") ProductStatus fromStatus);

    ProductStatus lockStatus(@Param("id") String id);

    Optional<Long> findOpenIncidentForProduct(@Param("productId") String productId,
                                              @Param("machineId") String machineId);

    int markReady(@Param("id") String id);

    List<ProductRun> findRuns(String productId);

    List<ProductAlert> findAlerts(String productId);

    List<Inspection> findInspections(String productId);

    List<QualityEvent> findQualityEvents(String productId);

    int hold(@Param("id") String id, @Param("version") int version);


    int inspect(@Param("id") String id, @Param("version") int version);

    void insertInspection(Inspection inspection);

    Inspection findInspection(Long id);

    String findLatestInspectionResult(String productId);

    int dispose(@Param("id") String id, @Param("version") int version,
                @Param("fromStatus") ProductStatus fromStatus, @Param("toStatus") ProductStatus toStatus);

    void insertEvent(@Param("productId") String productId, @Param("actorId") Long actorId,
                     @Param("incidentId") Long incidentId, @Param("inspectionId") Long inspectionId,
                     @Param("type") QualityEventType type, @Param("fromStatus") ProductStatus fromStatus,
                     @Param("toStatus") ProductStatus toStatus, @Param("reason") String reason);
}
