package com.vvd.infrastructure.dcc;

import com.vvd.types.annotations.DCCValue;
import com.vvd.types.common.Constants;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * @author hanjiazhi
 * @description
 * @create 2026/11/22 20:23
 */
@Service
public class DCCService {

    /**
     * 降级开关 0关闭、1开启
     */
    @DCCValue("downgradeSwitch:0")
    private String downgradeSwitch;

    @DCCValue("cutRange:100")
    private String cutRange;

    /**
     * SC 渠道来源黑名单，多个渠道用英文逗号分隔，如 s02c02,s03c03
     */
    @DCCValue("scBlacklist:s02c02")
    private String scBlacklist;

    public boolean isDowngradeSwitch() {
        return "1".equals(downgradeSwitch);
    }

    public boolean isCutRange(String userId) {
        int lastTwoDigits = Math.abs(userId.hashCode() % 100);

        // 判断是否在切量范围内
        return lastTwoDigits < Integer.parseInt(cutRange);
    }

    /**
     * 判断渠道来源是否命中黑名单（true 拦截、false 放行）
     *
     * @param source  渠道
     * @param channel 来源
     * @return 是否拦截
     */
    public boolean isSCBlackIntercept(String source, String channel) {
        if (null == scBlacklist || scBlacklist.trim().isEmpty()) {
            return false;
        }
        List<String> list = Arrays.asList(scBlacklist.split(Constants.SPLIT));
        return list.contains(source + channel);
    }

}
