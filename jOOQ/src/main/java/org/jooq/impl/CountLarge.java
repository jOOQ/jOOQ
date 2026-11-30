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

import static org.jooq.impl.DSL.*;
import static org.jooq.impl.Internal.*;
import static org.jooq.impl.Keywords.*;
import static org.jooq.impl.Names.*;
import static org.jooq.impl.SQLDataType.*;
import static org.jooq.impl.Tools.*;
import static org.jooq.impl.Tools.BooleanDataKey.*;
import static org.jooq.impl.Tools.ExtendedDataKey.*;
import static org.jooq.impl.Tools.SimpleDataKey.*;
import static org.jooq.SQLDialect.*;

import org.jooq.*;
import org.jooq.Function1;
import org.jooq.Record;
import org.jooq.conf.ParamType;
import org.jooq.tools.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import java.util.function.Function;


/**
 * The <code>COUNT</code> statement.
 */
@SuppressWarnings({ "rawtypes", "unused" })
final class CountLarge
extends
    AbstractAggregateFunction<Long, QOM.CountLarge>
implements
    QOM.CountLarge
{

    CountLarge(
        Field<?> field,
        boolean distinct
    ) {
        super(
            distinct,
            N_COUNT,
            BIGINT,
            nullSafeNotNull(field, OTHER)
        );
    }

    // -------------------------------------------------------------------------
    // XXX: QueryPart API
    // -------------------------------------------------------------------------

    @Override
    final boolean isNullable() {
        return false;
    }

    @Override
    public final void accept(Context<?> ctx) {
        super.accept(ctx);
    }

    CountLarge(
        boolean distinct
    ) {
        super(
            distinct,
            N_COUNT,
            BIGINT
        );
    }

    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final Field<?> $field() {
        return getArgument(0);
    }

    @Override
    public final QOM.CountLarge $field(Field<?> newValue) {
        return copyAggregateSpecification().apply($constructor().apply(newValue, $distinct()));
    }

    @Override
    public final QOM.CountLarge $distinct(boolean newValue) {
        return copyAggregateSpecification().apply($constructor().apply($field(), newValue));
    }

    public final Function2<? super Field<?>, ? super Boolean, ? extends QOM.CountLarge> $constructor() {
        return (a1, a2) -> new CountLarge(a1, a2);
    }

    @Override
    final QOM.CountLarge copyAggregateFunction(Function<? super QOM.CountLarge, ? extends QOM.CountLarge> function) {
        return function.apply($constructor().apply($field(), $distinct()));
    }























    // -------------------------------------------------------------------------
    // XXX: The Object API
    // -------------------------------------------------------------------------

    @Override
    public boolean equals(Object that) {
        if (that instanceof QOM.CountLarge o) {
            return
                Objects.equals($field(), o.$field()) &&
                $distinct() == o.$distinct()
            ;
        }
        else
            return super.equals(that);
    }
}

