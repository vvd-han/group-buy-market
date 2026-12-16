package com.vvd.api.dto;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author hanjiazhi
 * @description 商品拼团营销首页应答对象（一次聚合商品试算价、可拼队伍列表与活动拼团统计）
 * @create 2026/12/01 14:20
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GoodsMarketResponseDTO {

    /**
     * 活动ID（无进行中拼团时供前端发起首次开团使用）
     */
    private Long activityId;
    /**
     * 商品试算价格信息
     */
    private Goods goods;
    /**
     * 进行中拼团队伍列表（1 个个人拼团置顶 + 2 个他人随机进行中拼团）
     */
    private List<Team> teamList;
    /**
     * 拼团活动统计信息
     */
    private TeamStatistic teamStatistic;

    /**
     * @author hanjiazhi
     * @description 商品试算价格展示对象
     * @create 2026/12/01 14:20
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Goods {

        /**
         * 商品ID
         */
        private String goodsId;
        /**
         * 商品原价
         */
        private BigDecimal originalPrice;
        /**
         * 拼团直减优惠金额
         */
        private BigDecimal deductionPrice;
        /**
         * 拼团实付价格
         */
        private BigDecimal payPrice;

    }

    /**
     * @author hanjiazhi
     * @description 进行中拼团队伍卡片对象
     * @create 2026/12/01 14:20
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Team {

        /**
         * 发起/参与拼团的用户ID
         */
        private String userId;
        /**
         * 拼单组队ID
         */
        private String teamId;
        /**
         * 活动ID
         */
        private Long activityId;
        /**
         * 成团目标人数
         */
        private Integer targetCount;
        /**
         * 已支付完成人数
         */
        private Integer completeCount;
        /**
         * 已锁单占坑人数
         */
        private Integer lockCount;
        /**
         * 拼团有效开始时间
         */
        private Date validStartTime;
        /**
         * 拼团有效结束时间
         */
        private Date validEndTime;
        /**
         * 拼团剩余倒计时字符串（格式 HH:mm:ss）
         */
        private String validTimeCountdown;
        /**
         * 外部交易单号
         */
        private String outTradeNo;

        /**
         * 计算当前时间距离拼团截止时间的剩余倒计时（HH:mm:ss）
         *
         * @param currentTime  当前时间
         * @param validEndTime 拼团截止时间
         * @return 格式化后的倒计时字符串
         */
        public static String differenceDateTime2Str(Date currentTime, Date validEndTime) {
            if (null == currentTime || null == validEndTime) {
                return "无效的时间";
            }

            long diffInMilliseconds = validEndTime.getTime() - currentTime.getTime();
            if (diffInMilliseconds <= 0) {
                return "已结束";
            }

            long seconds = TimeUnit.MILLISECONDS.toSeconds(diffInMilliseconds) % 60;
            long minutes = TimeUnit.MILLISECONDS.toMinutes(diffInMilliseconds) % 60;
            long hours = TimeUnit.MILLISECONDS.toHours(diffInMilliseconds);

            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        }

    }

    /**
     * @author hanjiazhi
     * @description 拼团活动热力统计展示对象
     * @create 2026/12/01 14:20
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class TeamStatistic {

        /**
         * 开团队伍总数
         */
        private Integer allTeamCount;
        /**
         * 已成团队伍总数
         */
        private Integer allTeamCompleteCount;
        /**
         * 累计参团总人次
         */
        private Integer allTeamUserCount;

    }

}
