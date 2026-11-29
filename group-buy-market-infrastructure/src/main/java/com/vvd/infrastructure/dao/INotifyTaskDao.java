package com.vvd.infrastructure.dao;

import com.vvd.infrastructure.dao.po.NotifyTask;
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

}
