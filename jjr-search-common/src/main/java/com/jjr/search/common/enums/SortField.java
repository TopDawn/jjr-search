package com.jjr.search.common.enums;

/**
 * 可排序字段白名单。用户传任意字段需经此枚举校验，杜绝注入非法排序字段。
 */
public enum SortField {
    DEAL_COUNT,          // deal_count
    LOOK_COUNT_30D,      // look_count_30d
    TRANSFER_CALL_COUNT, // transfer_call_count
    SCORE,               // score
    WORK_YEARS,          // work_years
    UPDATE_TIME          // update_time
}
