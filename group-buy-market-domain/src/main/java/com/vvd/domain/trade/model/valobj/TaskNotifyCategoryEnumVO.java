package com.vvd.domain.trade.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 回调通知任务业务分类枚举
 * @create 2026/12/02 12:56
 */
@Getter
@AllArgsConstructor
@NoArgsConstructor
public enum TaskNotifyCategoryEnumVO {

    TRADE_SETTLEMENT("trade_settlement", "交易结算"),
    TRADE_UNPAID2REFUND("trade_unpaid2refund", "交易退单-未支付&未成团"),
    TRADE_PAID2REFUND("trade_paid2refund", "交易退单-已支付&未成团"),
    TRADE_PAID_TEAM2REFUND("trade_paid_team2refund", "交易退单-已支付&已成团"),
    ;

    /**
     * 任务分类编码（落库 notify_task.notify_category）
     */
    private String code;

    /**
     * 任务分类中文说明
     */
    private String info;

    /**
     * 根据分类编码获取枚举值
     *
     * @param code 分类编码
     * @return 任务分类枚举
     */
    public static TaskNotifyCategoryEnumVO getByCode(String code) {
        for (TaskNotifyCategoryEnumVO enumVO : values()) {
            if (enumVO.getCode().equals(code)) {
                return enumVO;
            }
        }
        throw new RuntimeException("任务通知类型枚举值不存在: " + code);
    }

}
