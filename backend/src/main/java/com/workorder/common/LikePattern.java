package com.workorder.common;

/**
 * 把用户输入的关键词变成「字面量」LIKE 模式。
 *
 * <p>MyBatis-Plus 的 {@code like} 只会拼 {@code LIKE CONCAT('%', ?, '%')}，用户输入里的
 * {@code %}、{@code _}、{@code \} 会被当成通配符与转义符，搜一个 {@code %} 等于搜全表。
 * 进库前统一在这里转义，并依赖 MySQL 默认的 {@code \} 转义符（TiDB 同语义）。
 *
 * <p>只放在这里，不为每个调用点各写一份——三处筛选（工单、客户、用户）共用同一个口径。
 */
public final class LikePattern {

    private static final char ESCAPE = '\\';

    private LikePattern() {
    }

    /**
     * @param raw 已 trim 的关键词
     * @return 可直接传给 {@code like()} 的字面量模式
     */
    public static String literal(String raw) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        StringBuilder escaped = new StringBuilder(raw.length() + 8);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == ESCAPE || c == '%' || c == '_') {
                escaped.append(ESCAPE);
            }
            escaped.append(c);
        }
        return escaped.toString();
    }
}
