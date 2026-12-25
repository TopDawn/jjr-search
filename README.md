# jjr-search 房产经纪人检索项目

Java + SpringBoot + Elasticsearch 7.6.2 的房产经纪人检索服务。经纪人数据源 MySQL，经 Canal + RocketMQ 增量同步到 ES，对外提供检索接口。

## 模块划分

```
jjr-search (parent)
├── jjr-search-common   公用：ES 文档模型、DTO/VO、枚举、字段常量、ES 客户端配置
├── jjr-search-dump     数据同步：Canal + RocketMQ 增量同步、全量初始化，写 ES
└── jjr-search-api      检索：对外 REST 接口，读 ES
```

dump 与 api 不互相依赖，各自独立部署，避免检索流量与同步写入互相影响。两者共用同一 ES 集群与 `agent_index` 别名，但可配不同的 ES 连接/超时。

## 技术栈

| 项 | 选型 |
|---|---|
| 语言/框架 | Java 8 / SpringBoot 2.7.18 |
| 搜索引擎 | Elasticsearch 7.6.2（High Level REST Client 7.6.2） |
| 分词 | IK 分词器（ik_max_word/ik_smart）+ 拼音分词器，需在 ES 集群安装对应 7.6.2 版本插件 |
| 增量同步 | Canal（订阅 MySQL binlog）→ RocketMQ → dump 模块消费 |
| 数据库 | MySQL（源库） |
| 全量同步 | dump 模块游标分页 + bulk + alias 热切换 |

## ES 索引

对外通过别名 `agent_index` 访问，物理索引带版本后缀（`agent_index_v1`/`v2`…）便于灰度与回滚。Mapping 见 [`jjr-search-dump/src/main/resources/es-mapping.json`](jjr-search-dump/src/main/resources/es-mapping.json)。

字段类型决策：

| 字段 | 类型 | 分词 | 排序/聚合 | 说明 |
|---|---|---|---|---|
| agent_id | keyword | 否 | 可聚合 | 作为 ES `_id`，幂等覆盖 |
| name | text + keyword + pinyin | 是 | `.keyword` | 中文分词 + 拼音 + 精确 |
| phone | keyword | 否 | 可聚合 | 精确查询 |
| store_name | text + keyword | 是 | `.keyword` | 模糊 + 精确 |
| area_list | text + keyword | 是 | `.keyword` | 数组；模糊 + 精确 |
| house_project_list | text + keyword | 是 | `.keyword` | 数组；模糊 + 精确 |
| look_count_30d / transfer_call_count / deal_count | integer | 否 | 可排序/聚合 | range 过滤 |
| business_type | keyword | 否 | 可聚合 | 数组多值；term/terms 精确过滤 |
| score | scaled_float(100) | 否 | 可排序/聚合 | 保留两位小数 |
| work_years | integer | 否 | 可排序/聚合 | |
| tag_list | text + keyword | 是 | `.keyword` | 数组；检索 + 精确 |
| update_time | date | 否 | 可排序 | 增量对账 + external version |

数组无需单独声明，ES 字段天然支持多值，`term` 匹配数组任一元素。

## 数据同步链路

```
MySQL ──binlog──▶ Canal ──▶ RocketMQ(canal_agent_topic) ──▶ jjr-search-dump ──▶ Elasticsearch
```

- **增量**：Canal 订阅经纪人主表 binlog 投递到 MQ；dump 消费，`agent_id` 作 MQ 分区键保证同经纪人串行；ES `_id=agent_id` 幂等覆盖；写入带 `version_type=external` + `version=update_time(ms)` 防旧覆盖新。
- **全量**：独立任务按 `agent_id` 游标分页（`WHERE agent_id > lastId ORDER BY agent_id LIMIT N`），bulk 写新版本索引，alias 原子切换；全量期间增量照常进 MQ，结束后按 `update_time` 补偿扫描。
- **重复/补偿/幂等**：ES 覆盖写天然幂等 + external version 去重；失败重试 N 次进 DLQ；每日低峰对账 count + 抽样差异补偿；消费延迟超阈值告警。

详见设计文档第 2 节与 [`docs/design.md`](docs/design.md)。

## 检索接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/agent/search` | 组合检索 + 分页 + 排序 + 高亮 |
| GET | `/api/agent/{agentId}` | 经纪人详情 |
| GET | `/api/agent/aggregate/area?businessTypes=NEW_HOUSE` | 按区域聚合经纪人数量 |

检索请求字段（`AgentSearchRequest`）：

- `keyword`：模糊匹配 name / name.pinyin / store_name / area_list / house_project_list
- `areaKeyword` / `projectKeyword`：板块、楼盘模糊
- `businessTypes`：业务类型多选（NEW_HOUSE/SECOND_HAND/RENT），terms 精确过滤
- `minDealCount` / `minLookCount` / `minScore` / `minWorkYears`：指标门槛，range 过滤
- `sortField` + `asc`：排序（默认 `deal_count` 降序），字段经白名单枚举校验
- `pageNum` / `pageSize`：分页（pageSize ≤ 50），`from + size` 超 10000 兜底，深翻改用 `search_after`
- `highlight`：是否高亮

查询区分：`match`/`multi_match` = 文本检索；`term`/`terms` = 精确过滤；`range` = 数值范围。过滤条件一律放 `bool.filter` 不算分。

## 构建

```bash
mvn -q clean package
```

> 需 JDK 8+ 与 Maven。运行 dump / api 前需先在 ES 集群安装 IK 与拼音分词器（7.6.2 版本），并准备好 MySQL、RocketMQ、ES 环境。

## 运行

```bash
# 检索服务（默认 8080）
java -jar jjr-search-api/target/jjr-search-api-1.0.0-SNAPSHOT.jar

# 同步服务（默认 8081，生产再开启 dump.canal.enabled=true）
java -jar jjr-search-dump/target/jjr-search-dump-1.0.0-SNAPSHOT.jar

# 全量初始化（运维触发）
curl -X POST 'http://localhost:8081/dump/full-sync?physicalIndex=agent_index_v1'
```

## 风险与兜底

见设计文档第 6 节：ES 查不到降级回查 MySQL + 定时对账补数；同步延迟监控告警 + 编辑后强制回查旁路；`_id` + external version 防旧覆盖；重复消费幂等；热点词/慢查询用 filter + `search_after` + 超时熔断；全量期间关 refresh、副本置 0；mapping 变更走 reindex + alias 切换。
