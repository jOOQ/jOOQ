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

import static org.jooq.impl.Names.N_IF;
import static org.jooq.impl.Names.N_IIF;

import org.jooq.Condition;
import org.jooq.Context;
import org.jooq.Field;
import org.jooq.Function3;
import org.jooq.Name;
// ...
import org.jooq.QueryPart;

/**
 * @author Lukas Eder
 */
final class Iif<T> extends AbstractField<T> implements QOM.Iif<T> {

    private final Condition condition;
    private final Field<T>  ifTrue;
    private final Field<T>  ifFalse;

    Iif(Name name, Condition condition, Field<T> ifTrue, Field<T> ifFalse) {
        super(name, ifTrue.getDataType());

        this.condition = condition;
        this.ifTrue = ifTrue;
        this.ifFalse = ifFalse;
    }

    @Override
    public final void accept(Context<?> ctx) {
        switch (ctx.family()) {

            case CLICKHOUSE:

            case MARIADB:
            case MYSQL:
                acceptIif(ctx, N_IF, condition, ifTrue, ifFalse);
                break;








            default:
                ctx.visit(DSL.when(condition, ifTrue).otherwise(ifFalse));
                break;
        }
    }















    /**
     * [#21018] Format the arguments like ordinary function arguments, without
     * turning the {@link Condition} into a {@link Field}.
     */
    static final void acceptIif(Context<?> ctx, Name name, QueryPart condition, QueryPart ifTrue, QueryPart ifFalse) {
        ctx.visit(name)
           .sql('(')
           .visit(QueryPartListView.wrap(CustomQueryPart.of(c -> c.visit(condition)), ifTrue, ifFalse))
           .sql(')');
    }

    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final Condition $arg1() {
        return condition;
    }

    @Override
    public final Field<T> $arg2() {
        return ifTrue;
    }

    @Override
    public final Field<T> $arg3() {
        return ifFalse;
    }

    @Override
    public final Function3<? super Condition, ? super Field<T>, ? super Field<T>, ? extends QOM.Iif<T>> $constructor() {
        return (c, f1, f2) -> new Iif<>(getQualifiedName(), c, f1, f2);
    }
}
