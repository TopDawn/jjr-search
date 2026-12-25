# ES DSL 示例（Elasticsearch 7.6.2）

> 对外统一走别名 `agent_index`。区分：`match`/`multi_match` 文本检索；`term`/`terms` 精确过滤；`range` 数值范围。过滤条件一律放 `bool.filter`（不算分，性能优于 must）。

## 1. 模糊检索（关键词命中 name/门店/板块/楼盘）

```json
POST /agent_index/_search
{
  "query": {
    "multi_match": {
      "query": "浦东 联洋",
      "fields": ["name^3", "name.pinyin^2", "store_name", "area_list", "house_project_list"],
      "type": "cross_fields",
      "operator": "and"
    }
  },
  "highlight": {
    "fields": { "name": {}, "store_name": {}, "area_list": {}, "house_project_list": {} },
    "pre_tags": ["<em>"], "post_tags": ["</em>"]
  }
}
```

`name^3` 给姓名更高权重；`cross_fields` 适合"多字段拼起来表达同一概念"。只想要"任一字段命中即可"用 `best_fields`（默认）。

## 2. 多条件组合过滤（bool query）

板块含"联洋"、业务新房或二手房、成交≥5、带看≥20、评分≥4.0、从业≥3 年：

```json
POST /agent_index/_search
{
  "query": {
    "bool": {
      "must": [ { "match": { "area_list": "联洋" } } ],
      "filter": [
        { "terms": { "business_type": ["NEW_HOUSE", "SECOND_HAND"] } },
        { "range": { "deal_count": { "gte": 5 } } },
        { "range": { "look_count_30d": { "gte": 20 } } },
        { "range": { "score": { "gte": 4.0 } } },
        { "range": { "work_years": { "gte": 3 } } }
      ]
    }
  },
  "sort": [
    { "deal_count": { "order": "desc" } },
    { "score": { "order": "desc" } },
    { "_score": { "order": "desc" } }
  ],
  "from": 0, "size": 20
}
```

## 3. 楼盘模糊 + 业务多选 + 数值范围

```json
POST /agent_index/_search
{
  "query": {
    "bool": {
      "must": [ { "match_phrase": { "house_project_list": "仁恒河滨城" } } ],
      "filter": [
        { "terms": { "business_type": ["SECOND_HAND", "RENT"] } },
        { "range": { "deal_count": { "gte": 3 } } }
      ]
    }
  },
  "sort": [{ "deal_count": "desc" }],
  "size": 20
}
```

`match_phrase` 要求词项顺序连续，适合楼盘全名；部分名称用 `match` 召回更宽。

## 4. 排序（指定字段 + 默认）

默认 `deal_count` 降序。按评分：

```json
"sort": [ { "score": { "order": "desc" } }, { "deal_count": { "order": "desc" } } ]
```

text 字段排序要用 `.keyword` 子字段（如 `store_name.keyword`），数值字段直接可排。

## 5. 高亮 + 分页

```json
POST /agent_index/_search
{
  "query": {
    "bool": {
      "must": [ { "match": { "name": "张" } } ],
      "filter": [
        { "terms": { "business_type": ["NEW_HOUSE"] } },
        { "range": { "deal_count": { "gte": 1 } } }
      ]
    }
  },
  "highlight": {
    "number_of_fragments": 0,
    "fields": { "name": {}, "store_name": {}, "area_list": {}, "house_project_list": {} }
  },
  "sort": [ { "deal_count": "desc" } ],
  "from": 0, "size": 20
}
```

`number_of_fragments: 0` 返回整字段高亮不截断。

## 6. 聚合统计（板块下经纪人数量）

```json
POST /agent_index/_search
{
  "size": 0,
  "query": { "terms": { "business_type": ["NEW_HOUSE", "SECOND_HAND"] } },
  "aggs": {
    "area_count": { "terms": { "field": "area_list.keyword", "size": 100 } }
  }
}
```

聚合必须用 `xxx.keyword`，不能用分词的 text 字段。

## 7. 深分页：search_after（from + size > 10000 时）

```json
POST /agent_index/_search
{
  "size": 20,
  "query": { "match_all": {} },
  "sort": [
    { "deal_count": { "order": "desc" } },
    { "agent_id": { "order": "desc" } }
  ],
  "search_after": [123, "agent_999"]
}
```

`agent_id` 作 tie-breaker 保证分页稳定。返回的最后一行 sort 值作为下次 `search_after` 入参。
