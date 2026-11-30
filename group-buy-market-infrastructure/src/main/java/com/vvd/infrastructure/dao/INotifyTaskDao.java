package com.vvd.infrastructure.dao;

import com.vvd.infrastructure.dao.po.NotifyTask;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author hanjiazhi
 * @description 回调通知任务 DAO 接口
 * @create 2026/11/29 21:15
 */
@Mapper
public interface INotifyTaskDao {

    /**
     * 写入一条待执行的回调通知任务（与成团状态更新同事务提交）
     *
     * @param notifyTask 回调通知任务持久化对象
     */
    void insert(NotifyTask notifyTask);

    /**
     * 查询所有未执行完成的回调任务（notify_status 为 0-初始 或 2-重试，单批上限 50 条）
     *
     * @return 待执行回调任务列表
     */
    List<NotifyTask> queryUnExecutedNotifyTaskList();

    /**
     * 查询指定拼团队伍下未执行完成的回调任务列表
     *
     * @param teamId 拼单组队ID
     * @return 待执行回调任务列表
     */
    List<NotifyTask> queryUnExecutedNotifyTaskListByTeamId(String teamId);

    /**
     * 按 uuid 将任务状态更新为 1-完成，并累加回调次数
     *
     * @param notifyTask 回调任务（需含 uuid）
     * @return 更新影响行数
     */
    int updateNotifyTaskStatusSuccess(NotifyTask notifyTask);

    /**
     * 按 uuid 将任务状态更新为 3-失败（重试达上限），并累加回调次数
     *
     * @param notifyTask 回调任务（需含 uuid）
     * @return 更新影响行数
     */
    int updateNotifyTaskStatusError(NotifyTask notifyTask);

    /**
     * 按 uuid 将任务状态更新为 2-重试，并累加回调次数
     *
     * @param notifyTask 回调任务（需含 uuid）
     * @return 更新影响行数
     */
    int updateNotifyTaskStatusRetry(NotifyTask notifyTask);

}
