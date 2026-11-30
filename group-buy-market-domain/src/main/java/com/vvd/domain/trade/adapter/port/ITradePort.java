package com.vvd.domain.trade.adapter.port;

import com.vvd.domain.trade.model.entity.NotifyTaskEntity;

/**
 * @author hanjiazhi
 * @description 拼团交易外部通信端口接口（隔离 HTTP / MQ 等外部通知实现细节）
 * @create 2026/11/30 10:48
 */
public interface ITradePort {

    /**
     * 执行拼团回调通知（按任务配置自动路由 HTTP 或 MQ 通道）
     *
     * @param notifyTask 回调通知任务实体
     * @return 执行结果码（success / error / null）
     * @throws Exception 通信异常
     */
    String groupBuyNotify(NotifyTaskEntity notifyTask) throws Exception;

}
