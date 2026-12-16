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

import static org.jooq.impl.QOM.GenerationLocation.SERVER;

import java.util.Map;

import org.jooq.Context;
import org.jooq.DataType;
import org.jooq.Field;
import org.jooq.SQLDialect;
import org.jooq.Table;
import org.jooq.impl.ParsedSQL.CacheKey;
import org.jooq.impl.QOM.UEmptyField;

/**
 * [#7850] A plain SQL expression of generated code, e.g. a
 * <code>DEFAULT</code> or computed column expression, which is parsed lazily,
 * see {@link ParsedSQL}.
 *
 * @author Lukas Eder
 */
final class ParsedField<T>
extends
    AbstractField<T>
implements
    UEmptyField<T>
{

    private final Table<?>                             table;
    private final String                               sql;
    private final SQLDialect                           parseDialect;
    private final Field<T>                             plain;
    private transient volatile Map<CacheKey, Field<T>> parsed;

    ParsedField(String sql, DataType<T> type) {
        this(null, sql, type, null);
    }

    /**
     * [#20922] An expression of a given table, in a fixed parse dialect, e.g.
     * a computed column expression loaded by {@link MetaImpl}, or
     * <code>null</code> to use {@link org.jooq.conf.Settings#getParseDialect()}.
     */
    ParsedField(Table<?> table, String sql, DataType<T> type, SQLDialect parseDialect) {
        super(DSL.unquotedName(sql), type);

        this.table = table;
        this.sql = sql;
        this.parseDialect = parseDialect;
        this.plain = DSL.field(DSL.raw(sql), type);
    }

    /**
     * Provide the table to the <code>DEFAULT</code> and computed column
     * expressions of a column's data type, if they're generated expressions
     * that don't have a table yet.
     */
    static final <T> DataType<T> table(DataType<T> type, Table<?> table) {
        if (table == null)
            return type;

        if (type.defaultValue() instanceof ParsedField<T> p && p.table == null)
            type = type.defaultValue(new ParsedField<>(table, p.sql, p.getDataType(), p.parseDialect));

        // Client side computed columns may be arbitrary generator functions, which must not be evaluated here
        if (type.generatedAlwaysAsGenerator() != null
                && type.generationLocation() == SERVER
                && type.generatedAlwaysAs() instanceof ParsedField<T> p
                && p.table == null)

            // DataType.generatedAlwaysAs() makes the column readonly, which may have been turned off explicitly,
            // e.g. with <readonlyComputedColumns>false</readonlyComputedColumns>
            type = type.generatedAlwaysAs(new ParsedField<>(table, p.sql, p.getDataType(), p.parseDialect)).readonly(type.readonly());

        return type;
    }

    private final Map<CacheKey, Field<T>> parsed() {
        if (parsed == null)
            parsed = ParsedSQL.cache();

        return parsed;
    }

    // ------------------------------------------------------------------------
    // QueryPart API
    // ------------------------------------------------------------------------

    @Override
    public final void accept(Context<?> ctx) {
        switch (ctx.family()) {






            default:
                ctx.visit(ParsedSQL.get(ctx, sql, plain, parsed(), parseDialect,
                    d -> ParsedSQL.parseField(d, table, sql).coerce(getDataType())
                ));
                break;
        }
    }
}
