# 简易 TCP 连接探测服务

北京悦游信息技术有限公司招聘作业。基于 Spring Boot 的 HTTP 接口服务：接收 TCP 探测任务，由后台异步对指定 `host:port` 做连通性探测，支持**批量探测**与**简单限流**。探测基于 JDK 原生 `Socket`，不使用任何第三方封装探测组件。

## 功能清单

- 单目标 / 批量探测任务提交（异步：受理即返回 `taskId`，不等待探测完成）
- 任务状态与逐目标结果查询（含状态、耗时、错误摘要）
- TCP 建连探测结果分类：`SUCCESS` / `TIMEOUT` / `REFUSED` / `ERROR` / `REJECTED`
- 有界线程池并发控制：队列满时探测项显式标记 `REJECTED`（REJECTED 同样属于终态），任务不会卡死
- 内存令牌桶入口限流：超限返回 HTTP 429
- 参数校验（HTTP 400）与统一异常处理

## 运行环境

| 组件 | 版本要求 | 已验证版本 |
|---|---|---|
| JDK | 21 | 21.0.6 |
| Maven | 3.9+ | 3.9.12 |
| 默认端口 | 8080（可在 application.yml 修改） | - |

## 构建与启动

```bash
mvn clean package
java -jar target/sysTCP-1.0-SNAPSHOT.jar
```

或直接：

```bash
mvn spring-boot:run
```

## 配置参数（application.yml）

| 参数 | 默认值 | 说明 |
|---|---|---|
| `probe.timeout.min-timeout-ms` | 100 | 单次探测允许的最小连接超时 |
| `probe.timeout.max-timeout-ms` | 30000 | 单次探测允许的最大连接超时 |
| `probe.batch.max-batch-size` | 50 | 单次批量提交的最大目标数量 |
| `probe.executor.core-pool-size` | 10 | 线程池常驻工作线程数 |
| `probe.executor.max-pool-size` | 20 | 线程池最大工作线程数 |
| `probe.executor.queue-capacity` | 100 | 有界任务队列容量 |
| `probe.executor.keep-alive-seconds` | 60 | 非核心线程空闲回收时间 |
| `probe.rate-limit.capacity` | 10 | 令牌桶容量（允许的最大突发请求数） |
| `probe.rate-limit.refill-rate` | 5.0 | 令牌补充速率（个/秒） |

## 接口说明

| 接口 | 方法 | 用途 | 成功响应 |
|---|---|---|---|
| `/api/probes` | POST | 提交单目标探测任务 | 202 Accepted |
| `/api/probes/batch` | POST | 提交批量探测任务 | 202 Accepted |
| `/api/probes/tasks/{taskId}` | GET | 查询任务状态及结果 | 200 OK / 404 Not Found |

### 提交单目标探测

```bash
curl -i -X POST http://localhost:8080/api/probes \
  -H "Content-Type: application/json" \
  -d '{"target": {"host": "127.0.0.1", "port": 9001, "timeoutMs": 3000}}'
```

响应（202）：

```json
{
  "taskId": "4b7ba338-0cc3-422b-ad7b-33c1358da579",
  "status": "PENDING",
  "totalCount": 1
}
```

### 提交批量探测

```bash
curl -i -X POST http://localhost:8080/api/probes/batch \
  -H "Content-Type: application/json" \
  -d '{"targets": [
        {"host": "127.0.0.1", "port": 9001, "timeoutMs": 3000},
        {"host": "example.com", "port": 443, "timeoutMs": 3000}
      ]}'
```

响应（202）：同上，`totalCount` 为目标数量。

### 查询任务结果

```bash
curl -i http://localhost:8080/api/probes/tasks/{taskId}
```

响应（200）示例：

```json
{
  "taskId": "4b7ba338-0cc3-422b-ad7b-33c1358da579",
  "status": "COMPLETED",
  "totalCount": 1,
  "completedCount": 1,
  "successCount": 1,
  "failedCount": 0,
  "createdAt": "2026-11-30T10:00:00Z",
  "startedAt": "2026-11-30T10:00:00Z",
  "finishedAt": "2026-11-30T10:00:00Z",
  "results": [
    {"host": "127.0.0.1", "port": 9001, "status": "SUCCESS", "latencyMs": 2, "errorMessage": null}
  ]
}
```

> 提示：任务为 `RUNNING` 时可间隔 500ms~1s 轮询，直至 `COMPLETED`。

### 错误响应约定

| HTTP 状态码 | 场景 |
|---|---|
| 400 | 参数缺失 / 端口越界 / timeoutMs 越界 / 批量数量超限 |
| 404 | taskId 不存在 |
| 429 | 提交频率超过令牌桶限制（响应含 `Retry-After: 1`） |
| 500 | 未预期的服务端错误 |

**重要语义**：目标 TCP 连接失败属于一次探测的**业务结果**（`TIMEOUT` / `REFUSED` / `ERROR`），会体现在查询结果中，不会转换为 HTTP 500。

## 任务状态说明

任务模型：`ProbeTask` 表示一次提交形成的批次；`ProbeItem` 表示批次中一个具体目标的探测任务，一个 ProbeTask 包含一个或多个 ProbeItem。

| 对象 | 状态 | 含义 |
|---|---|---|
| ProbeTask | `PENDING` | 任务已经创建，尚未开始执行 |
| ProbeTask | `RUNNING` | 至少一个探测项正在执行，或者仍有探测项等待执行 |
| ProbeTask | `COMPLETED` | 所有探测项均已进入终态（不代表全部探测成功） |
| ProbeTask | `FAILED` | 任务级异常（如任务创建、存储或汇总过程中出现无法恢复的服务端异常），无法正常完成 |
| ProbeItem | `PENDING` | 等待线程池执行 |
| ProbeItem | `RUNNING` | 正在进行 TCP 连接 |
| ProbeItem | `SUCCESS` | TCP 连接成功 |
| ProbeItem | `TIMEOUT` | 超过 `timeoutMs` 未完成建连 |
| ProbeItem | `REFUSED` | 目标端口拒绝连接 |
| ProbeItem | `ERROR` | 域名解析失败或其他 I/O 异常 |
| ProbeItem | `REJECTED` | 线程池与队列已满，探测项被拒绝 |

> 说明：`REJECTED` 属于 ProbeItem 的终态——即使部分探测项被线程池拒绝，只要其余探测项均已结束，整个 ProbeTask 仍会进入 `COMPLETED`；ProbeTask 进入 `RUNNING` 后，只要尚有未结束的 ProbeItem 就保持 `RUNNING`。

## 本地验证步骤

### 1. 验证 SUCCESS（目标端口开放）

启动一个本地 TCP 监听（Windows PowerShell）：

```powershell
$listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 9001)
$listener.Start()
$client = $listener.AcceptTcpClient()   # 阻塞等待探测连接
$client.Close(); $listener.Stop()
```

Linux/macOS 可用 `nc -lk 9001`。随后向 `/api/probes` 提交 `127.0.0.1:9001`，查询结果应为 `SUCCESS`，`latencyMs >= 0`。

### 2. 验证 REFUSED（端口关闭）

提交一个本机确定未监听的端口（例如 `127.0.0.1:59999`），查询结果应为 `REFUSED`。

### 3. 验证 TIMEOUT

提交一个不可路由的地址（例如 `10.255.255.1:8080`，`timeoutMs: 1000`），查询结果应为 `TIMEOUT`，耗时与 `timeoutMs` 大致一致。

### 4. 验证批量

一次提交 3~5 个混合目标（开放端口 + 未监听端口），确认 `totalCount` 正确、每个目标有独立结果。

### 5. 验证限流（429）

默认令牌桶容量 10：短时间内连续提交 11 次以上请求，超额请求应返回 HTTP 429。

### 6. 验证线程池拒绝（REJECTED）

将 `application.yml` 中线程池参数调小（如 `core-pool-size: 1`、`queue-capacity: 1`）后重启，提交一个 5 目标批次，应观察到部分探测项为 `REJECTED`，批次最终仍为 `COMPLETED`。

## 关键设计取舍

- **异步执行**：提交接口只做受理与校验，探测由后台线程池执行；提交响应为受理时刻快照（`PENDING`）。
- **有界队列 + 明确拒绝**：不使用无界队列，避免任务无限堆积；`AbortPolicy` 抛出的拒绝由业务层统一捕获并标记 `REJECTED`，保证任务状态可终结。
- **令牌桶与线程池是两个控制点**：令牌桶限制请求进入速率（应对突发流量），线程池限制后台执行与排队规模（应对资源耗尽）。
- **终态只计一次**：探测项状态仅允许从 `PENDING` / `RUNNING` 转换到终态一次，保证 `completedCount` 等统计不重复累加。
- **探测失败 ≠ HTTP 5xx**：单个目标的连通性失败是业务结果，通过结构化字段返回。

## 已知限制

- 单实例内存存储（`ConcurrentHashMap`），应用重启后任务数据丢失
- 任务数据无自动清理，长时间运行会持续占用内存
- DNS 解析可能发生在建连之前，不受 `timeoutMs` 严格约束
- 限流为单实例内存实现，多实例部署时不共享
- 探测目标无访问白名单，部署时应在网络层限制可探测范围

## 测试

```bash
mvn test
```

测试覆盖：探测组件分类（开放/拒绝/域名失败）、单目标与批量异步闭环、线程池拒绝、限流、参数校验、HTTP 接口冒烟。

## 提交历史

```text
chore: initialize spring boot project
feat: implement tcp connectivity probe
feat: add asynchronous probe task management with bounded executor and rate limiting
test/docs: add integration tests and project README
```
