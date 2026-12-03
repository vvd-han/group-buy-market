package com.vvd.api;

import com.vvd.api.dto.LockMarketPayOrderRequestDTO;
import com.vvd.api.dto.LockMarketPayOrderResponseDTO;
import com.vvd.api.dto.RefundMarketPayOrderRequestDTO;
import com.vvd.api.dto.RefundMarketPayOrderResponseDTO;
import com.vvd.api.dto.SettlementMarketPayOrderRequestDTO;
import com.vvd.api.dto.SettlementMarketPayOrderResponseDTO;
import com.vvd.api.response.Response;

/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/26 22:08
 */
public interface IMarketTradeService {

    Response<LockMarketPayOrderResponseDTO> lockMarketPayOrder(
        LockMarketPayOrderRequestDTO lockMarketPayOrderRequestDTO);

    /**
     * 营销交易结算（上游支付成功后回调此接口推进拼团成团进度）
     *
     * @param requestDTO 结算请求参数
     * @return 结算响应结果
     */
    Response<SettlementMarketPayOrderResponseDTO> settlementMarketPayOrder(
        SettlementMarketPayOrderRequestDTO requestDTO);

    /**
     * 营销拼团退单（支持未支付未成团、已支付未成团、已支付已成团三类场景及幂等防重）
     *
     * @param requestDTO 退单请求参数
     * @return 退单响应结果
     */
    Response<RefundMarketPayOrderResponseDTO> refundMarketPayOrder(RefundMarketPayOrderRequestDTO requestDTO);

}