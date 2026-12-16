# Group Buy Market（拼团交易平台）

基于 **DDD（领域驱动设计）** 构建的高并发电商拼团营销与交易平台，涵盖 **营销优惠试算、人群标签圈选、C 端拼团首页聚合、高并发锁单、支付结算成团、逆向退单与超时自动退单、异步回调补偿、动态配置治理（DCC）、动态限流熔断及全链路可观测性** 等完整业务闭环。

---

## 核心特性

- **DDD 多模块清晰分层**：基于六边形架构划分为 `api`、`app`、`domain`、`infrastructure`、`trigger`、`types` 六大模块，领域模型与底层基础设施解耦。
- **规则树引擎 + 多策略优惠试算**：内置动态路由规则树（`Root -> Switch -> Market -> Tag -> Discount -> End/Error`），结合 `CompletableFuture` 异步并发加载活动与 SKU 信息，支持 **满减（MJ）、直减（ZJ）、折扣（ZK）、N 元购（NC）** 四种折扣策略及人群标签可见/可参与控制。
- **责任链驱动交易全生命周期**：
  - **锁单责任链（3 节点）**：`ActivityUsabilityRuleFilter`（活动有效期校验）→ `UserTakeLimitRuleFilter`（用户限购次数）→ `TeamStockOccupyRuleFilter`（Redis 无锁分段占坑防超卖）。
  - **结算责任链（4 节点）**：`SCRuleFilter`（渠道黑名单）→ `OutTradeNoRuleFilter`（交易单有效性）→ `SettableRuleFilter`（拼团有效期校验）→ `EndRuleFilter`（组装结算上下文）。
  - **退单责任链（3 节点）+ 3 大退单策略**：`DataNodeFilter` → `UniqueRefundNodeFilter`（幂等防重）→ `RefundOrderNodeFilter`，按订单与成团状态自动路由至 **未支付退单（`Unpaid2RefundStrategy`）**、**已支付未成团退单（`Paid2RefundStrategy`）**、**已支付已成团退单（`PaidTeam2RefundStrategy`）**。
- **高并发防超卖与库存补偿**：采用 **Redis `INCR` 无锁计数 + 槽位分段 `SETNX`** 实现拼团名额扣减，异常自动回滚；退单后经 RabbitMQ 异步递增恢复计数（`recoveryTeamStock`），保证高并发场景下零超卖、不死锁。
- **最终一致性本地消息表（Outbox）**：成团与退单通知统一落库 `notify_task`，支持 **HTTP（OkHttp）** 与 **RabbitMQ** 双通道投递，配合 `GroupBuyNotifyJob`（Redisson 分布式锁）定时重试补偿，保障消息不丢失。
- **动态治理与系统保护**：
  - **DCC 动态配置中心**：基于 Redis Pub/Sub 实现零重启热更新，支持活动降级、切量灰度、缓存降级、限流总开关与 SC 渠道黑名单。
  - **自定义 AOP 动态限流**：基于 `@RateLimiterAccessInterceptor` + Guava `RateLimiter` 与 24 小时高频触发黑名单缓存，支持按字段（如 `userId`）精细限流与方法级降级回调。
- **全链路可观测性**：`TraceIdFilter` 自动注入/透传 `X-Trace-Id` 至 SLF4J MDC，并通过自定义 `ThreadPoolConfig` 实现异步线程池 MDC 上下文透传；接入 Spring Boot Actuator 与 Micrometer Prometheus 指标暴露。

---

## 技术栈

| 类别 | 技术选型 | 版本 |
| --- | --- | --- |
| 基础框架 | Java / Spring Boot | JDK 8 / 2.7.12 |
| 持久层 | MyBatis / MySQL / HikariCP | MyBatis 2.1.4 / MySQL 8.0.32 |
| 缓存与分布式锁 | Redis / Redisson | Redis 6.2 / Redisson 3.26.0 |
| 消息队列 | RabbitMQ (AMQP) | RabbitMQ 3.12 |
| 限流与工具 | Google Guava / FastJSON / OkHttp | 32.1.3 / 2.0.28 / 3.14.9 |
| 监控与链路追踪 | Spring Boot Actuator / Micrometer Prometheus / SLF4J MDC | Spring Boot 2.7.12 管理 |
| 测试框架 | JUnit 4 / Mockito / SpringBootTest | Spring Boot Starter Test |

---

## 工程结构

```text
group-buy-market
├── group-buy-market-api            # 对外契约层：HTTP 接口定义、请求/响应 DTO、统一 Response
├── group-buy-market-app            # 启动与装配层：启动类、AOP 切面、DCC/线程池/TraceId/MQ 配置、MyBatis XML、测试套件
├── group-buy-market-domain         # 核心领域层：activity（试算/首页）、tag（人群标签）、trade（锁单/结算/退单/通知任务）
├── group-buy-market-infrastructure # 基础设施层：仓储实现、DAO、PO、Redis 服务、DCC 服务、HTTP 网关、MQ 事件发布
├── group-buy-market-trigger        # 触发器层：HTTP Controller、定时任务 Job、RabbitMQ 消费者 Listener
├── group-buy-market-types          # 公共内核层：规则树/责任链设计框架、自定义注解、枚举、异常、常量
└── docs/dev-ops                    # 运维脚本：Docker Compose 编排与 MySQL 初始化/迁移脚本
```

### 核心交易与补偿流程

```mermaid
flowchart LR
    C[C端/外部商城] --> I[首页试算聚合<br/>规则树 + 限流AOP + 缓存]
    I --> L[交易锁单<br/>3节点责任链 + Redis无锁占坑]
    L -->|支付完成| S[交易结算<br/>4节点责任链 + 事务更新]
    L -->|用户取消/超时| R[逆向退单<br/>3节点责任链 + 3大策略]
    S -->|成团写入| T[(notify_task 本地消息表)]
    R -->|退单写入| T
    T --> J[GroupBuyNotifyJob<br/>15s补偿 + Redisson锁]
    J -->|HTTP| H[OkHttp 回调通知]
    J -->|MQ| M[RabbitMQ Exchange]
    M -->|topic.team_success| L1[TeamSuccessTopicListener]
    M -->|topic.team_refund| L2[RefundSuccessTopicListener<br/>幂等恢复Redis库存]
```

---

## 数据库设计

初始化脚本位于 [`docs/dev-ops/mysql/sql/group_buy_market.sql`](docs/dev-ops/mysql/sql/group_buy_market.sql)（增量迁移说明见 [`docs/dev-ops/mysql/README.md`](docs/dev-ops/mysql/README.md)），共包含 10 张核心表：

| 模块 | 表名 | 说明 |
| --- | --- | --- |
| 活动与商品 | `group_buy_activity` | 拼团活动配置（成团人数、有效时长、限购次数、时间范围等） |
| 活动与商品 | `group_buy_discount` | 折扣优惠规则配置（ZJ / MJ / ZK / NC） |
| 活动与商品 | `sku` | 商品基础信息与原价 |
| 活动与商品 | `sc_sku_activity` | 渠道（source）+ 来源（channel）+ 商品（goodsId）与活动绑定映射 |
| 人群标签 | `crowd_tags` | 人群标签主表与命中统计 |
| 人群标签 | `crowd_tags_detail` | 标签与用户明细映射（支持 Redis BitSet 加速） |
| 人群标签 | `crowd_tags_job` | 人群标签批次计算任务表 |
| 拼团交易 | `group_buy_order` | 拼团队伍主表（目标人数、锁单数、完成数、状态、回调配置） |
| 拼团交易 | `group_buy_order_list` | 用户拼团明细单（外部单号幂等、原价/抵扣价/实付价、订单状态） |
| 异步通知 | `notify_task` | 本地消息表（支持 HTTP / MQ 回调及重试计数） |

---

## 快速开始

### 1. 环境准备

- **JDK 1.8**（请确保 `JAVA_HOME` 指向 JDK 8）
- **Maven 3.6+**
- **Docker & Docker Compose**

### 2. 启动基础中间件

通过项目内置编排文件一键拉起 MySQL 8.0（`13306`）、Redis 6.2（`16379`）与 RabbitMQ 3.12（`5672` / 管理台 `15672`）：

```bash
docker compose -f docs/dev-ops/docker-compose-environment.yml up -d mysql redis rabbitmq
```

> 首次启动 MySQL 会自动执行 `docs/dev-ops/mysql/sql/` 下的建表与初始化脚本。
>
> 默认凭据（`dev` 环境）：
> - **MySQL**: `127.0.0.1:13306` / 库名 `group_buy_market` / `root` / `123456`
> - **Redis**: `127.0.0.1:16379`（无密码）
> - **RabbitMQ**: `127.0.0.1:5672`，管理台 `http://127.0.0.1:15672`（`admin` / `admin`）

### 3. 编译打包与运行

```bash
# 如本机存在多个 JDK，先切换至 JDK 8（macOS 示例）
export JAVA_HOME=$(/usr/libexec/java_home -v 1.8)

# 编译打包（默认跳过测试）
mvn -pl group-buy-market-app -am package

# 启动应用（默认 dev 配置，监听端口 8091）
java -jar group-buy-market-app/target/group-buy-market-app.jar
```

### 4. 运行测试套件

项目内置 22 个单元测试与集成测试类（涵盖规则树、锁单/结算/退单责任链、并发抢占库存、缓存与限流、可观测性等）：

```bash
# 运行全部测试
mvn -pl group-buy-market-app -am test -DskipTests=false

# 运行单个测试类
mvn -pl group-buy-market-app -am test -DskipTests=false -Dtest=TeamStockConcurrencyTest -DfailIfNoTests=false
```

---

## API 接口一览

默认服务地址：`http://127.0.0.1:8091`（所有 HTTP 请求均支持传入或自动生成响应头 `X-Trace-Id`）。

| 模块 | 方法 | 路径 | 说明 |
| --- | --- | --- | --- |
| 营销首页 | `POST` | `/api/v1/gbm/index/query_group_buy_market_config` | 首页拼团聚合查询（价格试算 + 进行中队伍 + 热力统计，受限流 AOP 保护） |
| 交易锁单 | `POST` | `/api/v1/gbm/trade/lock_market_pay_order` | 创建/加入拼团并锁定优惠名额（支持 `outTradeNo` 幂等与 HTTP/MQ 回调配置） |
| 交易结算 | `POST` | `/api/v1/gbm/trade/settlement_market_pay_order` | 支付成功回调结算，满员触发成团与异步回调 |
| 逆向退单 | `POST` | `/api/v1/gbm/trade/refund_market_pay_order` | 取消或退单（支持未支付、已支付未成团、已支付已成团三种场景） |
| 动态配置 | `GET` | `/api/v1/gbm/dcc/update_config?key={k}&value={v}` | 动态更新 DCC 配置开关并经 Redis Pub/Sub 实时生效 |
| 运维监控 | `GET` | `/actuator/health`、`/actuator/prometheus` | 健康检查与 Prometheus 指标抓取端点 |

### 调用示例

#### 1. 查询商品拼团首页配置

```bash
curl -X POST http://127.0.0.1:8091/api/v1/gbm/index/query_group_buy_market_config \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "xiaofuge",
    "source": "s01",
    "channel": "c01",
    "goodsId": "9890001"
  }'
```

#### 2. 拼团交易锁单（支持 `HTTP` / `MQ` 回调模式）

```bash
curl -X POST http://127.0.0.1:8091/api/v1/gbm/trade/lock_market_pay_order \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "xiaofuge",
    "activityId": 100123,
    "source": "s01",
    "channel": "c01",
    "goodsId": "9890001",
    "outTradeNo": "202612160001",
    "notifyConfigVO": {
      "notifyType": "MQ",
      "notifyMQ": "topic.team_success"
    }
  }'
```

#### 3. 动态调整 DCC 开关

```bash
# 关闭缓存（降级直查数据库）
curl "http://127.0.0.1:8091/api/v1/gbm/dcc/update_config?key=cacheOpenSwitch&value=1"

# 紧急关闭首页限流
curl "http://127.0.0.1:8091/api/v1/gbm/dcc/update_config?key=rateLimiterSwitch&value=close"
```

---

## DCC 动态配置项

| 配置键 (`key`) | 默认值 | 说明 |
| --- | --- | --- |
| `downgradeSwitch` | `0` | 活动全局降级开关：`0` 正常，`1` 触发降级拦截（返回 `E0009`） |
| `cutRange` | `100` | 灰度切量比例（`0-100`），按 `abs(userId.hashCode() % 100) < cutRange` 放行 |
| `cacheOpenSwitch` | `0` | 活动/折扣缓存开关：`0` 优先走 Redis 缓存，`1` 降级直查数据库 |
| `rateLimiterSwitch` | `open` | 限流总开关：`open` 开启 `@RateLimiterAccessInterceptor`，`close` 放行 |
| `scBlacklist` | `s02c02` | 渠道来源黑名单，多个值用英文逗号分隔（格式：`{source}{channel}`） |

---

## 定时任务与异步消息

### 定时任务（`trigger.job`）

| 任务类 | Cron 表达式 | 分布式锁 | 职责 |
| --- | --- | --- | --- |
| `GroupBuyNotifyJob` | `0/15 * * * * ?` | `group_buy_market_notify_job_exec` | 扫描 `notify_task` 中未完成的成团/退单通知任务并重试投递 |
| `TimeoutRefundJob` | `0 */1 * * * ?` | Redisson 分布式锁 | 扫描超时未支付的拼团锁单记录并自动触发退单释放名额 |

### RabbitMQ 拓扑（`application-dev.yml`）

- **Exchange**：`group_buy_market_exchange`（Topic）
- **成团通知**：Routing Key `topic.team_success` → Queue `group_buy_market_queue_2_topic_team_success`（`TeamSuccessTopicListener`）
- **退单通知**：Routing Key `topic.team_refund` → Queue `group_buy_market_queue_2_topic_team_refund`（`RefundSuccessTopicListener`，消费后幂等恢复 Redis 组队库存）

---

## License

Apache License 2.0
