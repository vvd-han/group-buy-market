package com.vvd.api;

import com.vvd.api.dto.GoodsMarketRequestDTO;
import com.vvd.api.dto.GoodsMarketResponseDTO;
import com.vvd.api.response.Response;

/**
 * @author hanjiazhi
 * @description 拼团营销首页查询接口契约
 * @create 2026/12/01 14:20
 */
public interface IMarketIndexService {

    /**
     * 查询商品拼团营销配置（聚合试算价格、进行中队伍列表与拼团统计数据）
     *
     * @param goodsMarketRequestDTO 首页查询入参
     * @return 聚合响应结果
     */
    Response<GoodsMarketResponseDTO> queryGroupBuyMarketConfig(GoodsMarketRequestDTO goodsMarketRequestDTO);

}
