package com.jjr.search.api.service.impl;

import com.jjr.search.api.service.AgentSearchService;
import com.jjr.search.common.enums.BusinessType;
import com.jjr.search.common.enums.SortField;
import com.jjr.search.common.es.AgentIndexConstants;
import com.jjr.search.common.model.doc.AgentDocMapper;
import com.jjr.search.common.model.dto.AgentSearchRequest;
import com.jjr.search.common.model.vo.AgentSearchResponse;
import com.jjr.search.common.model.vo.AgentVO;
import org.elasticsearch.action.get.GetRequest;
import org.elasticsearch.action.get.GetResponse;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.common.text.Text;
import org.elasticsearch.index.query.*;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.aggregations.AggregationBuilders;
import org.elasticsearch.search.aggregations.bucket.terms.Terms;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightField;
import org.elasticsearch.search.sort.SortOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.*;

/**
 * 经纪人检索实现。
 *
 * 区分：
 *  - match / multi_match：文本检索（分词），用于 name/store_name/area_list/house_project_list
 *  - term / terms：精确过滤，用于 business_type（keyword 枚举）
 *  - range：数值范围过滤（deal_count/look_count_30d/score/work_years）
 * 过滤条件一律放 bool.filter（不算分，性能优于 must）。
 */
@Service
public class AgentSearchServiceImpl implements AgentSearchService {

    private static final Logger log = LoggerFactory.getLogger(AgentSearchServiceImpl.class);

    /** ES 默认 from + size 上限，超出报错，故做兜底 */
    private static final int MAX_RESULT_WINDOW = 10000;

    @Autowired
    private RestHighLevelClient client;

    @Override
    public AgentSearchResponse search(AgentSearchRequest req) {
        SearchSourceBuilder source = new SearchSourceBuilder();
        BoolQueryBuilder bool = QueryBuilders.boolQuery();

        // 1. 文本检索（分词 match）
        if (StringUtils.hasText(req.getKeyword())) {
            MultiMatchQueryBuilder mm = QueryBuilders.multiMatchQuery(req.getKeyword(),
                    AgentIndexConstants.F_NAME, "name.pinyin",
                    AgentIndexConstants.F_STORE, AgentIndexConstants.F_AREA,
                    AgentIndexConstants.F_PROJECT)
                    .type(MultiMatchQueryBuilder.Type.CROSS_FIELDS)
                    .operator(Operator.AND);
            bool.must(mm);
        }
        if (StringUtils.hasText(req.getAreaKeyword())) {
            bool.must(QueryBuilders.matchQuery(AgentIndexConstants.F_AREA, req.getAreaKeyword()));
        }
        if (StringUtils.hasText(req.getProjectKeyword())) {
            bool.must(QueryBuilders.matchQuery(AgentIndexConstants.F_PROJECT, req.getProjectKeyword()));
        }

        // 2. 精确过滤：业务类型多选（terms）
        if (!CollectionUtils.isEmpty(req.getBusinessTypes())) {
            String[] types = req.getBusinessTypes().stream()
                    .map(Enum::name).toArray(String[]::new);
            bool.filter(QueryBuilders.termsQuery(AgentIndexConstants.F_BIZ_TYPE, types));
        }

        // 3. 数值范围过滤（range）
        addRange(bool, AgentIndexConstants.F_DEAL, req.getMinDealCount(), null);
        addRange(bool, AgentIndexConstants.F_LOOK30D, req.getMinLookCount(), null);
        addRange(bool, AgentIndexConstants.F_SCORE, req.getMinScore() == null ? null : req.getMinScore().doubleValue(), null);
        addRange(bool, AgentIndexConstants.F_WORK_YEARS, req.getMinWorkYears(), null);

        source.query(bool);

        // 4. 排序：默认 deal_count desc；白名单字段校验
        SortOrder order = Boolean.TRUE.equals(req.getAsc()) ? SortOrder.ASC : SortOrder.DESC;
        String sortField = req.getSortField() == null
                ? AgentIndexConstants.F_DEAL
                : mapSortField(req.getSortField());
        source.sort(sortField, order);
        // tie-breaker 保证分页稳定（search_after 也依赖唯一排序键）
        source.sort(AgentIndexConstants.F_AGENT_ID, order);

        // 5. 分页：from + size <= MAX_RESULT_WINDOW，超出兜底（深翻应改用 search_after）
        int size = req.getPageSize();
        int from = (req.getPageNum() - 1) * size;
        if (from + size > MAX_RESULT_WINDOW) {
            log.warn("翻页超过 {} 上限，已兜底截断；如需深翻请改用 search_after", MAX_RESULT_WINDOW);
            from = Math.max(0, MAX_RESULT_WINDOW - size);
        }
        source.from(from);
        source.size(size);

        // 6. 高亮
        if (Boolean.TRUE.equals(req.getHighlight())) {
            HighlightBuilder hb = new HighlightBuilder()
                    .numOfFragments(0)
                    .preTags("<em>").postTags("</em>");
            for (String f : new String[]{AgentIndexConstants.F_NAME, AgentIndexConstants.F_STORE,
                    AgentIndexConstants.F_AREA, AgentIndexConstants.F_PROJECT}) {
                hb.field(f);
            }
            source.highlighter(hb);
        }

        // 7. source filtering：只取必要字段，省带宽
        source.fetchSource(
                new String[]{AgentIndexConstants.F_AGENT_ID, AgentIndexConstants.F_NAME,
                        AgentIndexConstants.F_STORE, AgentIndexConstants.F_AREA,
                        AgentIndexConstants.F_PROJECT, AgentIndexConstants.F_DEAL,
                        AgentIndexConstants.F_LOOK30D, AgentIndexConstants.F_TRANSFER,
                        AgentIndexConstants.F_SCORE, AgentIndexConstants.F_WORK_YEARS,
                        AgentIndexConstants.F_BIZ_TYPE, AgentIndexConstants.F_TAG},
                null);

        try {
            SearchRequest request = new SearchRequest(AgentIndexConstants.ALIAS);
            request.source(source);
            SearchResponse resp = client.search(request, RequestOptions.DEFAULT);

            List<AgentVO> list = new ArrayList<>();
            for (SearchHit hit : resp.getHits().getHits()) {
                Map<String, Object> src = hit.getSourceAsMap();
                AgentVO vo = AgentDocMapper.toVO(src);
                if (!hit.getHighlightFields().isEmpty()) {
                    List<String> frags = new ArrayList<>();
                    for (Map.Entry<String, HighlightField> e : hit.getHighlightFields().entrySet()) {
                        for (Text t : e.getValue().getFragments()) {
                            if (t != null) frags.add(t.string());
                        }
                    }
                    vo.setHighlightFragments(frags);
                }
                list.add(vo);
            }
            AgentSearchResponse out = new AgentSearchResponse();
            out.setTotal(resp.getHits().getTotalHits().value);
            out.setPageNum(req.getPageNum());
            out.setPageSize(req.getPageSize());
            out.setList(list);
            return out;
        } catch (Exception e) {
            log.error("ES 查询失败", e);
            throw new RuntimeException("ES 查询失败", e);
        }
    }

    @Override
    public AgentVO getById(String agentId) {
        if (!StringUtils.hasText(agentId)) {
            return null;
        }
        try {
            GetResponse resp = client.get(
                    new GetRequest(AgentIndexConstants.ALIAS, agentId), RequestOptions.DEFAULT);
            if (!resp.isExists()) {
                // ES 查不到：此处可降级回查 MySQL（需 api 模块配只读数据源），见文档 6
                log.warn("ES 未命中 agent_id={}", agentId);
                return null;
            }
            return AgentDocMapper.toVO(resp.getSourceAsMap());
        } catch (Exception e) {
            log.error("ES getById 失败 agent_id={}", agentId, e);
            throw new RuntimeException("ES 查询失败", e);
        }
    }

    @Override
    public Map<String, Long> aggregateByArea(List<BusinessType> businessTypes) {
        SearchSourceBuilder source = new SearchSourceBuilder();
        BoolQueryBuilder bool = QueryBuilders.boolQuery();
        if (!CollectionUtils.isEmpty(businessTypes)) {
            String[] types = businessTypes.stream().map(Enum::name).toArray(String[]::new);
            bool.filter(QueryBuilders.termsQuery(AgentIndexConstants.F_BIZ_TYPE, types));
        }
        source.query(bool).size(0);
        // 聚合必须用 .keyword，不能用分词 text 字段
        source.aggregation(AggregationBuilders.terms("area_count")
                .field(AgentIndexConstants.F_AREA + ".keyword")
                .size(100));

        try {
            SearchRequest request = new SearchRequest(AgentIndexConstants.ALIAS);
            request.source(source);
            SearchResponse resp = client.search(request, RequestOptions.DEFAULT);
            Terms terms = resp.getAggregations().get("area_count");
            Map<String, Long> out = new LinkedHashMap<>();
            for (Terms.Bucket b : terms.getBuckets()) {
                out.put(b.getKeyAsString(), b.getDocCount());
            }
            return out;
        } catch (Exception e) {
            log.error("聚合查询失败", e);
            throw new RuntimeException("ES 聚合查询失败", e);
        }
    }

    private void addRange(BoolQueryBuilder bool, String field, Number gte, Number lte) {
        if (gte == null && lte == null) return;
        RangeQueryBuilder r = QueryBuilders.rangeQuery(field);
        if (gte != null) r.gte(gte);
        if (lte != null) r.lte(lte);
        bool.filter(r);
    }

    private String mapSortField(SortField sf) {
        switch (sf) {
            case DEAL_COUNT:          return AgentIndexConstants.F_DEAL;
            case LOOK_COUNT_30D:      return AgentIndexConstants.F_LOOK30D;
            case TRANSFER_CALL_COUNT: return AgentIndexConstants.F_TRANSFER;
            case SCORE:               return AgentIndexConstants.F_SCORE;
            case WORK_YEARS:          return AgentIndexConstants.F_WORK_YEARS;
            case UPDATE_TIME:         return AgentIndexConstants.F_UPDATE_TIME;
            default:                  return AgentIndexConstants.F_DEAL;
        }
    }
}
