# API Alerting

API Alerting 是一个轻量级 **API 告警平台**。通过 ingest 上报或合成探测，它会自动维护接口清单、自动生成默认告警策略，并在异常出现时推送通知（Webhook/Email/机器人），形成「采集 → 评估 → 告警 → 通知 → 追踪」闭环。

说明：本项目为作者毕业设计项目的实现仓库（公开部分仅包含代码与自动化构建配置）。

---

## 1. 能做什么（功能概览）

- **采集（Ingest）**：接收 API 调用事件（状态码、延迟、错误信息）。
- **API 清单（Catalog）**：自动维护接口列表；支持手工添加与 OpenAPI 导入。
- **订阅（Subscription）**：按 service/environment + routePattern 选择监控范围。
- **策略（Policy）**：订阅创建后自动生成策略，支持调参与启停。
- **告警（Alert）**：定时评估策略，触发告警并支持 Ack/Resolve。
- **通知（Notification v2）**：
  - Webhook / Email / 机器人通道
  - 模板（Markdown/Text）
  - 路由规则（按服务/环境/策略类型）
  - DLQ 失败队列（重试/处理）
- **合成监控（Synthetic Monitor）**：定时探测 + 手动 probe-now，结果回灌 ingest。
- **单端口交付**：前端静态页面嵌入后端 JAR，浏览器访问同一个端口即可使用。

---

## 技术栈与整体架构

- **后端**：Spring Boot + Spring Data JPA + H2
- **前端**：Next.js（`output: 'export'` 静态导出）
- **交付方式**：前端静态资源打包进后端 JAR，默认同端口访问

核心数据流：

1) Ingest / 合成探测写入 `api_event`
2) 资产自动发现更新 `api_endpoint`
3) 订阅创建后自动生成策略（Policy）
4) 告警引擎按周期评估策略，产生告警（Alert）
5) 通知模块按路由规则投递（失败进入 DLQ，可重试）

---

## 2. 快速开始（本地一键跑）

### 2.0 前置条件

本仓库公开部分建议以 **GitHub Releases 的绿色包** 作为默认运行方式（包含 JRE，不依赖本机 Java）。

如果你希望从源码运行/开发，则需要本机具备：

- Java 21
- Maven
- Node.js 20 + pnpm（建议使用 Corepack）

### 2.1 启动后端 + UI（推荐）

推荐方式：

1) 在 GitHub Releases 下载对应平台的压缩包：

- Windows：`api-alerting-windows-x64.zip`
- Linux：`api-alerting-linux-x64.tar.gz`
- macOS（Intel）：`api-alerting-macos-x64.tar.gz`
- macOS（Apple Silicon）：`api-alerting-macos-arm64.tar.gz`

2) 解压后运行：

- Windows：双击 `run.bat`
- Linux/macOS：`chmod +x run.sh && ./run.sh`

3) 默认端口 `8080`，启动后打开：

- http://localhost:8080/
- http://localhost:8080/swagger-ui.html

端口覆盖：

- Windows：`set PORT=9090` 后再执行 `run.bat`
- Linux/macOS：`PORT=9090 ./run.sh`

### 2.2 前端开发模式（可选）

在 `frontend/` 目录：

```bash
corepack enable
pnpm install
pnpm dev
```

前端默认请求 `http://localhost:8080` 后端。

如需自定义后端地址：

```powershell
$env:NEXT_PUBLIC_API_BASE_URL = "http://localhost:8080"
```

### 2.2.1 后端开发模式（可选）

如果你本机已经安装了 JDK + Maven，也可以直接在 `backend/` 下运行：

```bash
mvn -DskipTests spring-boot:run
```

### 2.3 从源码构建（可选）

1) 构建前端静态导出：

```bash
cd frontend
corepack enable
pnpm install
pnpm build
```

2) 构建后端（会将 `frontend/out` 复制进 JAR）：

```bash
mvn -f backend/pom.xml -Pdist -DskipTests clean package
```

---

## 3. 典型操作示例

### 4.1 手动 ingest（制造异常）

**PowerShell：**

```powershell
$body = @{
  serviceName = "order-service"
  environment = "prod"
  httpMethod = "GET"
  route = "/api/orders"
  statusCode = 500
  latencyMs = 1200
  errorMessage = "db timeout"
} | ConvertTo-Json

Invoke-RestMethod -Method Post \
  -Uri "http://localhost:8080/api/v1/ingest/events" \
  -ContentType "application/json" \
  -Body $body
```

### 4.2 合成探测 + 立即评估

```powershell
Invoke-RestMethod -Method Post \
  -Uri "http://localhost:8080/api/v1/synthetic-monitor/probe-now?evaluate=true"
```

### 4.3 通知 Webhook 快速验证

1. 在通知页点击 **新增渠道**，选择 Webhook 类型并填写 URL（推荐使用 https://webhook.site 临时地址）。
2. 在渠道卡片中点击 **测试** 发送测试通知。
3. 在 webhook 接收端查看 JSON payload。

---

## 4. 配置说明（application.yml）

后端默认配置位于：`backend/src/main/resources/application.yml`。

- **端口**：`server.port`（也可通过 `PORT`/`SERVER_PORT` 环境变量覆盖）
- **数据库**：默认 H2 文件库，写入 `./data/`
- **Swagger**：默认启用，路径 `/swagger-ui.html`
- **告警引擎评估周期**：`alert.engine.fixed-delay-ms`
- **合成探测**：`synthetic.monitor.*`
- **运维任务**：`ops.api-event-rollup.*`、`ops.api-event-retention.*`

---

## 5. 通知模块（Notification v2）怎么用

1. **通知渠道**：点击 “新增渠道” 使用弹窗创建/编辑，支持 Webhook/Email/机器人通道；卡片会展示最近一次成功/失败信息。
2. **消息模板**：选择事件类型（TEST / 告警 / 批量告警）→ 编辑标题/正文，可一键填入示例模板。
3. **路由规则**：按 service/environment/templateType 选择通知渠道。
4. **DLQ**：发送失败后可重试或标记处理，顶部提供统计概览。

示例 payload（简化版）：

```json
{
  "event": "ALERT_TRIGGERED",
  "format": "MARKDOWN",
  "title": "[order-service] 告警触发 GET /api/orders",
  "body": "服务: order-service\n环境: prod\n接口: GET /api/orders\n策略: ERROR_RATE_SPIKE\n状态: OPEN",
  "alertId": 12,
  "policyId": 33,
  "serviceName": "order-service",
  "environment": "prod",
  "httpMethod": "GET",
  "route": "/api/orders"
}
```

---

## 6. 数据与运维说明

- **数据库**：H2 文件库，默认写入 `./data/`。
- **H2 Console**：`/h2`（application.yml 已开启）。
- **清空数据**：删除 `./data/` 目录（仅在需要重置数据时使用）。

---

## 7. 目录结构

```text
.
├─ backend/                 Spring Boot 后端
├─ frontend/                Next.js 前端（静态导出）
└─ .github/workflows/        CI/CD 构建与打包
```

---

## 8. GitHub Actions / Release 打包说明

推荐做法：使用 GitHub Actions 自动构建并产出 Release artifacts：

- Windows：`api-alerting-windows-x64.zip`（包含 `api-alerting.jar` + `jre/` + `run.bat`）
- Linux：`api-alerting-linux-x64.tar.gz`（包含 `api-alerting.jar` + `jre/` + `run.sh`）
- macOS（Intel）：`api-alerting-macos-x64.tar.gz`（包含 `api-alerting.jar` + `jre/` + `run.sh`）
- macOS（Apple Silicon）：`api-alerting-macos-arm64.tar.gz`（包含 `api-alerting.jar` + `jre/` + `run.sh`）

说明：本仓库的 Release 压缩包已包含 JRE，可实现解压即用。

---

## 9. 常见问题（FAQ）

**Q1：前端提示无法连接后端？**
- 确认后端已启动（Release 包的 `run.bat` / `run.sh`）。
- 或在前端开发环境设置 `NEXT_PUBLIC_API_BASE_URL`。

**Q2：告警没触发？**
- 确认订阅和策略已启用。
- 等待定时评估（默认 60s），或在告警页点击 “Evaluate”。

**Q3：Webhook 收不到消息？**
- 通道是否启用。
- 模板是否启用。
- 路由规则是否限制了 service/environment/templateType。
- 查看 DLQ 失败原因。

---

## 10. License

建议你在上传 GitHub 前补一个许可证（例如 MIT / Apache-2.0）。如果你不确定选哪个，我可以按毕业设计常见开源实践给你推荐并生成 `LICENSE` 文件。

---

## 11. 深入阅读

- 后端配置：`backend/src/main/resources/application.yml`
- CI 工作流：`.github/workflows/ci-build.yml`
