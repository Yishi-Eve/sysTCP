package com.syscloud.probe.controller;

import com.syscloud.probe.dto.BatchProbeRequest;
import com.syscloud.probe.dto.SingleProbeRequest;
import com.syscloud.probe.dto.SubmitResponse;
import com.syscloud.probe.dto.TaskStatusResponse;
import com.syscloud.probe.service.ProbeTaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 探测任务 HTTP 接口。
 * <p>语义约定：目标探测失败属于业务结果（TIMEOUT/REFUSED/ERROR），
 * 不转换为 HTTP 5xx；只有提交/查询本身异常才映射为非 2xx。</p>
 */
@RestController
@RequestMapping("/api/probes")
public class ProbeController {

    private final ProbeTaskService probeTaskService;

    public ProbeController(ProbeTaskService probeTaskService) {
        this.probeTaskService = probeTaskService;
    }

    /** 提交单目标探测任务：202 Accepted。 */
    @PostMapping
    public ResponseEntity<SubmitResponse> submitSingle(@Valid @RequestBody SingleProbeRequest request) {
        SubmitResponse response = probeTaskService.submitSingle(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    /** 提交批量探测任务：202 Accepted。 */
    @PostMapping("/batch")
    public ResponseEntity<SubmitResponse> submitBatch(@Valid @RequestBody BatchProbeRequest request) {
        SubmitResponse response = probeTaskService.submitBatch(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    /** 查询任务状态及探测结果：200 OK / 404 Not Found。 */
    @GetMapping("/tasks/{taskId}")
    public ResponseEntity<TaskStatusResponse> getTaskStatus(@PathVariable String taskId) {
        return ResponseEntity.ok(probeTaskService.getTaskStatus(taskId));
    }
}
