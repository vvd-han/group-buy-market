package com.vvd.trigger.http;

import com.alibaba.fastjson.JSON;
import com.vvd.api.dto.NotifyRequestDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author hanjiazhi
 * @description 模拟外部商城回调接收接口（用于本地测试 HTTP 回调链路闭环）
 * @create 2026/11/30 14:37
 */
@Slf4j
@RestController()
@CrossOrigin("*")
@RequestMapping("/api/v1/test/")
public class TestApiClientController {

    /**
     * 接收拼团系统发来的成团 HTTP 回调通知
     *
     * @param notifyRequestDTO 回调参数（含 teamId 与已完成外部单号列表）
     * @return 固定返回 "success" 告知拼团系统回调成功
     */
    @RequestMapping(value = "group_buy_notify", method = RequestMethod.POST)
    public String groupBuyNotify(@RequestBody NotifyRequestDTO notifyRequestDTO) {
        log.info("模拟测试第三方服务接收拼团回调 {}", JSON.toJSONString(notifyRequestDTO));
        return "success";
    }

}
