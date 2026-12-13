package com.bookmarket.util;

/**
 * 成色等级工具类
 *
 * <p>维护二手书成色等级编码与中文名称的映射，供前端展示统一取值：</p>
 * <ul>
 *   <li>NEW —— 全新</li>
 *   <li>LIKE_NEW —— 九成新</li>
 *   <li>GOOD —— 八成新</li>
 *   <li>FAIR —— 七成新及以下</li>
 * </ul>
 *
 * @author book-market
 */
public class GradeUtil {

    /** 私有构造：工具类禁止实例化 */
    private GradeUtil() {
    }

    /**
     * 成色等级编码转中文名
     *
     * @param code 成色等级编码（NEW/LIKE_NEW/GOOD/FAIR）
     * @return 中文名称（未知编码返回原值）
     */
    public static String name(String code) {
        if (code == null) {
            return "";
        }
        switch (code) {
            case "NEW":
                return "全新";
            case "LIKE_NEW":
                return "九成新";
            case "GOOD":
                return "八成新";
            case "FAIR":
                return "七成新及以下";
            default:
                return code;
        }
    }
}
