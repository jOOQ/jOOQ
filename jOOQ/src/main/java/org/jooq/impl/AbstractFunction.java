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

import static org.jooq.impl.Tools.camelCase;
import static org.jooq.impl.Tools.getMappedSchema;
import static org.jooq.impl.Tools.isComplex;
import static org.jooq.impl.Tools.visitUnparenthesised;

import org.jooq.Context;
import org.jooq.DataType;
import org.jooq.Field;
import org.jooq.Name;
import org.jooq.QueryPart;
import org.jooq.Schema;
// ...

/**
 * @author Lukas Eder
 */
abstract class AbstractFunction<T> extends AbstractField<T> implements QOM.Function<T> {

    private final boolean applySchemaMapping;

    AbstractFunction(Name name, DataType<T> type, boolean applySchemaMapping) {
        super(name, type);

        this.applySchemaMapping = applySchemaMapping;
    }

    @Override
    public final void accept(Context<?> ctx) {
        QueryPart args = arguments();

        switch (ctx.family()) {







            default: {
                acceptFunctionName(ctx, applySchemaMapping, getQualifiedName());

                // [#20895] Function arguments don't need to be parenthesised
                QueryPart a = unparenthesisedArguments(args);

                if (ctx.format() && isComplex(ctx, args))
                    ctx.sqlIndentStart('(').visit(a).sqlIndentEnd(')');
                else
                    ctx.sql('(').visit(a).sql(')');

                break;
            }
        }
    }

    /**
     * [#20895] Render function arguments without any excess parentheses, e.g.
     * <code>f(a + b)</code> instead of <code>f((a + b))</code>.
     */
    private static final QueryPart unparenthesisedArguments(QueryPart args) {
        if (args instanceof Field)
            return CustomQueryPart.of(c -> visitUnparenthesised(c, args));
        else if (args instanceof QueryPartListView<?> l)
            return QueryPartCollectionView.wrap(l, Tools::visitUnparenthesised);
        else
            return args;
    }

    static void acceptFunctionName(Context<?> ctx, boolean applySchemaMapping, Name name) {
        if (applySchemaMapping && name.qualified()) {





            Schema mapped = getMappedSchema(ctx, DSL.schema(name.qualifier()));

            if (mapped != null)
                ctx.visit(mapped.getQualifiedName().append(name.unqualifiedName()));
            else
                ctx.visit(name.unqualifiedName());
        }
        else
            ctx.visit(name);
    }

    abstract QueryPart arguments();

    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------













}
