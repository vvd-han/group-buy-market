package com.vvd.infrastructure.dao.po;

import java.math.BigDecimal;
import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 用户拼单明细
 * @create
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GroupBuyOrderList {

    /**
     * 自增ID
     */
    private Long id;
    /**
     * 用户ID
     */
    private String userId;
    /**
     * 拼单组队ID
     */
    private String teamId;
    /**
     * 订单ID
     */
    private String orderId;
    /**
     * 活动ID
     */
    private Long activityId;
    /**
     * 活动开始时间
     */
    private Date startTime;
    /**
     * 活动结束时间
     */
    private Date endTime;
    /**
     * 商品ID
     */
    private String goodsId;
    /**
     * 渠道
     */
    private String source;
    /**
     * 来源
     */
    private String channel;
    /**
     * 原始价格
     */
    private BigDecimal originalPrice;
    /**
     * 折扣金额
     */
    private BigDecimal deductionPrice;
    /**
     * 状态；0初始锁定、1消费完成
     */
    private Integer status;
    /**
     * 外部交易单号-确保外部调用唯一幂等
     */
    private String outTradeNo;
    /**
     * 实际支付金额
     */
    private BigDecimal payPrice;
    /**
     * 外部交易支付时间
     */
    private Date outTradeTime;
    /**
     * 业务唯一ID（activityId_userId_参与次数，用于数据库唯一索引防并发超限下单）
     */
    private String bizId;

    /**
     * 创建时间
     */
    private Date createTime;
    /**
     * 更新时间
     */
    private Date updateTime;
    /**
     * 查询条数上限（非数据库表字段，仅用于分页/列表查询传参）
     */
    private Integer count;

}
