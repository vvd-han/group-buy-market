package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vvd.domain.trade.adapter.port.ITradePort;
import com.vvd.domain.trade.adapter.repository.ITradeRepository;
import com.vvd.domain.trade.model.entity.NotifyTaskEntity;
import com.vvd.domain.trade.service.task.TradeTaskService;
import com.vvd.types.enums.NotifyTaskHTTPEnumVO;
import java.util.Arrays;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author hanjiazhi
 * @description 拼团回调任务状态机单元测试（覆盖成功、重试、超限失败、锁冲突跳过4种分支）
 * @create 2026/11/30 14:40
 */
public class TradeTaskServiceTest {

    private ITradeRepository repository;
    private ITradePort port;
    private TradeTaskService tradeTaskService;

    @Before
    public void setUp() {
        repository = mock(ITradeRepository.class);
        port = mock(ITradePort.class);

        tradeTaskService = new TradeTaskService();
        ReflectionTestUtils.setField(tradeTaskService, "repository", repository);
        ReflectionTestUtils.setField(tradeTaskService, "port", port);
    }

    /**
     * 综合验证4种状态流转分支：成功 -> 完成；失败且次数<=4 -> 重试；失败且次数>4 -> 终态失败；未抢到锁 -> 跳过不更新
     */
    @Test
    public void test_execNotifyJob_all_branches() throws Exception {
        NotifyTaskEntity successTask = NotifyTaskEntity.builder()
            .teamId("t001").uuid("t001_settle").notifyCount(0).build();
        NotifyTaskEntity retryTask = NotifyTaskEntity.builder()
            .teamId("t002").uuid("t002_settle").notifyCount(2).build();
        NotifyTaskEntity errorTask = NotifyTaskEntity.builder()
            .teamId("t003").uuid("t003_settle").notifyCount(5).build();
        NotifyTaskEntity skipTask = NotifyTaskEntity.builder()
            .teamId("t004").uuid("t004_settle").notifyCount(0).build();

        when(repository.queryUnExecutedNotifyTaskList())
            .thenReturn(Arrays.asList(successTask, retryTask, errorTask, skipTask));

        when(port.groupBuyNotify(successTask)).thenReturn(NotifyTaskHTTPEnumVO.SUCCESS.getCode());
        when(port.groupBuyNotify(retryTask)).thenReturn(NotifyTaskHTTPEnumVO.ERROR.getCode());
        when(port.groupBuyNotify(errorTask)).thenReturn(NotifyTaskHTTPEnumVO.ERROR.getCode());
        when(port.groupBuyNotify(skipTask)).thenReturn(NotifyTaskHTTPEnumVO.NULL.getCode());

        when(repository.updateNotifyTaskStatusSuccess(successTask)).thenReturn(1);
        when(repository.updateNotifyTaskStatusRetry(retryTask)).thenReturn(1);
        when(repository.updateNotifyTaskStatusError(errorTask)).thenReturn(1);

        Map<String, Integer> result = tradeTaskService.execNotifyJob();

        assertEquals(Integer.valueOf(4), result.get("waitCount"));
        assertEquals(Integer.valueOf(1), result.get("successCount"));
        assertEquals(Integer.valueOf(1), result.get("retryCount"));
        assertEquals(Integer.valueOf(1), result.get("errorCount"));

        // 未抢到分布式锁的任务不得修改数据库状态
        verify(repository, never()).updateNotifyTaskStatusSuccess(skipTask);
        verify(repository, never()).updateNotifyTaskStatusRetry(skipTask);
        verify(repository, never()).updateNotifyTaskStatusError(skipTask);
    }

}
