package com.jjr.search.common.enums;

/**
 * 业务类型（多值枚举）。映射为 ES keyword 字段，用 term/terms 精确过滤，绝不分词。
 */
public enum BusinessType {
    /** 新房 */
    NEW_HOUSE,
    /** 二手房 */
    SECOND_HAND,
    /** 租房 */
    RENT
}
