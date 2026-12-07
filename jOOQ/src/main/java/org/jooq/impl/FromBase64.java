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



/**
 * The <code>FROM BASE64</code> statement.
 */
@SuppressWarnings({ "rawtypes", "unchecked", "unused" })
final class FromBase64
extends
    AbstractField<byte[]>
implements
    QOM.FromBase64
{

    final Field<String> string;

    FromBase64(
        Field<String> string
    ) {
        super(
            N_FROM_BASE64,
            allNotNull(VARBINARY, string)
        );

        this.string = nullSafeNotNull(string, VARCHAR);
    }

    // -------------------------------------------------------------------------
    // XXX: QueryPart API
    // -------------------------------------------------------------------------

    @Override
    final boolean parenthesised(Context<?> ctx) {
        switch (ctx.family()) {


            case CLICKHOUSE:
            case FIREBIRD:
                return true;





            case POSTGRES:
            case YUGABYTEDB:
                return false;

            default:
                return true;
        }
    }

    @Override
    public final void accept(Context<?> ctx) {
        switch (ctx.family()) {








            case POSTGRES:
            case YUGABYTEDB:
                ctx.visit(function(N_DECODE, getDataType(), string, inline("base64")));
                break;

            case CLICKHOUSE:
                ctx.visit(function(N_base64Decode, getDataType(), string));
                break;







            case FIREBIRD:
                ctx.visit(function(N_BASE64_DECODE, getDataType(), string));
                break;















            default:
                ctx.visit(function(N_FROM_BASE64, getDataType(), string));
                break;
        }
    }



















    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final Field<String> $arg1() {
        return string;
    }

    @Override
    public final QOM.FromBase64 $arg1(Field<String> newValue) {
        return $constructor().apply(newValue);
    }

    @Override
    public final Function1<? super Field<String>, ? extends QOM.FromBase64> $constructor() {
        return (a1) -> new FromBase64(a1);
    }

    // -------------------------------------------------------------------------
    // XXX: The Object API
    // -------------------------------------------------------------------------

    @Override
    public boolean equals(Object that) {
        if (that instanceof QOM.FromBase64 o) {
            return
                Objects.equals($string(), o.$string())
            ;
        }
        else
            return super.equals(that);
    }
}

