package com.vvd.types.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 拼团主单组队状态枚举
 * @create 2026/11/29 16:48
 */
@Getter
@AllArgsConstructor
@NoArgsConstructor
public enum GroupBuyOrderEnumVO {

    PROGRESS(0, "拼单中"),
    COMPLETE(1, "完成"),
    FAIL(2, "失败"),
    COMPLETE_FAIL(3, "完成-含退单"),
    ;

    private Integer code;
    private String info;

    /**
     * 根据数据库存储的状态编码转换为对应的拼团状态枚举
     *
     * @param code 状态编码
     * @return 拼团状态枚举
     */
    public static GroupBuyOrderEnumVO valueOf(Integer code) {
        switch (code) {
            case 0:
                return PROGRESS;
            case 1:
                return COMPLETE;
            case 2:
                return FAIL;
            case 3:
                return COMPLETE_FAIL;
            default:
                throw new RuntimeException("err code not exist!");
        }
    }

}
