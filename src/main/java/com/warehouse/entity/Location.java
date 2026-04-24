package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Location {
    private Long id;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private String locationCode;
    private String locationName;
    private String locationType;
    private String areaCode;
    private String aisleCode;
    private String shelfCode;
    private String binCode;
    private Integer allowMixedProduct;
    private Integer sortNo;
    private String remark;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    private Long productId;
    private String productName;
    private String skuCode;
    private Integer stockNum;
    private Integer lockedNum;
    private Integer availableNum;
    private Integer inboundTotal;
    private Integer outboundTotal;
    private LocalDateTime lastFlowTime;
    private String occupancyStatus;
}
