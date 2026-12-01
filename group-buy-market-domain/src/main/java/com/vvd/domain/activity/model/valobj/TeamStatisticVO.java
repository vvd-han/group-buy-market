package com.vvd.domain.activity.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 拼团活动统计信息值对象（展示商品总开团数、已成团数、总参团人数）
 * @create 2026/12/01 11:22
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TeamStatisticVO {

    /**
     * 总开团队伍数量
     */
    private Integer allTeamCount;
    /**
     * 已成团队伍数量
     */
    private Integer allTeamCompleteCount;
    /**
     * 总参团人次（累计锁单量）
     */
    private Integer allTeamUserCount;

}
