package com.vvd.types.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Getter
public enum ResponseCode {

    SUCCESS("0000", "成功"),
    UN_ERROR("0001", "未知失败"),
    ILLEGAL_PARAMETER("0002", "非法参数"),
    INDEX_EXCEPTION("0003", "唯一索引冲突"),
    UPDATE_ZERO("0004", "更新记录为0"),
    HTTP_EXCEPTION("0005", "HTTP回调接口异常"),
    RATE_LIMITER("0006", "接口限流"),


    E0001("E0001", "不存在对应的折扣计算服务"),
    E0002("E0002", "无拼团营销配置"),
    E0003("E0003", "拼团活动不在有效期内"),
    E0004("E0004", "拼团优惠配置非法"),
    E0005("E0005", "拼团试算结果异常"),
    E0006("E0006", "拼团试算查询超时或服务繁忙"),
    E0007("E0007", "拼团活动配置非法"),
    E0008("E0008", "人群标签任务配置非法或任务状态不可执行"),
    E0009("E0009", "活动降级拦截"),
    E0010("E0010", "活动切量拦截"),
    E0011("E0011", "拼团组队失败，记录更新为0"),
    E0012("E0012", "拼团组队完结，锁单量已达成"),
    E0101("E0101", "拼团活动未生效"),
    E0102("E0102", "拼团活动不在有效时间范围内"),
    E0103("E0103", "当前活动参与次数已达上限"),
    E0104("E0104", "不存在的外部交易单号或用户已退单"),
    E0105("E0105", "SC渠道黑名单拦截"),
    E0106("E0106", "订单交易时间不在拼团有效时间范围内"),
    E0107("E0107", "拼团组队失败，缓存库存不足"),

    ;

    private String code;
    private String info;

}