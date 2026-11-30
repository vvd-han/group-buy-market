package com.vvd.test.domain.trade;

import static org.junit.Assert.assertEquals;

import com.alibaba.fastjson.JSON;
import com.vvd.domain.trade.model.valobj.NotifyTypeEnumVO;
import com.vvd.domain.trade.service.ITradeTaskService;
import com.vvd.infrastructure.dao.INotifyTaskDao;
import com.vvd.infrastructure.dao.po.NotifyTask;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.junit4.SpringRunner;

/**
 * @author hanjiazhi
 * @description 拼团成团回调双通道集成测试（验证真实 HTTP 回调、真实 RabbitMQ 收发及失败重试状态流转）
 * @create 2026/11/30 14:40
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class TradeNotifyIntegrationTest {

    @LocalServerPort
    private int port;

    @Resource
    private INotifyTaskDao notifyTaskDao;

    @Resource
    private ITradeTaskService tradeTaskService;

    @Value("${spring.rabbitmq.config.producer.topic_team_success.routing_key}")
    private String topicTeamSuccess;

    /**
     * 通道一验收：真实 HTTP 回调到 TestApiClientController，接收 "success" 并将任务置为完成(status=1)
     */
    @Test
    public void test_http_notify_success() throws Exception {
        String teamId = RandomStringUtils.randomNumeric(8);
        String uuid = teamId + "_http_test";
        NotifyTask task = NotifyTask.builder()
            .activityId(100123L)
            .teamId(teamId)
            .notifyCategory("trade_settlement")
            .notifyType(NotifyTypeEnumVO.HTTP.getCode())
            .notifyUrl("http://127.0.0.1:" + port + "/api/v1/test/group_buy_notify")
            .notifyCount(0)
            .notifyStatus(0)
            .uuid(uuid)
            .parameterJson(buildPayload(teamId))
            .build();
        notifyTaskDao.insert(task);

        Map<String, Integer> result = tradeTaskService.execNotifyJob(teamId);
        log.info("HTTP 回调通道测试结果: {}", JSON.toJSONString(result));
        assertEquals(Integer.valueOf(1), result.get("successCount"));
        assertEquals(Integer.valueOf(0), result.get("retryCount"));
    }

    /**
     * 通道二验收：真实 RabbitMQ 消息发布并由 TeamSuccessTopicListener 消费，任务置为完成(status=1)
     */
    @Test
    public void test_mq_notify_success() throws Exception {
        String teamId = RandomStringUtils.randomNumeric(8);
        String uuid = teamId + "_mq_test";
        NotifyTask task = NotifyTask.builder()
            .activityId(100123L)
            .teamId(teamId)
            .notifyCategory("trade_settlement")
            .notifyType(NotifyTypeEnumVO.MQ.getCode())
            .notifyMQ(topicTeamSuccess)
            .notifyUrl("暂无")
            .notifyCount(0)
            .notifyStatus(0)
            .uuid(uuid)
            .parameterJson(buildPayload(teamId))
            .build();
        notifyTaskDao.insert(task);

        Map<String, Integer> result = tradeTaskService.execNotifyJob(teamId);
        log.info("MQ 回调通道测试结果: {}", JSON.toJSONString(result));
        assertEquals(Integer.valueOf(1), result.get("successCount"));

        // 等待 RabbitListener 异步消费并打印日志，便于观察端到端收发闭环
        Thread.sleep(500);
    }

    /**
     * 异常补偿验收：目标 HTTP 接口不可达时，任务自动推进为待重试状态(status=2, retryCount=1)
     */
    @Test
    public void test_http_notify_fail_to_retry() throws Exception {
        String teamId = RandomStringUtils.randomNumeric(8);
        String uuid = teamId + "_retry_test";
        NotifyTask task = NotifyTask.builder()
            .activityId(100123L)
            .teamId(teamId)
            .notifyCategory("trade_settlement")
            .notifyType(NotifyTypeEnumVO.HTTP.getCode())
            .notifyUrl("http://127.0.0.1:19999/unreachable")
            .notifyCount(0)
            .notifyStatus(0)
            .uuid(uuid)
            .parameterJson(buildPayload(teamId))
            .build();
        notifyTaskDao.insert(task);

        Map<String, Integer> result = tradeTaskService.execNotifyJob(teamId);
        log.info("HTTP 回调失败转重试测试结果: {}", JSON.toJSONString(result));
        assertEquals(Integer.valueOf(0), result.get("successCount"));
        assertEquals(Integer.valueOf(1), result.get("retryCount"));
    }

    private String buildPayload(String teamId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("teamId", teamId);
        payload.put("outTradeNoList", Arrays.asList("100000000001", "100000000002", "100000000003"));
        return JSON.toJSONString(payload);
    }

}
