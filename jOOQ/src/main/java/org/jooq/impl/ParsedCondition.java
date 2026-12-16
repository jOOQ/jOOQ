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

import java.util.Map;

import org.jooq.Condition;
import org.jooq.Context;
import org.jooq.SQLDialect;
import org.jooq.Table;
import org.jooq.impl.ParsedSQL.CacheKey;
import org.jooq.impl.QOM.UEmptyCondition;

/**
 * [#7850] A plain SQL condition of generated code, e.g. of a
 * <code>CHECK</code> constraint, which is parsed lazily, see
 * {@link ParsedSQL}.
 *
 * @author Lukas Eder
 */
final class ParsedCondition
extends
    AbstractCondition
implements
    UEmptyCondition
{

    private final Table<?>                              table;
    private final String                                sql;
    private final SQLDialect                            parseDialect;
    private final Condition                             plain;
    private transient volatile Map<CacheKey, Condition> parsed;

    ParsedCondition(Table<?> table, String sql) {
        this(table, sql, null);
    }

    /**
     * [#20922] A condition of a given table, in a fixed parse dialect, e.g. a
     * <code>CHECK</code> constraint loaded by {@link MetaImpl}, or
     * <code>null</code> to use {@link org.jooq.conf.Settings#getParseDialect()}.
     */
    ParsedCondition(Table<?> table, String sql, SQLDialect parseDialect) {
        this.table = table;
        this.sql = sql;
        this.parseDialect = parseDialect;
        this.plain = DSL.condition(sql);
    }

    private final Map<CacheKey, Condition> parsed() {
        if (parsed == null)
            parsed = ParsedSQL.cache();

        return parsed;
    }

    // ------------------------------------------------------------------------
    // QueryPart API
    // ------------------------------------------------------------------------

    @Override
    final boolean parenthesised(Context<?> ctx) {
        return true;
    }

    @Override
    public final void accept(Context<?> ctx) {
        switch (ctx.family()) {






            default: {
                Condition c = ParsedSQL.get(ctx, sql, plain, parsed(), parseDialect, d -> ParsedSQL.parseCondition(d, table, sql));

                // Plain SQL conditions are parenthesised already. Parsed conditions
                // are parenthesised as well, as this wrapper hides their operator
                // precedence from enclosing expressions
                if (c == plain)
                    ctx.visit(c);
                else
                    ctx.sql('(').visit(c).sql(')');

                break;
            }
        }
    }
}
