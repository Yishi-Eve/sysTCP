package com.syscloud.probe.service;

import com.syscloud.probe.dto.BatchProbeRequest;
import com.syscloud.probe.dto.SingleProbeRequest;
import com.syscloud.probe.dto.SubmitResponse;
import com.syscloud.probe.dto.TaskStatusResponse;

/**
 * 探测任务编排接口：任务创建、拆分、状态查询。
 */
public interface ProbeTaskService {

    /** 提交单目标探测任务，立即返回 taskId，探测在后台执行。 */
    SubmitResponse submitSingle(SingleProbeRequest request);

    /** 提交批量探测任务，立即返回 taskId，探测在后台执行。 */
    SubmitResponse submitBatch(BatchProbeRequest request);

    /** 查询任务当前状态、统计信息和逐目标结果。 */
    TaskStatusResponse getTaskStatus(String taskId);
}
