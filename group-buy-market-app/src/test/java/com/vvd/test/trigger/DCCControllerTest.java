package com.vvd.test.trigger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.vvd.api.IDCCService;
import com.vvd.domain.activity.model.entity.MarketProductEntity;
import com.vvd.domain.activity.service.IIndexGroupBuyMarketService;
import com.vvd.infrastructure.dcc.DCCService;
import com.vvd.types.enums.ResponseCode;
import com.vvd.types.exception.AppException;
import java.util.function.BooleanSupplier;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

/**
 * @author hanjiazhi
 * @description 动态配置管理测试（验证降级开关热生效并在结束后恢复默认状态，避免污染其他测试）
 * @create 2025/01/03 19:43
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class DCCControllerTest {

    @Resource
    private IDCCService dccController;

    @Resource
    private DCCService dccService;

    @Resource
    private IIndexGroupBuyMarketService indexGroupBuyMarketService;

    @Test
    public void test_updateConfig() throws Exception {
        try {
            dccController.updateConfig("downgradeSwitch", "1");
            waitForCondition(() -> dccService.isDowngradeSwitch(), "downgradeSwitch=1");
            assertTrue(dccService.isDowngradeSwitch());
        } finally {
            // 测试结束后必须恢复为未降级状态，防止污染同 JVM 后续测试及本地 Redis
            dccController.updateConfig("downgradeSwitch", "0");
            waitForCondition(() -> !dccService.isDowngradeSwitch(), "downgradeSwitch=0");
        }
    }

    @Test
    public void test_updateConfig2indexMarketTrial() throws Exception {
        try {
            // 1. 动态开启全局降级并等待 Pub/Sub 同步生效
            dccController.updateConfig("downgradeSwitch", "1");
            waitForCondition(() -> dccService.isDowngradeSwitch(), "downgradeSwitch=1");

            // 2. 营销试算应被 SwitchNode 拦截并抛出 E0009
            MarketProductEntity marketProductEntity = new MarketProductEntity();
            marketProductEntity.setUserId("xiaofuge");
            marketProductEntity.setSource("s01");
            marketProductEntity.setChannel("c01");
            marketProductEntity.setGoodsId("9890001");

            AppException exception = assertThrows(AppException.class,
                () -> indexGroupBuyMarketService.indexMarketTrial(marketProductEntity));
            assertEquals(ResponseCode.E0009.getCode(), exception.getCode());
            log.info("降级开关热生效，成功拦截试算请求 code:{} info:{}", exception.getCode(), exception.getInfo());
        } finally {
            // 3. 恢复降级开关为关闭状态
            dccController.updateConfig("downgradeSwitch", "0");
            waitForCondition(() -> !dccService.isDowngradeSwitch(), "downgradeSwitch=0");
        }
    }

    private void waitForCondition(BooleanSupplier condition, String desc) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000L;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50L);
        }
        assertTrue("DCC 配置未在预期时间内生效: " + desc, condition.getAsBoolean());
    }

}
