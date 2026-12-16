/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Other licenses:
 * -----------------------------------------------------------------------------
 * Commercial licenses for this work are available. These replace the above
 * Apache-2.0 license and offer limited warranties, support, maintenance, and
 * commercial database integrations.
 *
 * For more information, please visit: https://www.jooq.org/legal/licensing
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 */
package org.jooq.impl;

import static java.lang.Boolean.FALSE;
import static org.jooq.conf.ParseUnknownFunctions.IGNORE;
import static org.jooq.conf.ParseWithMetaLookups.IGNORE_ON_FAILURE;
import static org.jooq.impl.Tools.parseNameCase;
import static org.jooq.impl.Tools.selectQueryImpl;
import static org.jooq.tools.StringUtils.defaultIfNull;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.jooq.Condition;
import org.jooq.Context;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.MetaProvider;
import org.jooq.QueryPart;
import org.jooq.SQLDialect;
import org.jooq.Table;
import org.jooq.conf.ParseNameCase;
import org.jooq.tools.JooqLogger;

/**
 * [#7850] Utilities for plain SQL expressions of generated code, such as
 * <code>CHECK</code> constraints, <code>DEFAULT</code> or computed column
 * expressions, which are parsed lazily when they're rendered, such that they
 * can be rendered in any dialect.
 * <p>
 * An expression belongs to at most one table, which is provided to the parser
 * via a {@link org.jooq.MetaProvider}, such that the expression's column
 * references are resolved to the table's columns.
 * <p>
 * Parsing can be turned off with
 * {@link org.jooq.conf.Settings#isParseGeneratedCodeExpressions()}, and it is
 * lenient: If it fails, the failure is logged once per {@link CacheKey}, and the
 * plain SQL expression is rendered instead, as before.
 * <p>
 * [#20922] The same applies to expressions loaded by {@link MetaImpl}, which
 * are written in the dialect of the database they're loaded from, rather than
 * in the {@link org.jooq.conf.Settings#getParseDialect()}. Whether they're
 * parsed is governed by
 * {@link org.jooq.conf.Settings#isParseMetaDefaultExpressions()} when they're
 * loaded.
 *
 * @author Lukas Eder
 */
final class ParsedSQL {

    private static final JooqLogger log = JooqLogger.getLogger(ParsedSQL.class);

    private ParsedSQL() {}

    /**
     * The parts of a configuration that the parse result depends on.
     * <p>
     * The {@link ParseNameCase} has to be a part of the key, because if there's
     * no explicit {@link org.jooq.conf.Settings#getParseDialect()}, its default
     * depends on the render dialect, see
     * {@link Tools#parseNameCase(org.jooq.Configuration)}. Unquoted column
     * references may thus be resolved in one dialect, but not in another.
     */
    static final record CacheKey(SQLDialect parseDialect, ParseNameCase parseNameCase) {}

    /**
     * A new cache for parsed expressions, by parse dialect and name case.
     */
    static final <Q extends QueryPart> Map<CacheKey, Q> cache() {
        return new ConcurrentHashMap<>();
    }

    /**
     * The expression to render in a given context, which is either the parsed
     * expression, or the plain SQL expression, if parsing is turned off, or if
     * it failed.
     *
     * @param ctx The rendering context.
     * @param sql The plain SQL string.
     * @param plain The plain SQL fallback expression.
     * @param cache The cache of parse results.
     * @param parseDialect The fixed dialect of the plain SQL string, e.g.
     *            for expressions loaded by {@link MetaImpl}, or
     *            <code>null</code> for expressions of generated code, which
     *            are parsed with {@link org.jooq.conf.Settings#getParseDialect()}.
     * @param parse The parse call, given a {@link DSLContext} that is
     *            configured for parsing.
     */
    static final <Q extends QueryPart> Q get(
        Context<?> ctx,
        String sql,
        Q plain,
        Map<CacheKey, Q> cache,
        SQLDialect parseDialect,
        Function<? super DSLContext, ? extends Q> parse
    ) {

        // [#20922] MetaImpl expressions are parsed only if Settings.parseMetaDefaultExpressions
        //          was enabled when they were loaded
        if (parseDialect == null && FALSE.equals(ctx.settings().isParseGeneratedCodeExpressions()))
            return plain;

        SQLDialect d = parseDialect != null ? parseDialect : ctx.settings().getParseDialect();

        return cache.computeIfAbsent(
            new CacheKey(defaultIfNull(d, SQLDialect.DEFAULT), parseNameCase(ctx.configuration(), d)),
            k -> {
                try {
                    return parse.apply(ctx.configuration().deriveSettings(s -> parseDialect != null
                        ? s.withParseUnknownFunctions(IGNORE).withParseDialect(parseDialect)
                        : s.withParseUnknownFunctions(IGNORE)
                    ).dsl());
                }

                // Generated expressions may use vendor specific syntax that isn't supported by
                // the parser, in case of which they're rendered as plain SQL, as before
                catch (RuntimeException e) {
                    if (parseDialect != null)
                        log.info("Cannot parse meta expression (to skip parsing, use Settings.parseMetaDefaultExpressions): " + sql, e);
                    else
                        log.info("Cannot parse generated expression (to skip parsing, use Settings.parseGeneratedCodeExpressions): " + sql, e);

                    return plain;
                }
            }
        );
    }

    /**
     * Parse a condition, resolving its column references to the columns of a
     * table, if available.
     */
    static final Condition parseCondition(DSLContext ctx, Table<?> table, String sql) {
        if (table == null)
            return ctx.parser().parseCondition(sql);

        // Line breaks prevent the expression from interfering with the surrounding query, e.g. via comments
        return selectQueryImpl(withTable(ctx, table).parser().parseSelect(
            "select 1 from " + name(ctx, table) + " where (\n" + sql + "\n)"
        )).$where();
    }

    /**
     * Parse a field, resolving its column references to the columns of a
     * table, if available.
     */
    static final Field<?> parseField(DSLContext ctx, Table<?> table, String sql) {
        if (table == null)
            return ctx.parser().parseField(sql);

        // Line breaks prevent the expression from interfering with the surrounding query, e.g. via comments
        return (Field<?>) selectQueryImpl(withTable(ctx, table).parser().parseSelect(
            "select\n" + sql + "\nfrom " + name(ctx, table)
        )).$select().get(0);
    }

    /**
     * A context whose parser looks up the table (and only the table) via its
     * {@link org.jooq.MetaProvider}.
     */
    private static final DSLContext withTable(DSLContext ctx, Table<?> table) {
        return ctx
            .configuration()
            .derive((MetaProvider) () -> ctx.meta(table))
            .deriveSettings(s -> s.withParseWithMetaLookups(IGNORE_ON_FAILURE))
            .dsl();
    }

    /**
     * The table name, quoted such that the parser can read it in its parse
     * dialect.
     */
    private static final String name(DSLContext ctx, Table<?> table) {
        return DSL.using(defaultIfNull(ctx.settings().getParseDialect(), SQLDialect.DEFAULT)).render(table.getQualifiedName());
    }
}
