package com.bookmarket.mapper;

import com.bookmarket.entity.FeedbackOperateLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 反馈审批操作日志 Mapper（DAO 层，对应数据表 feedback_operate_log）
 *
 * <p>记录反馈全链路操作（提交/审批通过/审批驳回），支撑审批流程可追溯。</p>
 *
 * @author book-market
 */
@Mapper
public interface FeedbackOperateLogMapper {

    /**
     * 写入操作日志
     *
     * @param log 日志实体
     * @return 影响行数
     */
    @Insert("INSERT INTO feedback_operate_log(feedback_id, operator_id, operator_name, action, detail) " +
            "VALUES(#{feedbackId}, #{operatorId}, #{operatorName}, #{action}, #{detail})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(FeedbackOperateLog log);

    /**
     * 查询反馈的全部操作日志（按时间正序，还原完整审批链路）
     *
     * @param feedbackId 反馈ID
     * @return 操作日志列表
     */
    @Select("SELECT * FROM feedback_operate_log WHERE feedback_id = #{feedbackId} ORDER BY create_time ASC, id ASC")
    List<FeedbackOperateLog> selectByFeedbackId(@Param("feedbackId") Long feedbackId);
}
