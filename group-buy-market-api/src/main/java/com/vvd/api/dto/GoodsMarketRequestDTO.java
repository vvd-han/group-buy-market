package com.vvd.api.dto;

import lombok.Data;

/**
 * @author hanjiazhi
 * @description 商品拼团营销首页查询请求对象
 * @create 2026/12/01 14:20
 */
@Data
public class GoodsMarketRequestDTO {

    /**
     * 用户ID
     */
    private String userId;
    /**
     * 渠道
     */
    private String source;
    /**
     * 来源
     */
    private String channel;
    /**
     * 商品ID
     */
    private String goodsId;

}
